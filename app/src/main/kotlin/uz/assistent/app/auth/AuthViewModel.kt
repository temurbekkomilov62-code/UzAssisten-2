package uz.assistent.app.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.assistent.domain.auth.AuthFieldErrors
import uz.assistent.domain.auth.AuthRepository
import uz.assistent.domain.auth.AuthResult
import uz.assistent.domain.auth.AuthValidation

enum class AuthUiMode { LOGIN, REGISTER }

data class AuthUiState(
    val mode: AuthUiMode = AuthUiMode.LOGIN,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val fieldErrors: AuthFieldErrors = AuthFieldErrors(),
    val generalError: String? = null,
    val isSubmitting: Boolean = false,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setMode(mode: AuthUiMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                password = "",
                confirmPassword = "",
                fieldErrors = AuthFieldErrors(),
                generalError = null,
            )
        }
    }

    fun onNameChange(value: String) {
        _uiState.update {
            it.copy(
                name = value,
                fieldErrors = it.fieldErrors.copy(name = null),
                generalError = null,
            )
        }
    }

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(
                email = value,
                fieldErrors = it.fieldErrors.copy(email = null),
                generalError = null,
            )
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                fieldErrors = it.fieldErrors.copy(password = null),
                generalError = null,
            )
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                confirmPassword = value,
                fieldErrors = it.fieldErrors.copy(confirmPassword = null),
                generalError = null,
            )
        }
    }

    fun submit() {
        val state = _uiState.value
        if (state.isSubmitting) return

        val preErrors = when (state.mode) {
            AuthUiMode.LOGIN -> AuthValidation.validateLogin(state.email, state.password)
            AuthUiMode.REGISTER -> AuthValidation.validateRegistration(
                name = state.name,
                email = state.email,
                password = state.password,
                confirmPassword = state.confirmPassword,
            )
        }
        if (preErrors.hasErrors) {
            _uiState.update { it.copy(fieldErrors = preErrors, generalError = null) }
            return
        }

        _uiState.update { it.copy(isSubmitting = true, fieldErrors = AuthFieldErrors(), generalError = null) }

        viewModelScope.launch {
            val result = when (state.mode) {
                AuthUiMode.LOGIN -> authRepository.login(
                    email = state.email,
                    password = state.password,
                )
                AuthUiMode.REGISTER -> authRepository.register(
                    name = state.name,
                    email = state.email,
                    password = state.password,
                    confirmPassword = state.confirmPassword,
                )
            }

            when (result) {
                is AuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            password = "",
                            confirmPassword = "",
                            isSubmitting = false,
                            fieldErrors = AuthFieldErrors(),
                            generalError = null,
                        )
                    }
                }
                AuthResult.InvalidCredentials -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            generalError = AuthValidation.MSG_INVALID_CREDENTIALS,
                        )
                    }
                }
                AuthResult.EmailAlreadyExists -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            fieldErrors = it.fieldErrors.copy(email = AuthValidation.MSG_EMAIL_EXISTS),
                        )
                    }
                }
                is AuthResult.ValidationError -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            fieldErrors = result.errors,
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            generalError = result.message,
                        )
                    }
                }
            }
        }
    }
}
