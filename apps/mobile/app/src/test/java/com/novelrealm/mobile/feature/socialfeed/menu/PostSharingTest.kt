package com.novelrealm.mobile.feature.socialfeed.menu

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.O_MR1], application = ScreenshotApplication::class)
class PostSharingTest {
    @get:Rule val compose = createComposeRule()

    private val windows = DownloadWindows()
    private lateinit var sharing: PostSharing
    private val book = PostBookResponse(novelId = 1, title = "Dracula", coverImageUrl = null, chapterId = 2,
        chapterNumber = 3, chapterTitle = "The castle", author = "Bram Stoker", chapterRef = null, novelRef = null)
    private val post = socialPost(7, kind = SocialPostKind.QUOTE, text = "My pick").let {
        it.copy(book = book, content = it.content?.copy(quotedText = "An opening", quoteId = 4))
    }

    private val saved = mutableListOf<Pair<Long, Uri?>>()

    @Test
    fun aFeedDownloadWaitsForGalleryAccessOnAndroidEight() {
        open()
        compose.runOnIdle { sharing.save(post) }

        assertEquals(Manifest.permission.WRITE_EXTERNAL_STORAGE, windows.request)
        assertTrue(saved.isEmpty())

        reply(true)

        assertEquals(listOf(post.id to null), saved)
    }

    @Test
    fun theChosenFileGoesToTheSameCardAfterRecreation() {
        val restoration = open()
        val file = Uri.parse("content://files/card.png")

        compose.runOnIdle { sharing.save(post) }
        reply(false)
        assertTrue(windows.request.toString().startsWith("novel-realm-ch3-"))

        restoration.emulateSavedInstanceStateRestore()
        reply(file)

        assertEquals(listOf(post.id to file), saved)
    }

    @Test
    fun cancellingTheFilePickerDoesNotWriteToTheGallery() {
        open()
        compose.runOnIdle { sharing.save(post) }
        reply(false)
        reply(null)

        assertTrue(saved.isEmpty())
    }

    @Test
    fun oneDocumentCannotHoldAnAlbumWhenGalleryAccessIsRefused() {
        val photos = List(2) { PostMediaResponse(null, 0, 300, "/photos/$it", 400) }
        val album = socialPost(8, text = "Night").let { it.copy(content = it.content?.copy(media = photos)) }

        open()
        compose.runOnIdle { sharing.save(album) }
        reply(false)

        assertEquals(Manifest.permission.WRITE_EXTERNAL_STORAGE, windows.request)
        assertTrue(saved.isEmpty())
    }

    private fun open(): StateRestorationTester {
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> },
            save = { item, file ->
                saved += item.id to file
                null
            })
        val restoration = StateRestorationTester(compose)

        restoration.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides windows) {
                val actions = rememberPostSharing(navigation) {}

                SideEffect { sharing = actions }
            }
        }

        return restoration
    }

    private fun reply(value: Any?) {
        compose.runOnIdle { windows.dispatchResult(windows.code, value) }
        compose.waitForIdle()
    }
}

private class DownloadWindows : ActivityResultRegistry(), ActivityResultRegistryOwner {
    override val activityResultRegistry get() = this
    var code = 0
    var request: Any? = null

    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I,
        options: ActivityOptionsCompat?) {
        code = requestCode
        request = input
    }
}
