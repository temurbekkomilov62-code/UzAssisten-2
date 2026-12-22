package uz.assistent.domain

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.auth.AvatarFileManager

class AvatarFileManagerTest {

    @Test
    fun computeScaledSize_keepsSmallImagesAndCapsLargeOnesTo512() {
        assertEquals(300 to 200, AvatarFileManager.computeScaledSize(300, 200))
        assertEquals(512 to 256, AvatarFileManager.computeScaledSize(2048, 1024))
        assertEquals(256 to 512, AvatarFileManager.computeScaledSize(1024, 2048))
        assertEquals(512 to 512, AvatarFileManager.computeScaledSize(1000, 1000))
        assertEquals(0 to 0, AvatarFileManager.computeScaledSize(0, 100))
    }

    @Test
    fun saveAvatarBytes_savesNewFileAndDeletesOldAvatarInsideDirOnly() {
        val tempRoot = Files.createTempDirectory("uz_avatar_test").toFile()
        try {
            val avatarsDir = File(tempRoot, AvatarFileManager.AVATARS_DIR_NAME)
            val outsideFile = File(tempRoot, "important.txt").apply { writeText("keep me") }

            val firstBytes = byteArrayOf(1, 2, 3, 4)
            val firstFile = AvatarFileManager.saveAvatarBytes(
                avatarsDir = avatarsDir,
                userId = 7L,
                bytes = firstBytes,
                oldAvatarPath = null,
                timestampMs = 1000L,
            )
            assertTrue(firstFile.exists())
            assertArrayEquals(firstBytes, firstFile.readBytes())

            // Replacing deletes old avatar inside avatars/
            val secondBytes = byteArrayOf(9, 8, 7)
            val secondFile = AvatarFileManager.saveAvatarBytes(
                avatarsDir = avatarsDir,
                userId = 7L,
                bytes = secondBytes,
                oldAvatarPath = firstFile.absolutePath,
                timestampMs = 2000L,
            )
            assertTrue(secondFile.exists())
            assertFalse(firstFile.exists())
            assertArrayEquals(secondBytes, secondFile.readBytes())

            // Path outside avatars/ must never be deleted
            assertFalse(
                AvatarFileManager.deleteOldAvatarIfSafe(
                    avatarsDir = avatarsDir,
                    oldAvatarPath = outsideFile.absolutePath,
                    keepFile = secondFile,
                ),
            )
            assertTrue(outsideFile.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
