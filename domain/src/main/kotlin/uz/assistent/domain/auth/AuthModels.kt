package uz.assistent.domain.auth

import kotlinx.coroutines.flow.Flow

/**
 * Foydalanuvchi akkaunti (parol va salt hech qachon bu modelda saqlanmaydi).
 */
data class UserAccount(
    val id: Long,
    val name: String,
    val email: String,
    val avatarPath: String? = null,
    val createdAt: Long = 0L,
) {
    /** Avatar rasmi yo'q bo'lganda ism bosh harflari ko'rsatiladi. */
    val initials: String
        get() {
            val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> email.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            }
        }
}

sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object Unauthenticated : AuthSessionState
    data class Authenticated(val user: UserAccount) : AuthSessionState
}

data class AuthFieldErrors(
    val name: String? = null,
    val email: String? = null,
    val password: String? = null,
    val confirmPassword: String? = null,
) {
    val hasErrors: Boolean
        get() = name != null || email != null || password != null || confirmPassword != null
}

sealed interface AuthResult {
    data class Success(val account: UserAccount) : AuthResult
    data object InvalidCredentials : AuthResult
    data object EmailAlreadyExists : AuthResult
    data class ValidationError(val errors: AuthFieldErrors) : AuthResult
    data class Error(val message: String) : AuthResult
}

object AuthValidation {
    const val MIN_PASSWORD_LENGTH = 8

    const val MSG_NAME_EMPTY = "Ismingizni kiriting"
    const val MSG_EMAIL_INVALID = "Email manzil noto'g'ri kiritilgan"
    const val MSG_PASSWORD_SHORT = "Parol kamida 8 ta belgidan iborat bo'lishi kerak"
    const val MSG_PASSWORD_MISMATCH = "Parollar bir-biriga mos kelmadi"
    const val MSG_EMAIL_EXISTS = "Bu email bilan akkaunt bor. Kirishni tanlang."
    const val MSG_INVALID_CREDENTIALS = "Email yoki parol noto'g'ri"

    private val EMAIL_REGEX = Regex(
        "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$",
    )

    fun normalizeEmail(email: String): String = email.trim().lowercase()

    fun isValidEmail(email: String): Boolean {
        val normalized = normalizeEmail(email)
        return normalized.isNotEmpty() && EMAIL_REGEX.matches(normalized)
    }

    fun validateRegistration(
        name: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): AuthFieldErrors = AuthFieldErrors(
        name = if (name.trim().isEmpty()) MSG_NAME_EMPTY else null,
        email = if (!isValidEmail(email)) MSG_EMAIL_INVALID else null,
        password = if (password.length < MIN_PASSWORD_LENGTH) MSG_PASSWORD_SHORT else null,
        confirmPassword = if (confirmPassword != password) MSG_PASSWORD_MISMATCH else null,
    )

    fun validateLogin(
        email: String,
        password: String,
    ): AuthFieldErrors = AuthFieldErrors(
        email = if (!isValidEmail(email)) MSG_EMAIL_INVALID else null,
        password = if (password.isEmpty()) MSG_PASSWORD_SHORT else null,
    )
}

interface AuthRepository {
    val authState: Flow<AuthSessionState>
    val currentUser: Flow<UserAccount?>

    suspend fun register(
        name: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): AuthResult

    suspend fun login(
        email: String,
        password: String,
    ): AuthResult

    suspend fun logout()

    suspend fun updateProfile(
        userId: Long,
        name: String,
        avatarPath: String?,
    ): AuthResult
}
