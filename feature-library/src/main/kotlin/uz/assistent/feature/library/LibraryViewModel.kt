package uz.assistent.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.model.Conversation

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: ConversationRepository,
) : ViewModel() {

    val query = MutableStateFlow("")

    val items: StateFlow<List<Conversation>> = combine(repository.conversations(), query) { list, q ->
        val needle = q.trim()
        if (needle.isEmpty()) list else list.filter { it.title.contains(needle, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun rename(id: Long, title: String) {
        if (title.isNotBlank()) viewModelScope.launch { repository.rename(id, title.trim()) }
    }

    fun setPinned(id: Long, pinned: Boolean) {
        viewModelScope.launch { repository.setPinned(id, pinned) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}
