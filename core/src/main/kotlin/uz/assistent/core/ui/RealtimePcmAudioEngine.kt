package uz.assistent.core.ui

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.sqrt
import uz.assistent.domain.ai.RealtimeAudioFormat

/**
 * Real-time PCM16 mono audio oqimi (yozish + o'ynatish).
 * - Ovoz yozuvi hech qachon diskka saqlanmaydi.
 * - Audio baytlari logga yozilmaydi.
 * - Barge-in paytida [stopPlaybackImmediate] chiqishni darhol (< 300 ms) to'xtatadi.
 */
class RealtimePcmAudioEngine(
    context: Context? = null,
    private val onPlaybackIdle: (() -> Unit)? = null,
) {

    private data class PlaybackChunk(
        val bytes: ByteArray,
        val sampleRateHz: Int,
        val epoch: Long,
    )

    private val recording = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val activeAudioPlaying = AtomicBoolean(false)
    private val playbackEpoch = AtomicLong(0L)
    private val activeSampleRate = AtomicInteger(RealtimeAudioFormat.SAMPLE_RATE_HZ)

    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    @Volatile private var echoCanceler: AcousticEchoCanceler? = null
    @Volatile private var noiseSuppressor: NoiseSuppressor? = null

    private val playbackQueue = LinkedBlockingQueue<PlaybackChunk>(256)
    private var playbackThread: Thread? = null
    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var trackSampleRateHz: Int = 0
    private val trackLock = Any()
    private val audioManager: AudioManager? =
        context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val routingLock = Any()
    private var routingActive = false
    private var previousAudioMode: Int? = null
    private var focusRequest: AudioFocusRequest? = null
    private var scoStarted = false

    val isRecording: Boolean
        get() = recording.get()

    @SuppressLint("MissingPermission")
    fun startRecording(
        sampleRateHz: Int = RealtimeAudioFormat.SAMPLE_RATE_HZ,
        onChunk: (pcmBytes: ByteArray, amplitude: Float) -> Unit,
        onError: (String) -> Unit = {},
    ): Boolean {
        if (released.get()) return false
        if (recording.get() && activeSampleRate.get() == sampleRateHz) return true
        stopRecording()

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRateHz, channelConfig, encoding)
        if (minBuf <= 0) {
            onError("Mikrofon audio buferi yaratilmadi.")
            return false
        }
        val chunkBytes = (sampleRateHz * RealtimeAudioFormat.BYTES_PER_SAMPLE * RealtimeAudioFormat.CHUNK_DURATION_MS) / 1000
        val bufferSize = maxOf(minBuf * 2, chunkBytes * 2)

        acquireCallAudioRouting()

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRateHz,
                channelConfig,
                encoding,
                bufferSize,
            )
        } catch (e: SecurityException) {
            releaseCallAudioRouting()
            onError("Mikrofon ruxsati berilmagan.")
            return false
        } catch (e: Exception) {
            releaseCallAudioRouting()
            Log.w(TAG, "AudioRecord init failed: ${e.javaClass.simpleName}")
            onError("Mikrofonni ishga tushirib bo'lmadi.")
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            releaseCallAudioRouting()
            onError("Mikrofon tayyor emas.")
            return false
        }

        attachAudioEffects(recorder.audioSessionId)

        return try {
            recorder.startRecording()
            audioRecord = recorder
            activeSampleRate.set(sampleRateHz)
            recording.set(true)
            recordThread = thread(start = true, isDaemon = true, name = "realtime-pcm-in") {
                val readBuf = ByteArray(chunkBytes)
                while (recording.get() && !released.get()) {
                    val read = try {
                        recorder.read(readBuf, 0, readBuf.size)
                    } catch (_: Exception) {
                        break
                    }
                    if (read > 0) {
                        val payload = if (read == readBuf.size) readBuf.copyOf() else readBuf.copyOf(read)
                        val amplitude = computeRmsAmplitude(payload)
                        onChunk(payload, amplitude)
                    } else if (read < 0) {
                        break
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "AudioRecord start failed: ${e.javaClass.simpleName}")
            releaseAudioEffects()
            runCatching { recorder.release() }
            releaseCallAudioRouting()
            audioRecord = null
            recording.set(false)
            onError("Mikrofonni ishga tushirib bo'lmadi.")
            false
        }
    }

    fun stopRecording() {
        recording.set(false)
        val t = recordThread
        recordThread = null
        val rec = audioRecord
        audioRecord = null
        runCatching { rec?.stop() }
        runCatching { t?.join(250L) }
        releaseAudioEffects()
        runCatching { rec?.release() }
        releaseCallAudioRouting()
    }

    private fun acquireCallAudioRouting() {
        val am = audioManager ?: return
        synchronized(routingLock) {
            if (routingActive) return
            routingActive = true
            previousAudioMode = runCatching { am.mode }.getOrNull()
            runCatching { am.mode = AudioManager.MODE_IN_COMMUNICATION }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .build()
                focusRequest = req
                runCatching { am.requestAudioFocus(req) }
            } else {
                @Suppress("DEPRECATION")
                runCatching {
                    am.requestAudioFocus(
                        null,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    val devices = am.availableCommunicationDevices
                    val preferred = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                    if (preferred != null) {
                        am.setCommunicationDevice(preferred)
                    }
                }
            } else {
                runCatching {
                    @Suppress("DEPRECATION")
                    if (am.isBluetoothScoAvailableOffCall &&
                        hasConnectedBluetoothScoDevice(am) &&
                        !am.isBluetoothScoOn
                    ) {
                        am.startBluetoothSco()
                        am.isBluetoothScoOn = true
                        scoStarted = true
                    }
                }
            }
        }
    }

    private fun hasConnectedBluetoothScoDevice(am: AudioManager): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
            return devices.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
            }
        }
        @Suppress("DEPRECATION")
        return am.isBluetoothA2dpOn
    }

    private fun releaseCallAudioRouting() {
        val am = audioManager ?: return
        synchronized(routingLock) {
            if (!routingActive) return
            routingActive = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { am.clearCommunicationDevice() }
            } else if (scoStarted) {
                @Suppress("DEPRECATION")
                runCatching {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                }
                scoStarted = false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                runCatching { am.abandonAudioFocus(null) }
            }

            previousAudioMode?.let { prev -> runCatching { am.mode = prev } }
            previousAudioMode = null
        }
    }

    private fun attachAudioEffects(audioSessionId: Int) {
        if (audioSessionId == AudioRecord.ERROR || audioSessionId == AudioRecord.ERROR_BAD_VALUE) return
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply { enabled = true }
            }
        }
    }

    private fun releaseAudioEffects() {
        val aec = echoCanceler
        echoCanceler = null
        val ns = noiseSuppressor
        noiseSuppressor = null
        runCatching { aec?.release() }
        runCatching { ns?.release() }
    }

    fun enqueuePlayback(
        pcmBytes: ByteArray,
        sampleRateHz: Int = RealtimeAudioFormat.SAMPLE_RATE_HZ,
    ) {
        if (released.get() || pcmBytes.isEmpty()) return
        ensurePlaybackThread()
        val chunk = PlaybackChunk(
            bytes = pcmBytes.copyOf(),
            sampleRateHz = sampleRateHz,
            epoch = playbackEpoch.get(),
        )
        if (!playbackQueue.offer(chunk)) {
            playbackQueue.poll()
            playbackQueue.offer(chunk)
        }
    }

    /**
     * Barge-in uchun chiqish ovozini darhol to'xtatadi va buferni tozalaydi (< 300 ms).
     */
    fun stopPlaybackImmediate() {
        playbackEpoch.incrementAndGet()
        playbackQueue.clear()
        activeAudioPlaying.set(false)
        synchronized(trackLock) {
            val track = audioTrack ?: return
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
                track.flush()
                track.stop()
            }
        }
    }

    private fun ensurePlaybackThread() {
        if (playbackThread?.isAlive == true || released.get()) return
        synchronized(this) {
            if (playbackThread?.isAlive == true || released.get()) return
            playbackThread = thread(start = true, isDaemon = true, name = "realtime-pcm-out") {
                while (!released.get()) {
                    val chunk = try {
                        playbackQueue.poll(350L, TimeUnit.MILLISECONDS)
                    } catch (_: InterruptedException) {
                        break
                    }
                    if (chunk == null) {
                        if (activeAudioPlaying.compareAndSet(true, false)) {
                            onPlaybackIdle?.invoke()
                        }
                        continue
                    }
                    if (chunk.epoch != playbackEpoch.get()) continue
                    activeAudioPlaying.set(true)
                    writeChunk(chunk)
                }
            }
        }
    }

    private fun writeChunk(chunk: PlaybackChunk) {
        synchronized(trackLock) {
            if (released.get() || chunk.epoch != playbackEpoch.get()) return
            val track = obtainTrack(chunk.sampleRateHz) ?: return
            runCatching {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                var offset = 0
                while (offset < chunk.bytes.size && !released.get() && chunk.epoch == playbackEpoch.get()) {
                    val written = track.write(chunk.bytes, offset, chunk.bytes.size - offset, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) break
                    offset += written
                }
            }.onFailure { e ->
                Log.w(TAG, "AudioTrack write failed: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun obtainTrack(sampleRateHz: Int): AudioTrack? {
        val current = audioTrack
        if (current != null && trackSampleRateHz == sampleRateHz && current.state == AudioTrack.STATE_INITIALIZED) {
            return current
        }
        runCatching { current?.release() }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return null
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRateHz)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf * 2, sampleRateHz / 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack build failed: ${e.javaClass.simpleName}")
            return null
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return null
        }
        audioTrack = track
        trackSampleRateHz = sampleRateHz
        return track
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        stopRecording()
        stopPlaybackImmediate()
        playbackThread?.interrupt()
        playbackThread = null
        synchronized(trackLock) {
            runCatching { audioTrack?.release() }
            audioTrack = null
            trackSampleRateHz = 0
        }
    }

    private fun computeRmsAmplitude(pcm16Le: ByteArray): Float {
        val samples = pcm16Le.size / 2
        if (samples <= 0) return 0f
        var sumSq = 0.0
        var i = 0
        while (i + 1 < pcm16Le.size) {
            val lo = pcm16Le[i].toInt() and 0xFF
            val hi = pcm16Le[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val normalized = sample / 32768.0
            sumSq += normalized * normalized
            i += 2
        }
        val rms = sqrt(sumSq / samples).toFloat()
        return (rms * 5.0f).coerceIn(0f, 1f)
    }

    companion object {
        private const val TAG = "RealtimePcmAudioEngine"
    }
}
