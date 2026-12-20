package uz.assistent.data.voice

import android.content.Context
import android.util.Log
import java.io.File
import org.vosk.android.StorageService

object VoskModelUtils {
    private const val TAG = "VoskModelUtils"

    fun isModelPresent(context: Context, modelDirName: String): Boolean {
        // 1. Check internal storage: filesDir/modelDirName
        val internalFile = File(context.filesDir, modelDirName)
        if (internalFile.exists() && (internalFile.isDirectory && internalFile.list()?.isNotEmpty() == true)) {
            return true
        }

        // 2. Check external files dir: Android/data/<pkg>/files/models/modelDirName
        val externalModels = context.getExternalFilesDir("models")
        if (externalModels != null) {
            val extDir = File(externalModels, modelDirName)
            if (extDir.exists() && extDir.isDirectory && extDir.list()?.isNotEmpty() == true) {
                return true
            }
        }

        // 3. Check assets root or assets/models
        val inAssets = runCatching {
            val rootAssets = context.assets.list("") ?: emptyArray()
            if (rootAssets.contains(modelDirName)) return@runCatching true
            val modelsAssets = context.assets.list("models") ?: emptyArray()
            modelsAssets.contains(modelDirName)
        }.getOrDefault(false)

        return inAssets
    }

    /**
     * Modelning to'liq fayl tizimidagi yo'lini qaytaradi.
     * Agar model faqat assetslarda bo'lsa, uni xavfsiz ravishda filesDir ga ochib beradi.
     */
    fun resolveModelPath(context: Context, modelDirName: String): String? {
        val internalFile = File(context.filesDir, modelDirName)
        if (internalFile.exists() && internalFile.isDirectory && internalFile.list()?.isNotEmpty() == true) {
            return internalFile.absolutePath
        }

        val externalModels = context.getExternalFilesDir("models")
        if (externalModels != null) {
            val extDir = File(externalModels, modelDirName)
            if (extDir.exists() && extDir.isDirectory && extDir.list()?.isNotEmpty() == true) {
                return extDir.absolutePath
            }
        }

        // Check if assets root or assets/models contain it, then unpack/sync to filesDir
        val assetSourcePath = runCatching {
            val rootAssets = context.assets.list("") ?: emptyArray()
            if (rootAssets.contains(modelDirName)) return@runCatching modelDirName
            val modelsAssets = context.assets.list("models") ?: emptyArray()
            if (modelsAssets.contains(modelDirName)) return@runCatching "models/$modelDirName"
            null
        }.getOrNull()

        if (assetSourcePath != null) {
            return runCatching {
                StorageService.sync(context, assetSourcePath, modelDirName)
            }.onFailure {
                Log.w(TAG, "Failed to unpack asset model $assetSourcePath: ${it.message}")
            }.getOrNull()
        }

        return null
    }
}
