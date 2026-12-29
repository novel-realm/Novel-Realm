package com.novelrealm.mobile.feature.reader.quote.highlight

import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.rememberTextMeasurer
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.tonal.contrastOf
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.feature.reader.page.quoteSelection
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.ParagraphSelection
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.SelectableBlockText
import com.novelrealm.mobile.feature.reader.style.readerColors
import com.novelrealm.mobile.feature.reader.style.rememberReaderStyle
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParagraphHighlightTest {
    @get:Rule val compose = createComposeRule()

    private val text = "Before            after"
    private var page by mutableStateOf(ReaderTheme.OLED)
    private var theme by mutableStateOf(NrAppearance(false, NrMotion.Instant, PaletteOptions(ThemePalette.MONOCHROME)))

    @Test
    fun bothTheHighlightAndItsWordsStayVisibleWhenBlackAndWhiteChangePlaces() {
        val quote = quoteSelection(listOf(text))
        quote.openCard(KeptQuote(1, text, QuoteRange.inBlock(0, 0, text.length)))

        compose.setContent {
            NovelRealmTheme(theme) {
                val style = rememberReaderStyle(ReaderSettings(theme = page))
                val layout = rememberTextMeasurer().measure(text, style.textStyle)
                val highlight = ParagraphHighlight(quote, { layout }, { text.indices }, { null })
                val selection = ParagraphSelection(highlight, { emptyList() }, {}, { emptyList() })

                SelectableBlockText(text, selection, style, Modifier.background(style.background))
            }
        }

        for (palette in listOf(ThemePalette.MONOCHROME, ThemePalette.YINYANG)) {
            for (dark in listOf(false, true)) {
                theme = NrAppearance(dark, NrMotion.Instant, PaletteOptions(palette))
                ReaderTheme.entries.forEach { assertHighlight(it) }
            }
        }
    }

    private fun assertHighlight(paper: ReaderTheme) {
        page = paper

        val pixels = compose.onNodeWithText(text).captureToImage().toPixelMap()
        val fill = pixels[pixels.width / 2, pixels.height / 2].toArgb()
        val (background, ink) = readerColors(paper)

        assertTrue("Invisible highlight on $paper", contrastOf(fill, background.toArgb()) > 1.1)
        assertTrue("Illegible quote on $paper", contrastOf(fill, ink.toArgb()) >= 4.5)
    }
}
