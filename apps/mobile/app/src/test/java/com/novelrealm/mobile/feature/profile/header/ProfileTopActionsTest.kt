package com.novelrealm.mobile.feature.profile.header

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.overview.ProfileUiState
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileTopActionsTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val navigation = ProfileNavigation({}, {}, {}, {}, {})

    @Test
    fun aBlockedMemberCanStillBeReportedFromTheMenu() {
        val api = MemberApiFixture().apply { blocked = true }
        val profile = runBlocking { api.members.profile(MEMBER_ID).dataOrNull() }

        screen.show { Row { ProfileTopActions(ProfileUiState(profile = profile), navigation) {} } }
        compose.onNodeWithContentDescription(text(R.string.profile_options_label)).performClick()

        compose.onNodeWithText(text(R.string.common_report)).assertExists()
        compose.onNodeWithText(text(R.string.common_block)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.common_mute)).assertDoesNotExist()
    }

    private fun text(id: Int) = compose.activity.getString(id)
}
