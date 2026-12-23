package com.novelrealm.mobile.feature.novel.bars

import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val NOVEL_ID = 7L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ResumeBarTest {
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theBarNamesTheVeryChapterItOpensAndNoNumberWhenTheSiteGivesNone() {
        val number = mutableDoubleStateOf(12.5)

        compose.setContent {
            NovelRealmTheme {
                val chapter = networkChapter(NOVEL_ID, 1).copy(chapterNumber = number.doubleValue)

                ResumeBar(ResumeTarget(chapter, started = true), ResumeActions(onResume = {}, onLocate = {}))
            }
        }

        compose.onNodeWithText(context.getString(R.string.novel_resume_chapter_label, "12.5")).assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.novel_locate_chapter_description, "12.5"))
            .assertExists()

        compose.runOnIdle { number.doubleValue = -1.0 }

        compose.onNodeWithText(context.getString(R.string.novel_resume_label)).assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.novel_locate_description)).assertExists()
    }
}
