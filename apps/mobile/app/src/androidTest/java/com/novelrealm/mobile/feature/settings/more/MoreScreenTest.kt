package com.novelrealm.mobile.feature.settings.more

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.settings.more.MoreNavigation.Page
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MoreScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun eachShortcutOpensItsOwnDestination() {
        val opened = mutableListOf<Page>()
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        compose.setContent {
            NovelRealmTheme {
                MoreScreen(MoreNavigation({}) { opened += it })
            }
        }

        listOf(R.string.settings_download_queue_title, R.string.settings_shelves_title,
            R.string.settings_storage_title, R.string.settings_title, R.string.settings_about_title).forEach {
            val title = context.getString(it)

            compose.onNode(hasScrollAction()).performScrollToNode(hasText(title))
            compose.onNodeWithText(title).performClick()
        }

        assertEquals(Page.entries, opened)
    }
}
