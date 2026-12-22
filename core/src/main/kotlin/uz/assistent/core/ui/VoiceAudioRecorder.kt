package uz.assistent.core.ui

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Mikrofondan M4A/AAC audio yozib, baytlar ko'rinishida qaytaruvchi yordamchi klass. */
class VoiceAudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean get() = recorder != null

    fun currentAmplitude(): Int = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    fun start(fileName: String = "stt_recording.m4a"): Result<Unit> = runCatching {
        stopAndDelete()
        val file = File(context.cacheDir, fileName)
        val mr = runCatching {
            configureRecorder(file, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        }.getOrElse {
            configureRecorder(file, MediaRecorder.AudioSource.MIC)
        }
        recorder = mr
        outputFile = file
    }.onFailure {
        stopAndDelete()
    }

    private fun configureRecorder(file: File, audioSource: Int): MediaRecorder {
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return runCatching {
            mr.setAudioSource(audioSource)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioEncodingBitRate(64_000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            mr
        }.onFailure {
            runCatching { mr.release() }
        }.getOrThrow()
    }

    fun stopAndReadBytes(): ByteArray? {
        val file = outputFile
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        outputFile = null
        if (file == null || !file.exists()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull()
        runCatching { file.delete() }
        return bytes?.takeIf { it.isNotEmpty() }
    }

    fun stopAndDelete() {
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        outputFile?.let { runCatching { it.delete() } }
        outputFile = null
    }
}
