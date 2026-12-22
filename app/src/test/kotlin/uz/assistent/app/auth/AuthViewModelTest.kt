package uz.assistent.app.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.assistent.domain.auth.AuthRepository
import uz.assistent.domain.auth.AuthResult
import uz.assistent.domain.auth.AuthSessionState
import uz.assistent.domain.auth.AuthValidation
import uz.assistent.domain.auth.PasswordHasher
import uz.assistent.domain.auth.UserAccount

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun register_validInput_createsUserClearsPasswordAndBlocksDuplicateEmail() = runTest(testDispatcher) {
        val repo = InMemoryAuthRepository()
        val vm = AuthViewModel(repo)

        vm.setMode(AuthUiMode.REGISTER)
        vm.onNameChange("Sardor Aliyev")
        vm.onEmailChange("Sardor@UzAssistent.uz")
        vm.onPasswordChange("Secure123")
        vm.onConfirmPasswordChange("Secure123")
        vm.submit()
        runCurrent()

        assertTrue(repo.authState.value is AuthSessionState.Authenticated)
        assertEquals("", vm.uiState.value.password)
        assertEquals("", vm.uiState.value.confirmPassword)
        assertNull(vm.uiState.value.generalError)

        // Second registration with same email (different casing & spaces) must fail cleanly
        repo.logout()
        vm.setMode(AuthUiMode.REGISTER)
        vm.onNameChange("Boshqa Ism")
        vm.onEmailChange("  sardor@uzassistent.uz ")
        vm.onPasswordChange("AnotherPass99")
        vm.onConfirmPasswordChange("AnotherPass99")
        vm.submit()
        runCurrent()

        assertEquals(AuthValidation.MSG_EMAIL_EXISTS, vm.uiState.value.fieldErrors.email)
        assertTrue(repo.authState.value is AuthSessionState.Unauthenticated)
    }

    @Test
    fun login_wrongPasswordOrUnknownEmail_showsGenericUzbekError() = runTest(testDispatcher) {
        val repo = InMemoryAuthRepository()
        repo.register("Aziza", "aziza@test.uz", "MySecret88", "MySecret88")
        repo.logout()

        val vm = AuthViewModel(repo)
        vm.onEmailChange("aziza@test.uz")
        vm.onPasswordChange("WrongPass123")
        vm.submit()
        runCurrent()

        assertEquals(AuthValidation.MSG_INVALID_CREDENTIALS, vm.uiState.value.generalError)
        assertTrue(repo.authState.value is AuthSessionState.Unauthenticated)

        vm.onEmailChange("missing@test.uz")
        vm.onPasswordChange("MySecret88")
        vm.submit()
        runCurrent()

        assertEquals(AuthValidation.MSG_INVALID_CREDENTIALS, vm.uiState.value.generalError)
    }

    @Test
    fun register_invalidFields_showsInlineErrorsAndSkipsRepository() = runTest(testDispatcher) {
        val repo = InMemoryAuthRepository()
        val vm = AuthViewModel(repo)

        vm.setMode(AuthUiMode.REGISTER)
        vm.onNameChange("")
        vm.onEmailChange("bad-email")
        vm.onPasswordChange("123")
        vm.onConfirmPasswordChange("456")
        vm.submit()
        runCurrent()

        val errs = vm.uiState.value.fieldErrors
        assertNotNull(errs.name)
        assertNotNull(errs.email)
        assertNotNull(errs.password)
        assertNotNull(errs.confirmPassword)
        assertEquals(0, repo.registerCalls)
    }

    @Test
    fun switchingMode_clearsPasswordsAndErrors() = runTest(testDispatcher) {
        val repo = InMemoryAuthRepository()
        val vm = AuthViewModel(repo)

        vm.onEmailChange("bad")
        vm.onPasswordChange("secret123")
        vm.submit()
        runCurrent()

        vm.setMode(AuthUiMode.REGISTER)
        assertEquals("", vm.uiState.value.password)
        assertEquals("", vm.uiState.value.confirmPassword)
        assertNull(vm.uiState.value.fieldErrors.email)
        assertNull(vm.uiState.value.generalError)
    }

    private class InMemoryAuthRepository : AuthRepository {
        private data class StoredUser(
            val account: UserAccount,
            val passwordHash: String,
            val salt: String,
        )

        private var nextId = 1L
        private val usersByEmail = mutableMapOf<String, StoredUser>()
        var registerCalls = 0

        override val authState = MutableStateFlow<AuthSessionState>(AuthSessionState.Unauthenticated)
        override val currentUser = MutableStateFlow<UserAccount?>(null)

        override suspend fun register(
            name: String,
            email: String,
            password: String,
            confirmPassword: String,
        ): AuthResult {
            registerCalls++
            val errors = AuthValidation.validateRegistration(name, email, password, confirmPassword)
            if (errors.hasErrors) return AuthResult.ValidationError(errors)

            val normalized = AuthValidation.normalizeEmail(email)
            if (usersByEmail.containsKey(normalized)) return AuthResult.EmailAlreadyExists

            val hashed = PasswordHasher.hash(password)
            val account = UserAccount(id = nextId++, name = name.trim(), email = normalized, createdAt = 1L)
            usersByEmail[normalized] = StoredUser(account, hashed.hashHex, hashed.saltHex)
            currentUser.value = account
            authState.value = AuthSessionState.Authenticated(account)
            return AuthResult.Success(account)
        }

        override suspend fun login(email: String, password: String): AuthResult {
            val normalized = AuthValidation.normalizeEmail(email)
            val stored = usersByEmail[normalized] ?: return AuthResult.InvalidCredentials
            if (!PasswordHasher.verify(password, stored.passwordHash, stored.salt)) {
                return AuthResult.InvalidCredentials
            }
            currentUser.value = stored.account
            authState.value = AuthSessionState.Authenticated(stored.account)
            return AuthResult.Success(stored.account)
        }

        override suspend fun logout() {
            currentUser.value = null
            authState.value = AuthSessionState.Unauthenticated
        }

        override suspend fun updateProfile(userId: Long, name: String, avatarPath: String?): AuthResult {
            val entry = usersByEmail.entries.firstOrNull { it.value.account.id == userId }
                ?: return AuthResult.Error("Topilmadi")
            val updated = entry.value.account.copy(name = name.trim(), avatarPath = avatarPath)
            usersByEmail[entry.key] = entry.value.copy(account = updated)
            currentUser.value = updated
            authState.value = AuthSessionState.Authenticated(updated)
            return AuthResult.Success(updated)
        }
    }
}
