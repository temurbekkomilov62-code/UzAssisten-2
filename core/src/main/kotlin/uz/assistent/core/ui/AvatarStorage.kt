package uz.assistent.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import uz.assistent.domain.auth.AvatarFileManager

/**
 * Android Photo Picker (PickVisualMedia) dan tanlangan rasmni 512px gacha kichraytirib
 * filesDir/avatars/ ga saqlaydi va eski avatar faylini o'chiradi. Storage ruxsati talab qilinmaydi.
 */
object AvatarStorage {

    fun avatarsDir(context: Context): File = File(context.filesDir, AvatarFileManager.AVATARS_DIR_NAME)

    fun savePickedAvatar(
        context: Context,
        userId: Long,
        uri: Uri,
        oldAvatarPath: String?,
    ): String? = runCatching {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (rawBytes.isEmpty()) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val sampleSize = computeInSampleSize(
            boundsOpts.outWidth,
            boundsOpts.outHeight,
            AvatarFileManager.MAX_AVATAR_PX,
        )
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

        val oriented = runCatching {
            val rotation = context.contentResolver.openInputStream(uri)?.use { input ->
                when (ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            if (rotation == 0f) {
                decoded
            } else {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            }
        }.getOrDefault(decoded)

        val (targetW, targetH) = AvatarFileManager.computeScaledSize(
            oriented.width,
            oriented.height,
            AvatarFileManager.MAX_AVATAR_PX,
        )
        val finalBitmap = if (targetW > 0 && targetH > 0 && (oriented.width != targetW || oriented.height != targetH)) {
            Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
                if (it !== oriented) oriented.recycle()
            }
        } else {
            oriented
        }

        val out = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
        finalBitmap.recycle()

        val saved = AvatarFileManager.saveAvatarBytes(
            avatarsDir = avatarsDir(context),
            userId = userId,
            bytes = out.toByteArray(),
            oldAvatarPath = oldAvatarPath,
        )
        saved.absolutePath
    }.getOrNull()

    fun decodeAvatarBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var sample = 1
        val maxSide = maxOf(width, height)
        while (maxSide / (sample * 2) >= reqSize) {
            sample *= 2
        }
        return sample
    }
}
