package com.novelrealm.mobile.feature.messages.info

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ConversationSheetsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun copyingAMessageWritesTheOriginalTextToTheSystemClipboard() {
        lateinit var copy: (String) -> Unit
        lateinit var clipboard: ClipboardManager

        compose.setContent {
            NovelRealmTheme {
                clipboard = LocalContext.current.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                copy = rememberCopy()
            }
        }

        compose.runOnIdle { copy("A message") }
        compose.runOnIdle { assertEquals("A message", clipboard.primaryClip?.getItemAt(0)?.text?.toString()) }
    }

    @Test
    fun eachRefusedBlockClosesItsSheetForTheNoticeToShow() {
        var refusals by mutableIntStateOf(1)
        var closed = 0

        compose.setContent { CloseOnRefusedBlock(refusals) { closed++ } }
        compose.runOnIdle { assertEquals(0, closed) }

        refusals = 2
        compose.runOnIdle { assertEquals(1, closed) }

        refusals = 3
        compose.runOnIdle { assertEquals(2, closed) }
    }
}
