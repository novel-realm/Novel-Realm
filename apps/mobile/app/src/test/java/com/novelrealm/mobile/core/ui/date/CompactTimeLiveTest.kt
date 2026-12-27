package com.novelrealm.mobile.core.ui.date

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MINUTE_MS = 60_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = "fr", application = ScreenshotApplication::class)
class CompactTimeLiveTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theAgeMovesWithTheMinutesWhileTheScreenStaysOpen() {
        var now = Instant.parse("2026-12-05T14:32:00Z")
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: ZoneId?) = this

            override fun instant() = now
        }

        compose.setContent {
            NrText(NrTextRole.Meta, rememberCompactTimeLabel("2026-12-05T14:32:00Z", frenchPatterns, clock).resolve())
        }

        compose.onNodeWithText("à l’instant").assertIsDisplayed()

        now += Duration.ofMinutes(3)
        compose.mainClock.advanceTimeBy(MINUTE_MS)
        compose.onNodeWithText("3 min").assertIsDisplayed()
    }
}
