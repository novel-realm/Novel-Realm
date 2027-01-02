package com.novelrealm.mobile.core.designsystem.preferencedialog

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preference.ListPreference
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PreferenceDialogGateTest {
    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun cancellingAnEditDiscardsItsDraft() {
        var applied = "À suivre"
        compose.setContent {
            NovelRealmTheme { EditTextPreferenceWidget(TextPreference("Étagère", applied), { applied = it }) }
        }

        compose.onNodeWithText("Étagère").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Romans")
        compose.onNodeWithText(resources.getString(R.string.common_cancel)).performClick()

        compose.runOnIdle { assertEquals("À suivre", applied) }
    }

    @Test
    fun checkedEntriesAreAppliedTogetherOnConfirmation() {
        var applied = emptySet<String>()
        compose.setContent {
            NovelRealmTheme {
                val entries = mapOf("reviews" to resources.getString(R.string.common_reviews_title),
                    "chapters" to "Chapitres")
                MultiSelectListPreferenceWidget(ListPreference("Alertes", entries), applied, { applied = it })
            }
        }

        compose.onNodeWithText("Alertes").performClick()
        compose.onNodeWithText(resources.getString(R.string.common_reviews_title)).performClick()
        compose.onNodeWithText("Chapitres").performClick()
        compose.runOnIdle { assertEquals(emptySet<String>(), applied) }
        compose.onNodeWithText(resources.getString(R.string.common_apply)).performClick()
        compose.runOnIdle { assertEquals(setOf("reviews", "chapters"), applied) }
    }
}
