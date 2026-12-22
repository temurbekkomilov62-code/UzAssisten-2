package uz.assistent.feature.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.SpaceRepository
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.Space

@HiltViewModel
class SpacesViewModel @Inject constructor(
    private val repository: SpaceRepository,
) : ViewModel() {

    val spaces: StateFlow<List<Space>> = repository.spaces()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureBuiltins()
        }
    }

    fun saveSpace(name: String, description: String, instructions: String, iconKey: String, focus: Focus) {
        if (name.isBlank() || instructions.isBlank()) return
        viewModelScope.launch {
            repository.save(
                Space(
                    name = name.trim(),
                    description = description.trim(),
                    instructions = instructions.trim(),
                    defaultFocus = focus,
                    iconKey = iconKey.ifBlank { "psychology" },
                    isBuiltin = false,
                ),
            )
        }
    }

    fun deleteSpace(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}
