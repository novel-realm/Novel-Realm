package com.novelrealm.mobile.feature.auth.form

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val EMAIL = "lectrice@example.com"
private const val PASSWORD = "motdepasse"

class AuthFieldTest {

    @Test
    fun aSignInNeedsBothFieldsAndSetsNoBoundOnThePassword() {
        assertNull(credentialError(EMAIL, "secret"))
        assertEquals(AuthField.Email, refused(" ", "secret"))
        assertEquals(AuthField.Password, refused(EMAIL, ""))
    }

    @Test
    fun aSignUpIsRefusedOutsideTheBoundsOfTheServer() {
        assertNull(credentialError(EMAIL, PASSWORD, pseudo = " Lia "))
        assertEquals(AuthField.Pseudo, refused(EMAIL, PASSWORD, pseudo = "Li "))
        assertEquals(AuthField.Pseudo, refused(EMAIL, PASSWORD, pseudo = "L".repeat(31)))
        assertEquals(AuthField.Password, refused(EMAIL, "court", pseudo = "Lia"))
        assertEquals(AuthField.Email, refused("", PASSWORD, pseudo = "Lia"))
    }

    @Test
    fun aNewPasswordOverTheBytesTheServerHashesIsRefused() {
        assertNull(credentialError(EMAIL, "a".repeat(72), pseudo = "Lia"))
        assertEquals(AuthField.Password, refused(EMAIL, "a".repeat(73), pseudo = "Lia"))
        assertEquals(AuthField.Password, refused(EMAIL, "é".repeat(40), pseudo = "Lia"))
    }

    @Test
    fun aSignUpNeverShowsItsPasswordAsThePseudo() {
        assertEquals(AuthField.Pseudo, refused(EMAIL, PASSWORD, pseudo = PASSWORD))
        assertEquals(AuthField.Pseudo, refused(EMAIL, PASSWORD, pseudo = " MotDePasse "))
        assertNull(credentialError(EMAIL, PASSWORD, pseudo = "motdepasse2"))
    }

    @Test
    fun everyFieldLeftEmptySaysWhatItLacksAtOnce() {
        assertEquals(mapOf(
            AuthField.Pseudo to UiText.Resource(R.string.auth_username_hint),
            AuthField.Email to UiText.Resource(R.string.auth_email_hint),
            AuthField.Password to UiText.Resource(R.string.auth_password_minimum_hint),
        ), credentialError("", "", pseudo = "")?.fieldErrors)

        assertEquals(mapOf(
            AuthField.Email to UiText.Resource(R.string.auth_email_hint),
            AuthField.Password to UiText.Resource(R.string.auth_password_hint),
        ), credentialError("", "")?.fieldErrors)
    }

    private fun refused(email: String, password: String, pseudo: String? = null): AuthField? =
        credentialError(email, password, pseudo)?.field
}
