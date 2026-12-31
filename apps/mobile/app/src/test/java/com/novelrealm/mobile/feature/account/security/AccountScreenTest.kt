package com.novelrealm.mobile.feature.account.security

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The account page of a phone the server does not answer: what waits to sync leaves only by signing out from here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class AccountScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theIdentityRowOpensTheWholeProfileEditor() {
        val actions = mutableListOf<AccountAction>()

        compose.setContent {
            AccountContent(AccountUiState(pseudo = "Mira"), { actions += it }, {})
        }

        compose.onNodeWithText("Photo, username, bio, showcase").assertIsDisplayed()
        compose.onNodeWithText("Edit profile").performClick()

        assertEquals(listOf<AccountAction>(AccountAction.EditProfile), actions)
    }

    @Test
    fun aPhoneThatCannotReachTheServerStillSignsOut() {
        val actions = mutableListOf<AccountAction>()

        compose.setContent {
            AccountContent(AccountUiState(loadError = ApiResult.Error(null, "offline")), { actions += it }, {})
        }

        compose.onNodeWithText("Sign out").assertIsDisplayed().performClick()

        assertEquals(listOf<AccountAction>(AccountAction.Logout), actions)
    }
}
