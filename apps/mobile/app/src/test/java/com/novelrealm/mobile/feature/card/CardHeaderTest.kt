package com.novelrealm.mobile.feature.card

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.core.data.card.shown.CardAuthor
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class CardHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aMemberStandsAfterTheirFaceAsOnTheBoard() {
        show(CardAuthor(5, "Timeloop", null, false))

        assertEquals(104f, left("Timeloop"), 1f)
    }

    @Test
    fun theirOwnCardLinesUpAfterTheArrowBack() {
        show(author = null)

        assertEquals(64f, left("Votre carte"), 1f)
    }

    private fun left(name: String) =
        compose.onNodeWithText(name, useUnmergedTree = true).getUnclippedBoundsInRoot().left.value

    private fun show(author: CardAuthor?) {
        val passage = CardPassage("The sea withdrew.", 3, "Tides", null, 9, "The quay")
        val card = ShownCard(CardSource(passage, 1), CardOrigin.Quote(1), author)

        val events = CardEvents(CardNavigation({}, {}, {}, {}, {})) {}

        compose.setContent { NovelRealmTheme { CardHeader(card, opening = false, events) } }
    }
}
