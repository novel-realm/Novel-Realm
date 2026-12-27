package com.novelrealm.mobile.feature.profile.content

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabMember
import com.novelrealm.mobile.feature.profile.pager.ProfileTabNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileTabFrameTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun undoStaysInReachAsTheHeaderPushesTheTabBelowTheScreen() {
        val member = ProfileTabMember(1, "Mira", owner = true, preview = false)
        val args = ProfileTabArgs(member, ProfileTabNavigation({}, {}, {}), PaddingValues(bottom = 48.dp),
            emptyFlow(), emptyFlow())
        val header = mutableStateOf(0.dp)
        val results = mutableListOf<NrNoticeResult>()
        val notice = NrNotice("quote", "Quote deleted", "Undo")
        val notices = NrNoticeQueue(listOf(notice)) { _, result -> results += result }
        screen.show {
            val frame = Modifier.offset { IntOffset(0, header.value.roundToPx()) }
            ProfileTabFrame(args, notices, frame) {}
        }

        val undo = screen.compose.onNodeWithText("Undo")
        val position = undo.assertIsDisplayed().getUnclippedBoundsInRoot()
        header.value = 180.dp

        assertEquals(position, undo.assertIsDisplayed().getUnclippedBoundsInRoot())
        undo.performClick()
        screen.compose.waitForIdle()
        assertEquals(listOf(NrNoticeResult.Performed), results)
    }
}
