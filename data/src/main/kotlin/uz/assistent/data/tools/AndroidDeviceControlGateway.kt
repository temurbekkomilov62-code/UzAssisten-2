package uz.assistent.data.tools

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import uz.assistent.domain.ai.DeviceControlGateway
import uz.assistent.domain.ai.DeviceControlResult

@Singleton
class AndroidDeviceControlGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : DeviceControlGateway {

    override fun openWifiPanel(): DeviceControlResult {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        return if (startSafely(intent) || startSafely(Intent(Settings.ACTION_WIFI_SETTINGS))) {
            DeviceControlResult.Success("Wi-Fi boshqaruv paneli ochildi.")
        } else {
            DeviceControlResult.Error("Wi-Fi sozlamalarini ochib bo'lmadi.")
        }
    }

    override fun openBluetoothSettings(): DeviceControlResult {
        return if (startSafely(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) {
            DeviceControlResult.Success("Bluetooth sozlamalari ochildi (Android cheklovi sababli foydalanuvchi o'zi yoqadi).")
        } else {
            DeviceControlResult.Error("Bluetooth sozlamalarini ochib bo'lmadi.")
        }
    }

    override fun adjustVolume(direction: String, percent: Int?): DeviceControlResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceControlResult.Error("Ovoz tizimi mavjud emas.")
        return runCatching {
            val stream = AudioManager.STREAM_MUSIC
            val max = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
            when {
                percent != null -> {
                    val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt().coerceIn(0, max)
                    audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                    DeviceControlResult.Success("Ovoz balandligi ${percent}% ga sozlandi.")
                }
                direction.contains("mute") || direction.contains("o'chir") || direction.contains("jim") -> {
                    audio.setStreamVolume(stream, 0, AudioManager.FLAG_SHOW_UI)
                    DeviceControlResult.Success("Ovoz o'chirildi.")
                }
                direction.contains("down") || direction.contains("pas") || direction.contains("kam") -> {
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    DeviceControlResult.Success("Ovoz pasaytirildi.")
                }
                direction.contains("up") || direction.contains("baland") || direction.contains("osh") -> {
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    DeviceControlResult.Success("Ovoz oshirildi.")
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startSafely(Intent(Settings.Panel.ACTION_VOLUME))
                    } else {
                        audio.adjustStreamVolume(stream, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
                    }
                    DeviceControlResult.Success("Ovoz paneli ochildi.")
                }
            }
        }.getOrElse {
            DeviceControlResult.Error("Ovoz balandligini o'zgartirib bo'lmadi.")
        }
    }

    override fun adjustBrightness(percent: Int?): DeviceControlResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(context)) {
            val manageIntent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
            startSafely(manageIntent) || startSafely(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            return DeviceControlResult.PermissionRequired(
                "Yorqinlikni o'zgartirish uchun 'Tizim sozlamalarini o'zgartirish' ruxsati kerak. Ruxsat oynasi ochildi.",
            )
        }
        val targetPercent = percent?.coerceIn(5, 100) ?: 50
        return runCatching {
            val value = ((targetPercent / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            DeviceControlResult.Success("Ekran yorqinligi ${targetPercent}% ga o'rnatildi.")
        }.getOrElse {
            startSafely(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            DeviceControlResult.Error("Yorqinlikni o'zgartirib bo'lmadi — ekran sozlamalari ochildi.")
        }
    }

    override fun controlMedia(command: String): DeviceControlResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceControlResult.Error("Media tizimi mavjud emas.")
        val keyCode = when (command) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return runCatching {
            val now = SystemClock.uptimeMillis()
            audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audio.dispatchMediaKeyEvent(KeyEvent(now, now + 10L, KeyEvent.ACTION_UP, keyCode, 0))
            val labelUz = when (command) {
                "play" -> "Musiqa ijro etildi."
                "pause" -> "Musiqa to'xtatildi."
                "next" -> "Keyingi trekka o'tildi."
                "previous" -> "Oldingi trekka o'tildi."
                else -> "Musiqa holati almashtirildi."
            }
            DeviceControlResult.Success(labelUz)
        }.getOrElse {
            DeviceControlResult.Error("Musiqani boshqarib bo'lmadi.")
        }
    }

    private fun startSafely(intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
