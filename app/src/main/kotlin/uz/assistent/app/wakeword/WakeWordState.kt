package uz.assistent.app.wakeword

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** WakeWordService va UI/Controller o'rtasidagi umumiy xotira holati. */
internal object WakeWordState {
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun setListening(listening: Boolean) {
        _isListening.value = listening
    }

    fun setError(message: String?) {
        _lastError.value = message
    }
}
