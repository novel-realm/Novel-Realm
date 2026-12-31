package com.novelrealm.mobile.feature.settings.hub

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.backstack.rememberRouteEntries
import com.novelrealm.mobile.core.ui.backstack.rememberRouteStack
import com.novelrealm.mobile.core.ui.settings.PREFERENCE_TARGET
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsNavigation
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsScreen
import com.novelrealm.mobile.feature.reader.settings.readerSearchScreen
import com.novelrealm.mobile.feature.settings.hub.SettingsNavigation.Page
import com.novelrealm.mobile.feature.settings.search.SettingsSearchNavigation
import com.novelrealm.mobile.feature.settings.search.SettingsSearchScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import kotlinx.serialization.Serializable
import org.junit.Test

@Serializable
private data object SearchKey : NavKey

@Serializable
private data object ReaderKey : NavKey

class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theSearchButtonOfTheBarOpensTheSearchAndARowItsCategory() {
        val opened = mutableListOf<Any>()
        compose.setContent {
            NovelRealmTheme {
                SettingsScreen(SettingsNavigation({}, { opened += it }, { opened += "search" })) {}
            }
        }

        compose.onNodeWithText(text(R.string.settings_appearance_summary)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_sync_title)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.common_search)).performClick()
        compose.onNodeWithText(text(R.string.settings_privacy_title)).assertIsDisplayed().performClick()
        assertEquals(listOf("search", Page.Privacy), opened)
    }

    @Test
    fun aSettingFoundUnderItsBreadcrumbsOpensItsScreenOnIt() {
        compose.setContent {
            NovelRealmTheme {
                val nav = rememberRouteStack(SearchKey)
                val provider = remember(nav) {
                    entryProvider<NavKey> {
                        entry<SearchKey> {
                            SettingsSearchScreen(SettingsSearchNavigation({}) { _, key ->
                                nav.push(ReaderKey)
                                nav.handleOf(nav.routes.lastIndex)[PREFERENCE_TARGET] = key
                            }) { page -> if (page == Page.Reader) readerSearchScreen() else emptyList() }
                        }

                        entry<ReaderKey> { ReaderSettingsScreen(ReaderSettingsNavigation { nav.pop() }) }
                    }
                }

                NavDisplay(rememberRouteEntries(nav.places, nav.entries, provider), onBack = { nav.pop() })
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("  MARGES laterales  ")
        compose.onNodeWithText("Lecteur > Affichage").assertIsDisplayed()
        compose.onNodeWithText("Marges latérales").performClick()
        compose.onNodeWithText("Marges latérales").assertIsDisplayed()
        compose.onNodeWithContentDescription("Retour").assertIsDisplayed()
    }
}

private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
