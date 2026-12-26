package uz.assistent.data.tools

import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import uz.assistent.domain.security.SecurityGuardrails

data class ShellResult(
    val exitCode: Int,
    val output: String,
    val blocked: Boolean = false,
)

/**
 * Shizuku orqali shell buyruqlarini bajarish (ADB/shell huquqi bilan).
 * Foydalanuvchi Shizuku ilovasini o'rnatib, uni yoqib, ruxsatni tasdiqlashi kerak.
 */
object ShizukuShell {
    const val REQUEST_CODE = 4242
    private const val MAX_OUTPUT_BYTES = 16 * 1024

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

    fun newProcess(command: String): Process? {
        val verdict = SecurityGuardrails.scanToolCall("shizuku_shell", mapOf("cmd" to command))
        if (!verdict.allowed) return null
        return runCatching {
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

    suspend fun executeSafe(command: String, timeoutMs: Long = 10_000L): ShellResult =
        withContext(Dispatchers.IO) {
            val verdict = SecurityGuardrails.scanToolCall("shizuku_shell", mapOf("cmd" to command))
            if (!verdict.allowed) {
                return@withContext ShellResult(
                    exitCode = -1,
                    output = "Buyruq xavfsizlik tekshiruvida bloklandi: ${verdict.findings.joinToString(", ")}",
                    blocked = true,
                )
            }
            val process = newProcess(command)
                ?: return@withContext ShellResult(
                    exitCode = -1,
                    output = "Shizuku jarayonini ishga tushirib bo'lmadi.",
                )

            val result = withTimeoutOrNull(timeoutMs) {
                val outBuf = ByteArrayOutputStream()
                val errBuf = ByteArrayOutputStream()
                runCatching {
                    process.inputStream.use { copyBounded(it, outBuf) }
                    process.errorStream.use { copyBounded(it, errBuf) }
                }
                val code = runCatching { process.waitFor() }.getOrDefault(-1)
                val combined = buildString {
                    val stdout = outBuf.toString(Charsets.UTF_8.name()).trim()
                    val stderr = errBuf.toString(Charsets.UTF_8.name()).trim()
                    if (stdout.isNotEmpty()) append(stdout)
                    if (stderr.isNotEmpty()) {
                        if (isNotEmpty()) append('\n')
                        append(stderr)
                    }
                }
                ShellResult(exitCode = code, output = SecurityGuardrails.redactSecrets(combined))
            }

            if (result == null) {
                runCatching { process.destroy() }
                ShellResult(exitCode = -2, output = "Buyruq vaqt chegarasidan oshdi (${timeoutMs}ms).")
            } else {
                result
            }
        }

    private fun copyBounded(input: java.io.InputStream, output: ByteArrayOutputStream) {
        val buf = ByteArray(1024)
        var total = 0
        while (total < MAX_OUTPUT_BYTES) {
            val read = input.read(buf, 0, minOf(buf.size, MAX_OUTPUT_BYTES - total))
            if (read <= 0) break
            output.write(buf, 0, read)
            total += read
        }
    }
}
