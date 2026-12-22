package uz.assistent.domain.auth

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class HashedPassword(
    val hashHex: String,
    val saltHex: String,
)

/**
 * Parollarni PBKDF2WithHmacSHA256 + tasodifiy salt bilan xeshlash va
 * vaqt bo'yicha xavfsiz (constant-time) tekshirish.
 * Android API 24+ va JVM testlarida bir xil ishlashi uchun Base64 o'rniga hex ishlatiladi.
 */
object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16
    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val secureRandom = SecureRandom()

    fun hash(password: String): HashedPassword {
        val salt = ByteArray(SALT_LENGTH_BYTES)
        secureRandom.nextBytes(salt)
        val derived = deriveKey(password, salt)
        return HashedPassword(
            hashHex = bytesToHex(derived),
            saltHex = bytesToHex(salt),
        )
    }

    fun verify(password: String, expectedHashHex: String, saltHex: String): Boolean {
        val salt = runCatching { hexToBytes(saltHex) }.getOrNull() ?: return false
        val expected = runCatching { hexToBytes(expectedHashHex) }.getOrNull() ?: return false
        if (salt.isEmpty() || expected.isEmpty()) return false
        val actual = deriveKey(password, salt)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    internal fun bytesToHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }

    internal fun hexToBytes(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Hex uzunligi juft bo'lishi kerak" }
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val hi = hex[i * 2].digitToInt(16)
            val lo = hex[i * 2 + 1].digitToInt(16)
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }
}
