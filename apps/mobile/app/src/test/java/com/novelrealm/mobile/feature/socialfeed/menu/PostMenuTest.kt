package com.novelrealm.mobile.feature.socialfeed.menu

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class PostMenuTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun aVeiledPostWithAPictureIsNeitherCopiedNorDownloadedUntilItIsRevealed() {
        val compose = screen.compose
        val picture = PostMediaResponse(alt = null, colour = 0, height = 300, width = 400, url = "/photos/1")
        val post = socialPost(7, text = "The ending").let {
            it.copy(spoiler = true, content = it.content?.copy(media = listOf(picture)))
        }

        val veil = mutableStateOf<NrVeilReason?>(NrVeilReason.Marked)
        val events = PostMenuEvents({}, {}, {}, {}, {}, download = {})
        val leaving = listOf(R.string.feed_copy_text_label, R.string.common_download).map(compose.activity::getString)

        screen.show { PostMenuSheet(post, veil.value, events) {} }

        compose.onNodeWithText(compose.activity.getString(R.string.common_report)).assertIsDisplayed()
        leaving.forEach { compose.onNodeWithText(it).assertDoesNotExist() }

        compose.runOnIdle { veil.value = null }

        leaving.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }
}
