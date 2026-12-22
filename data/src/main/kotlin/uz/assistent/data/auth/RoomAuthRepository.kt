package uz.assistent.data.auth

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import uz.assistent.data.db.UserDao
import uz.assistent.data.db.UserEntity
import uz.assistent.domain.auth.AuthFieldErrors
import uz.assistent.domain.auth.AuthRepository
import uz.assistent.domain.auth.AuthResult
import uz.assistent.domain.auth.AuthSessionState
import uz.assistent.domain.auth.AuthValidation
import uz.assistent.domain.auth.PasswordHasher
import uz.assistent.domain.auth.UserAccount

private val Context.authSessionStore by preferencesDataStore(name = "auth_session")

/**
 * Lokal email/parol autentifikatsiya repozitoriyasi.
 * DataStore'da faqat faol userId saqlanadi; parol hech qachon ochiq saqlanmaydi va loglanmaydi.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class RoomAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userDao: UserDao,
) : AuthRepository {

    private object Keys {
        val activeUserId = longPreferencesKey("active_user_id")
    }

    private val activeUserIdFlow: Flow<Long?> = context.authSessionStore.data
        .map { prefs -> prefs[Keys.activeUserId]?.takeIf { it > 0L } }
        .distinctUntilChanged()

    override val currentUser: Flow<UserAccount?> = flow {
        val user = ensureDefaultUser()
        emitAll(userDao.observeById(user.id).map { it?.toDomain() ?: user.toDomain() })
    }

    private suspend fun ensureDefaultUser(): UserEntity {
        val activeId = context.authSessionStore.data.first()[Keys.activeUserId]
        if (activeId != null && activeId > 0L) {
            val existing = withContext(Dispatchers.IO) { userDao.findById(activeId) }
            if (existing != null) return existing
        }
        val found = withContext(Dispatchers.IO) { userDao.findByEmail(DEFAULT_EMAIL) }
        val user = found ?: run {
            val entity = UserEntity(
                name = DEFAULT_NAME,
                email = DEFAULT_EMAIL,
                passwordHash = "",
                salt = "",
                avatarPath = null,
                createdAt = System.currentTimeMillis(),
            )
            val inserted = runCatching {
                withContext(Dispatchers.IO) { userDao.insert(entity) }
            }.getOrNull()
            if (inserted != null && inserted > 0L) {
                entity.copy(id = inserted)
            } else {
                withContext(Dispatchers.IO) { userDao.findByEmail(DEFAULT_EMAIL) } ?: entity.copy(id = 1L)
            }
        }
        if (user.id > 0L) setActiveUserId(user.id)
        return user
    }

    override val authState: Flow<AuthSessionState> = currentUser
        .map { user ->
            if (user != null) AuthSessionState.Authenticated(user) else AuthSessionState.Unauthenticated
        }

    override suspend fun register(
        name: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): AuthResult {
        val fieldErrors = AuthValidation.validateRegistration(name, email, password, confirmPassword)
        if (fieldErrors.hasErrors) {
            return AuthResult.ValidationError(fieldErrors)
        }

        val normalizedEmail = AuthValidation.normalizeEmail(email)
        val trimmedName = name.trim()

        val existing = withContext(Dispatchers.IO) { userDao.findByEmail(normalizedEmail) }
        if (existing != null) {
            return AuthResult.EmailAlreadyExists
        }

        val hashed = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
        val now = System.currentTimeMillis()
        val entity = UserEntity(
            name = trimmedName,
            email = normalizedEmail,
            passwordHash = hashed.hashHex,
            salt = hashed.saltHex,
            avatarPath = null,
            createdAt = now,
        )

        return try {
            val id = withContext(Dispatchers.IO) { userDao.insert(entity) }
            setActiveUserId(id)
            AuthResult.Success(entity.copy(id = id).toDomain())
        } catch (_: SQLiteConstraintException) {
            AuthResult.EmailAlreadyExists
        } catch (_: Exception) {
            AuthResult.Error("Ro'yxatdan o'tishda xatolik yuz berdi")
        }
    }

    override suspend fun login(email: String, password: String): AuthResult {
        val normalizedEmail = AuthValidation.normalizeEmail(email)
        if (normalizedEmail.isEmpty() || password.isEmpty()) {
            return AuthResult.ValidationError(
                AuthFieldErrors(
                    email = if (!AuthValidation.isValidEmail(email)) AuthValidation.MSG_EMAIL_INVALID else null,
                    password = if (password.isEmpty()) AuthValidation.MSG_PASSWORD_SHORT else null,
                ),
            )
        }
        if (!AuthValidation.isValidEmail(normalizedEmail)) {
            return AuthResult.ValidationError(
                AuthFieldErrors(email = AuthValidation.MSG_EMAIL_INVALID),
            )
        }

        val user = withContext(Dispatchers.IO) { userDao.findByEmail(normalizedEmail) }
            ?: return AuthResult.InvalidCredentials

        val matches = withContext(Dispatchers.Default) {
            PasswordHasher.verify(password, user.passwordHash, user.salt)
        }
        if (!matches) {
            return AuthResult.InvalidCredentials
        }

        setActiveUserId(user.id)
        return AuthResult.Success(user.toDomain())
    }

    override suspend fun logout() {
        context.authSessionStore.edit { prefs ->
            prefs.remove(Keys.activeUserId)
        }
    }

    override suspend fun updateProfile(userId: Long, name: String, avatarPath: String?): AuthResult {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            return AuthResult.ValidationError(AuthFieldErrors(name = AuthValidation.MSG_NAME_EMPTY))
        }
        return try {
            withContext(Dispatchers.IO) {
                userDao.updateProfile(userId, trimmedName, avatarPath)
            }
            val updated = withContext(Dispatchers.IO) { userDao.findById(userId) }
                ?: return AuthResult.Error("Foydalanuvchi topilmadi")
            AuthResult.Success(updated.toDomain())
        } catch (_: Exception) {
            AuthResult.Error("Profilni yangilashda xatolik yuz berdi")
        }
    }

    private suspend fun setActiveUserId(userId: Long) {
        context.authSessionStore.edit { prefs ->
            prefs[Keys.activeUserId] = userId
        }
    }

    private fun UserEntity.toDomain() = UserAccount(
        id = id,
        name = name,
        email = email,
        avatarPath = avatarPath,
        createdAt = createdAt,
    )

    companion object {
        const val DEFAULT_NAME = "Komilov Temurbek"
        const val DEFAULT_EMAIL = "local@uzassistent.app"
    }
}
