package uz.assistent.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.Focus

@HiltViewModel
class HomeViewModel @Inject constructor(
    config: ConfigRepository,
    private val draftPrompt: DraftPromptRepository,
) : ViewModel() {
    val providerModel: StateFlow<String?> = config.ai
        .map { if (it.isUsable) it.model else null }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            config.ai.value.let { if (it.isUsable) it.model else null },
        )

    fun prepareLaunch(attachments: List<Attachment>, focus: Focus) {
        draftPrompt.setPending(attachments = attachments, focus = focus, spaceId = null)
    }
}
