package uz.assistent.data.voice

import android.content.Context
import android.util.Log
import java.io.File
import org.vosk.android.StorageService

object VoskModelUtils {
    private const val TAG = "VoskModelUtils"

    // Vosk modeli uchun qo'llab-quvvatlanadigan papka nomlari.
    // Zip'dan ochilganda "vosk-model-small-uz-0.22" bo'ladi, shuning uchun ham uni tanimiz.
    val VOSK_MODEL_DIR_ALIASES = listOf(
        "vosk-model-uz",
        "vosk-model",
        "vosk-model-small-uz-0.22",
    )

    private fun candidateDirs(modelDirName: String): List<String> {
        return if (modelDirName in VOSK_MODEL_DIR_ALIASES) VOSK_MODEL_DIR_ALIASES else listOf(modelDirName)
    }

    fun isModelPresent(context: Context, modelDirName: String): Boolean {
        for (name in candidateDirs(modelDirName)) {
            val internalFile = File(context.filesDir, name)
            if (internalFile.exists() && (internalFile.isDirectory && internalFile.list()?.isNotEmpty() == true)) {
                return true
            }
            val externalModels = context.getExternalFilesDir("models")
            if (externalModels != null) {
                val extDir = File(externalModels, name)
                if (extDir.exists() && extDir.isDirectory && extDir.list()?.isNotEmpty() == true) {
                    return true
                }
            }
            val inAssets = runCatching {
                val rootAssets = context.assets.list("") ?: emptyArray()
                if (rootAssets.contains(name)) return@runCatching true
                val modelsAssets = context.assets.list("models") ?: emptyArray()
                modelsAssets.contains(name)
            }.getOrDefault(false)
            if (inAssets) return true
        }
        return false
    }

    /**
     * Modelning to'liq fayl tizimidagi yo'lini qaytaradi.
     * Agar model faqat assetslarda bo'lsa, uni xavfsiz ravishda filesDir ga ochib beradi.
     */
    fun resolveModelPath(context: Context, modelDirName: String): String? {
        for (name in candidateDirs(modelDirName)) {
            val internalFile = File(context.filesDir, name)
            if (internalFile.exists() && internalFile.isDirectory && internalFile.list()?.isNotEmpty() == true) {
                return internalFile.absolutePath
            }
            val externalModels = context.getExternalFilesDir("models")
            if (externalModels != null) {
                val extDir = File(externalModels, name)
                if (extDir.exists() && extDir.isDirectory && extDir.list()?.isNotEmpty() == true) {
                    return extDir.absolutePath
                }
            }
            val assetSourcePath = runCatching {
                val rootAssets = context.assets.list("") ?: emptyArray()
                if (rootAssets.contains(name)) return@runCatching name
                val modelsAssets = context.assets.list("models") ?: emptyArray()
                if (modelsAssets.contains(name)) return@runCatching "models/$name"
                null
            }.getOrNull()
            if (assetSourcePath != null) {
                val unpacked = runCatching {
                    StorageService.sync(context, assetSourcePath, name)
                }.onFailure {
                    Log.w(TAG, "Failed to unpack asset model $assetSourcePath: ${it.message}")
                }.getOrNull()
                if (unpacked != null) return unpacked
            }
        }
        return null
    }
}
