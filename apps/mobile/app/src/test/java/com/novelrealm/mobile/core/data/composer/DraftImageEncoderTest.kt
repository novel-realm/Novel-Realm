package com.novelrealm.mobile.core.data.composer

import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class DraftImageEncoderTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun onlyThePicturesOfAnEarlierRunThatNoPostNamesAreSwept() = runTest {
        val images = folder.newFolder("composer", "images")
        val drafts = folder.newFolder("drafts")
        val pictures = listOf("draft", "queued", "stray", "fresh").associateWith { name ->
            File(images, "$name.jpg").apply {
                writeText(name)
                setLastModified(if (name == "fresh") STARTED_AT + 1 else STARTED_AT - 1)
            }
        }

        File(drafts, "post").writeText("""{"path":"${pictures["draft"]?.path}"}""")
        File(images.parentFile, "outbox.json").writeText("""[{"path":"${pictures["queued"]?.path}"}]""")

        val encoder = DraftImageEncoder(ApplicationProvider.getApplicationContext(), images,
            StandardTestDispatcher(testScheduler))
        encoder.sweep(STARTED_AT, listOfNotNull(images.parentFile, drafts))

        assertEquals(setOf("draft", "queued", "fresh"), pictures.filterValues { it.exists() }.keys)
    }

    private companion object {
        const val STARTED_AT = 1_700_000_000_000L
    }
}
