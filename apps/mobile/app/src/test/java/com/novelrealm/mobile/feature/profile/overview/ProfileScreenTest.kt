package com.novelrealm.mobile.feature.profile.overview

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileScreenTest {
    @get:Rule val screen = ScreenshotRule()
    private val api = MemberApiFixture()

    @Test
    fun aNotificationLeadingToTheProfileShownReadsItAgainOnce() {
        val asked = MutableStateFlow(false)
        api.privateAccount = true
        api.relation = MemberRelationStatus.REQUESTED
        show(ReadAgain(asked) { asked.value = false })
        assertShown(R.string.ui_follow_pending_label)

        api.relation = MemberRelationStatus.NONE
        asked.value = true

        assertShown(R.string.ui_follow_follow_label)
        assertEquals(2, api.reads.size)
        assertEquals(false, asked.value)
    }

    private fun assertShown(label: Int) {
        screen.compose.onNodeWithText(screen.compose.activity.getString(label)).assertIsDisplayed()
    }

    private fun show(readAgain: ReadAgain) {
        val model = ProfileViewModel(SavedStateHandle(mapOf("userId" to MEMBER_ID)), api.members, api.relationships,
            userRepository())
        screen.provide(ProfileViewModel::class.java, model)
        screen.show { ProfileScreen(ProfileNavigation({}, {}, {}, {}, {}, readAgain = readAgain)) }
    }
}
