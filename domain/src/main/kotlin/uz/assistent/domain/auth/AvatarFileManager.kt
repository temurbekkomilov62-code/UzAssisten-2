package uz.assistent.domain.auth

import java.io.File

/**
 * Foydalanuvchi avatar fayllarini avatars/ katalogida xavfsiz saqlash va eskisini o'chirish.
 * Pure JVM bo'lgani uchun unit testlarda fake papka/fayllar bilan bemalol sinash mumkin.
 */
object AvatarFileManager {

    const val MAX_AVATAR_PX = 512
    const val AVATARS_DIR_NAME = "avatars"

    fun computeScaledSize(width: Int, height: Int, maxDim: Int = MAX_AVATAR_PX): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        if (width <= maxDim && height <= maxDim) return width to height
        return if (width >= height) {
            val scaledH = ((height.toDouble() / width.toDouble()) * maxDim).toInt().coerceAtLeast(1)
            maxDim to scaledH
        } else {
            val scaledW = ((width.toDouble() / height.toDouble()) * maxDim).toInt().coerceAtLeast(1)
            scaledW to maxDim
        }
    }

    /**
     * Yangi avatar baytlarini avatarsDir ichiga yozadi va eski avatar faylini (agar shu katalog ichida bo'lsa) o'chiradi.
     */
    fun saveAvatarBytes(
        avatarsDir: File,
        userId: Long,
        bytes: ByteArray,
        oldAvatarPath: String? = null,
        timestampMs: Long = System.currentTimeMillis(),
    ): File {
        require(userId > 0L) { "userId musbat bo'lishi kerak" }
        require(bytes.isNotEmpty()) { "Rasm ma'lumoti bo'sh" }

        if (!avatarsDir.exists()) {
            avatarsDir.mkdirs()
        }
        val targetFile = File(avatarsDir, "avatar_${userId}_${timestampMs}.jpg")
        targetFile.writeBytes(bytes)

        deleteOldAvatarIfSafe(
            avatarsDir = avatarsDir,
            oldAvatarPath = oldAvatarPath,
            keepFile = targetFile,
        )
        return targetFile
    }

    fun deleteOldAvatarIfSafe(
        avatarsDir: File,
        oldAvatarPath: String?,
        keepFile: File? = null,
    ): Boolean {
        if (oldAvatarPath.isNullOrBlank()) return false
        return runCatching {
            val dirCanonical = avatarsDir.canonicalFile
            val oldFile = File(oldAvatarPath).canonicalFile
            val keepCanonical = keepFile?.canonicalFile
            if (keepCanonical != null && oldFile == keepCanonical) return@runCatching false
            if (!oldFile.path.startsWith(dirCanonical.path + File.separator)) return@runCatching false
            if (oldFile.exists() && oldFile.isFile) oldFile.delete() else false
        }.getOrDefault(false)
    }
}
