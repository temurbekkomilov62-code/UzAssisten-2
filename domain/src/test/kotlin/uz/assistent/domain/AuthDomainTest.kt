package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.auth.AuthValidation
import uz.assistent.domain.auth.PasswordHasher
import uz.assistent.domain.auth.UserAccount

class AuthDomainTest {

    @Test
    fun passwordHasher_usesUniqueSaltsAndVerifiesCorrectPassword() {
        val h1 = PasswordHasher.hash("SirliParol123!")
        val h2 = PasswordHasher.hash("SirliParol123!")

        assertNotEquals(h1.saltHex, h2.saltHex)
        assertNotEquals(h1.hashHex, h2.hashHex)
        assertEquals(32, h1.saltHex.length) // 16 bytes -> 32 hex chars
        assertEquals(64, h1.hashHex.length) // 32 bytes -> 64 hex chars

        assertTrue(PasswordHasher.verify("SirliParol123!", h1.hashHex, h1.saltHex))
        assertTrue(PasswordHasher.verify("SirliParol123!", h2.hashHex, h2.saltHex))
        assertFalse(PasswordHasher.verify("NotogriParol", h1.hashHex, h1.saltHex))
        assertFalse(PasswordHasher.verify("SirliParol123!", "bad-hex", h1.saltHex))
        assertFalse(PasswordHasher.verify("SirliParol123!", h1.hashHex, ""))
    }

    @Test
    fun passwordHasher_hexRoundTrip() {
        val original = byteArrayOf(0x00, 0x0F, 0x7A, 0xFF.toByte(), 0x42)
        val hex = PasswordHasher.bytesToHex(original)
        assertEquals("000f7aff42", hex)
        assertTrue(original.contentEquals(PasswordHasher.hexToBytes(hex)))
    }

    @Test
    fun registrationValidation_catchesEmptyNameBadEmailShortPasswordAndMismatch() {
        val errors = AuthValidation.validateRegistration(
            name = "   ",
            email = "not-an-email",
            password = "short",
            confirmPassword = "other",
        )
        assertTrue(errors.hasErrors)
        assertEquals(AuthValidation.MSG_NAME_EMPTY, errors.name)
        assertEquals(AuthValidation.MSG_EMAIL_INVALID, errors.email)
        assertEquals(AuthValidation.MSG_PASSWORD_SHORT, errors.password)
        assertEquals(AuthValidation.MSG_PASSWORD_MISMATCH, errors.confirmPassword)
    }

    @Test
    fun registrationValidation_passesValidInputAndNormalizesEmail() {
        val errors = AuthValidation.validateRegistration(
            name = "Sardor Abduvaliyev",
            email = "  Sardor@UzAssistent.UZ ",
            password = "password123",
            confirmPassword = "password123",
        )
        assertFalse(errors.hasErrors)
        assertNull(errors.name)
        assertNull(errors.email)
        assertNull(errors.password)
        assertNull(errors.confirmPassword)
        assertEquals("sardor@uzassistent.uz", AuthValidation.normalizeEmail("  Sardor@UzAssistent.UZ "))
    }

    @Test
    fun userAccount_computesInitialsCorrectly() {
        assertEquals("SA", UserAccount(1, "Sardor Abduvaliyev", "s@a.uz").initials)
        assertEquals("SA", UserAccount(2, "Sardor", "s@a.uz").initials)
        assertEquals("U", UserAccount(3, "", "u@a.uz").initials)
    }
}
