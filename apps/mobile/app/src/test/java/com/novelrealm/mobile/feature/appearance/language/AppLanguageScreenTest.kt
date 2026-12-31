package com.novelrealm.mobile.feature.appearance.language

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.core.data.language.AppLanguageStore
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.backstack.rememberRouteStack
import com.novelrealm.mobile.feature.appearance.theme.AppearanceRoute
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32, SCREENSHOT_SDK], application = ScreenshotApplication::class, qualifiers = "en")
class AppLanguageScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onlyTheArrowLeavesTheLanguagePageAfterRestoringTheChoice() {
        val store = AppLanguageStore(ApplicationProvider.getApplicationContext())
        val restoration = StateRestorationTester(compose)
        lateinit var stack: RouteStack

        restoration.setContent {
            stack = rememberRouteStack(AppearanceRoute)

            NovelRealmTheme {
                if (stack.top == AppLanguageRoute) {
                    AppLanguageContent(AppLanguageUiState(store.supported, store.chosen()), { action ->
                        when (action) {
                            AppLanguageAction.Back -> stack.pop()
                            is AppLanguageAction.Choose -> store.choose(action.tag)
                        }
                    })
                }
            }
        }

        compose.runOnIdle { stack.push(AppLanguageRoute) }
        compose.onNodeWithText("System language").assertIsDisplayed()
        compose.onNodeWithText("Français").performClick()
        restoration.emulateSavedInstanceStateRestore()

        assertEquals("fr", store.chosen())
        compose.onNodeWithText("Français").assertIsSelected()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle { assertEquals(AppearanceRoute, stack.top) }
    }
}
