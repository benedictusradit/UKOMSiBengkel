package com.example.sibengkel2.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordPolicyTest {
    @Test
    fun shortPasswordIsRejected() {
        assertEquals("Password minimal 8 karakter.", PasswordPolicy.validationError("Ab1!"))
    }

    @Test
    fun weakCompositionIsRejected() {
        assertEquals(
            "Password harus mengandung huruf besar, angka, simbol.",
            PasswordPolicy.validationError("password")
        )
    }

    @Test
    fun strongPasswordIsAccepted() {
        assertNull(PasswordPolicy.validationError("Password123!"))
        assertTrue(PasswordPolicy.isValid("Password123!"))
    }
}
