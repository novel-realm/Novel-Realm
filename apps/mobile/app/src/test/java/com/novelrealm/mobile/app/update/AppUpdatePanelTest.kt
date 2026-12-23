package com.novelrealm.mobile.app.update

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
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
class AppUpdatePanelTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val offer = UpdateOffer("1.2.0", "1.1.0", "https://example.org/update.apk", null, required = false)
    private val actions = mutableListOf<AppUpdateAction>()

    @Test
    fun aRequiredReleaseKeepsItsNotesAndNeverOffersToPutItOff() {
        val notes = "https://example.org/notes"
        val opened = mutableListOf<String>()
        val links = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }

        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides links) {
                NovelRealmTheme {
                    AppUpdateDialog(offer.copy(notesUrl = notes, required = true), UpdateDownload.Idle,
                        { actions += it })
                }
            }
        }

        compose.onNodeWithText(context.getString(R.string.app_update_later_label)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.app_update_whats_new_title)).performClick()
        compose.onNodeWithText(context.getString(R.string.app_update_install_label)).performClick()

        assertEquals(listOf(notes), opened)
        assertEquals(listOf(AppUpdateAction.Download), actions)
    }

    @Test
    fun aRunningDownloadCanBePutOffAndAFailedOneTriedAgain() {
        val stage = mutableStateOf<UpdateDownload>(UpdateDownload.Running(null))

        compose.setContent { NovelRealmTheme { AppUpdateDialog(offer, stage.value, { actions += it }) } }
        compose.onNodeWithText(context.getString(R.string.app_update_whats_new_title)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.app_update_downloading_state)).assertIsNotEnabled()
        compose.runOnIdle { stage.value = UpdateDownload.Running(0.5f) }
        compose.onNodeWithText(context.getString(R.string.app_update_later_label)).performClick()
        compose.runOnIdle { stage.value = UpdateDownload.Failed(UiText.Raw("Offline")) }
        compose.onNodeWithText("Offline").assertExists()
        compose.onNodeWithText(context.getString(R.string.common_retry)).performClick()
        compose.runOnIdle { stage.value = UpdateDownload.Ready("release.apk") }
        compose.onNodeWithText(context.getString(R.string.app_update_installing_label)).performClick()
        compose.onNodeWithText(context.getString(R.string.app_update_later_label)).performClick()

        assertEquals(listOf(AppUpdateAction.Dismiss, AppUpdateAction.Download, AppUpdateAction.Install,
            AppUpdateAction.Dismiss), actions)
    }
}
