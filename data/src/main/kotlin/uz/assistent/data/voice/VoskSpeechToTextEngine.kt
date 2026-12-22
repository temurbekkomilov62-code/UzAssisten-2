package uz.assistent.data.voice

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import uz.assistent.domain.ai.SpeechToTextEngine
import uz.assistent.domain.ai.SttEngineStatus
import uz.assistent.domain.ai.SttEngineType
import uz.assistent.domain.model.WakeWordConfig

@Singleton
class VoskSpeechToTextEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : SpeechToTextEngine {

    override val type: SttEngineType = SttEngineType.VOSK_OFFLINE
    override val displayName: String = "Vosk offline o'zbek modeli"

    private val json = Json { ignoreUnknownKeys = true }
    private var cachedModel: Model? = null
    private var cachedModelPath: String? = null

    override fun checkStatus(): SttEngineStatus {
        val modelPath = VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_STT_MODEL_DIR)
            ?: VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_WAKE_MODEL_DIR)
        return if (modelPath != null) {
            SttEngineStatus(isAvailable = true, missingReason = null)
        } else {
            SttEngineStatus(
                isAvailable = false,
                missingReason = "Vosk o'zbek modeli topilmadi (${WakeWordConfig.VOSK_STT_MODEL_DIR})",
            )
        }
    }

    override suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (audioBytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Bo'sh audio"))
        }

        val status = checkStatus()
        if (!status.isAvailable) {
            return@withContext Result.failure(
                IllegalStateException(status.missingReason ?: "Vosk modeli topilmadi"),
            )
        }

        val modelPath = VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_STT_MODEL_DIR)
            ?: VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_WAKE_MODEL_DIR)
            ?: return@withContext Result.failure(IllegalStateException("Vosk modeli topilmadi"))

        runCatching {
            val model = getOrLoadModel(modelPath)
            Recognizer(model, 16000.0f).use { recognizer ->
                val buffer = ByteArray(4096)
                ByteArrayInputStream(audioBytes).use { inputStream ->
                    var nbytes: Int
                    while (inputStream.read(buffer).also { nbytes = it } >= 0) {
                        recognizer.acceptWaveForm(buffer, nbytes)
                    }
                }
                val rawJson = recognizer.finalResult
                val parsedText = json.parseToJsonElement(rawJson).jsonObject["text"]
                    ?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (parsedText.isEmpty()) {
                    throw IllegalStateException("Nutq aniqlanmadi")
                }
                parsedText
            }
        }
    }

    @Synchronized
    private fun getOrLoadModel(path: String): Model {
        if (cachedModel != null && cachedModelPath == path) {
            return cachedModel!!
        }
        cachedModel?.close()
        val loaded = Model(path)
        cachedModel = loaded
        cachedModelPath = path
        return loaded
    }
}
