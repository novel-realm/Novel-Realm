package com.novelrealm.mobile.feature.profile.stats

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabMember
import com.novelrealm.mobile.feature.profile.pager.ProfileTabNavigation
import com.novelrealm.mobile.testing.MainDispatcherRule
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileStatsPanelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun aTabComposedAnewOverTheSameViewModelReadsTheFiguresAgain() {
        val server = StatsServer()
        val viewModel = statsViewModel(server)
        val args = ProfileTabArgs(ProfileTabMember(1, "qa", owner = true, preview = false),
            ProfileTabNavigation({}, {}, {}), PaddingValues(), emptyFlow(), emptyFlow())
        var shown by mutableStateOf(true)

        screen.show { if (shown) ProfileStatsPanel(args, viewModel = viewModel) }

        assertEquals(0L, viewModel.uiState.value.stats?.chaptersRead)

        shown = false
        screen.compose.waitForIdle()
        server.chapters = 3
        shown = true
        screen.compose.waitForIdle()

        assertEquals(3L, viewModel.uiState.value.stats?.chaptersRead)
    }
}
