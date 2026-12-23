package com.novelrealm.mobile.feature.auth.login

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginUiStateTest {

    @Test
    fun anErrorReplacesTheExpiryNotice() {
        assertTrue(LoginUiState(sessionExpired = true).showsExpiryNotice)
        assertFalse(LoginUiState(sessionExpired = true, error = UiText.Raw("server error")).showsExpiryNotice)
    }

    @Test
    fun aDeletedAccountIsNamedInPlaceOfAnExpiredSession() {
        assertEquals(R.string.error_session_expired_message, LoginUiState(sessionExpired = true).expiryNotice)
        assertEquals(R.string.error_api_account_deleted,
            LoginUiState(sessionExpired = true, accountDeleted = true).expiryNotice)
    }
}
