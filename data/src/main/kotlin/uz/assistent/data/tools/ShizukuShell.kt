package uz.assistent.data.tools

import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku

/**
 * Shizuku orqali shell buyruqlarini bajarish (ADB/shell huquqi bilan).
 * Foydalanuvchi Shizuku ilovasini o'rnatib, uni yoqib, ruxsatni tasdiqlashi kerak.
 */
object ShizukuShell {
    const val REQUEST_CODE = 4242

    fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isPermissionGranted(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission() {
        runCatching {
            Handler(Looper.getMainLooper()).post {
                runCatching { Shizuku.requestPermission(REQUEST_CODE) }
            }
        }
    }

    fun newProcess(command: String): Process? = runCatching {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        method.invoke(null, arrayOf("/system/bin/sh", "-c", command), null, null) as? Process
    }.getOrNull()
}
