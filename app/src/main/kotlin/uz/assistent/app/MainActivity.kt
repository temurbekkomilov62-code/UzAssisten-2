package uz.assistent.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.app.navigation.SharedLaunchRequest
import uz.assistent.app.navigation.UzAssistentApp
import uz.assistent.app.reminder.ReminderReceiver
import uz.assistent.app.wakeword.WakeWordService
import uz.assistent.app.widget.UzAssistentWidgetProvider
import uz.assistent.core.ui.AttachmentReader
import uz.assistent.core.ui.theme.UzTheme
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.repository.SettingsRepository

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var draftPromptRepository: DraftPromptRepository

    private val sharedRequest = MutableStateFlow<SharedLaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleIncomingIntent(intent)
        setContent {
            val pendingShare by sharedRequest.collectAsStateWithLifecycle()
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            UzTheme(style = settings.themeStyle, darkMode = settings.darkMode) {
                UzAssistentApp(
                    sharedRequest = pendingShare,
                    onSharedConsumed = { sharedRequest.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.getBooleanExtra(WakeWordService.EXTRA_WAKE_WORD_TRIGGER, false)) {
            intent.removeExtra(WakeWordService.EXTRA_WAKE_WORD_TRIGGER)
            sharedRequest.value = SharedLaunchRequest(
                id = UUID.randomUUID().toString(),
                openVoice = true,
                autoStartListening = true,
            )
            return
        }

        val widgetAction = intent.getStringExtra(UzAssistentWidgetProvider.EXTRA_WIDGET_ACTION)
        if (!widgetAction.isNullOrBlank()) {
            intent.removeExtra(UzAssistentWidgetProvider.EXTRA_WIDGET_ACTION)
            when (widgetAction) {
                UzAssistentWidgetProvider.ACTION_VOICE ->
                    sharedRequest.value = SharedLaunchRequest(id = UUID.randomUUID().toString(), openVoice = true)
                UzAssistentWidgetProvider.ACTION_CHAT ->
                    sharedRequest.value = SharedLaunchRequest(id = UUID.randomUUID().toString(), query = null)
                UzAssistentWidgetProvider.ACTION_CREATIVE ->
                    sharedRequest.value = SharedLaunchRequest(
                        id = UUID.randomUUID().toString(),
                        query = "Menga chiroyli rasm yoki PDF fayl yaratib berishda yordam ber. Nima tayyorlaylik?",
                    )
            }
            return
        }

        val reminderPrompt = intent.getStringExtra(ReminderReceiver.EXTRA_WIDGET_PROMPT)
        if (!reminderPrompt.isNullOrBlank()) {
            intent.removeExtra(ReminderReceiver.EXTRA_WIDGET_PROMPT)
            sharedRequest.value = SharedLaunchRequest(id = UUID.randomUUID().toString(), query = reminderPrompt)
            return
        }

        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
        val mime = intent.type.orEmpty()

        val uris: List<Uri> = when (action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }

        if (sharedText.isEmpty() && uris.isEmpty()) return

        lifecycleScope.launch {
            val loadedAttachments = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val actualMime = contentResolver.getType(uri) ?: mime
                    if (actualMime.startsWith("image/")) {
                        AttachmentReader.fromImageUri(this@MainActivity, uri)
                    } else {
                        AttachmentReader.fromDocumentUri(this@MainActivity, uri)
                    }
                }
            }
            if (loadedAttachments.isNotEmpty()) {
                draftPromptRepository.setPending(attachments = loadedAttachments)
            }
            val combinedText = listOf(subject, sharedText).filter { it.isNotBlank() }.distinct().joinToString("\n")
            val query = when {
                combinedText.startsWith("http://") || combinedText.startsWith("https://") ->
                    "Ushbu havolani o'qib, asosiy xulosalarni ber: $combinedText"
                combinedText.isNotBlank() -> combinedText
                else -> "Biriktirilgan fayl yoki rasmni tahlil qil"
            }
            sharedRequest.value = SharedLaunchRequest(id = UUID.randomUUID().toString(), query = query)
        }
    }
}
