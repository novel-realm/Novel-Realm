package com.novelrealm.mobile.feature.reader.style

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPaper
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.preference.reader.ReaderFont
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.ui.readertext.readerTextStyle

private val PreviewShape = NrShape.large
private const val PREVIEW_CHAPTER_NUMBER = 12


/**
 * The reading preferences turned into display values: colours, typography and spacing. Shared by the reader and its
 * settings, so that the preview shows exactly what reading will look like.
 */
data class ReaderStyle(
    val background: Color,
    val foreground: Color,
    val textStyle: TextStyle,
    val paragraphSpacing: Dp,
    val horizontalPadding: Dp,
    val appearance: NrAppearance = NrAppearance(false, NrMotion.Full),
) {
    val selection = appearance.colors.selectionOn(background, foreground)
}

/** The page and text colours of a reading theme, whatever the theme of the app. */
fun readerColors(theme: ReaderTheme): Pair<Color, Color> = when (theme) {
    ReaderTheme.LIGHT -> NrPaper.Light.background to NrPaper.Light.ink
    ReaderTheme.SEPIA -> NrPaper.Sepia.background to NrPaper.Sepia.ink
    ReaderTheme.DARK -> NrPaper.Dark.background to NrPaper.Dark.ink
    ReaderTheme.OLED -> NrPaper.Oled.background to NrPaper.Oled.ink
}

@StringRes
internal fun ReaderTheme.labelResource(): Int = when (this) {
    ReaderTheme.LIGHT -> R.string.reader_theme_light_label
    ReaderTheme.SEPIA -> R.string.reader_theme_sepia_label
    ReaderTheme.DARK -> R.string.reader_theme_dark_label
    ReaderTheme.OLED -> R.string.reader_theme_oled_label
}

@StringRes
internal fun ReaderFont.labelResource(): Int = when (this) {
    ReaderFont.SANS -> R.string.reader_font_sans_label
    ReaderFont.SERIF -> R.string.reader_font_serif_label
    ReaderFont.MONO -> R.string.reader_font_mono_label
}

/**
 * The gap between paragraphs is a multiple of the text size, so it is computed from sp rather than dp: it then
 * follows the font scale set in Android, where dp would drift apart from the text for readers who enlarge it.
 */
@Composable
fun rememberReaderStyle(prefs: ReaderSettings, appearance: NrAppearance = materialAppearance()): ReaderStyle {
    val (background, foreground) = readerColors(prefs.theme)
    val paragraphSpacing = with(LocalDensity.current) {
        (prefs.fontSize * prefs.paragraphGap).sp.toDp()
    }

    val base = MaterialTheme.typography.bodyLarge

    return remember(prefs, appearance, base, paragraphSpacing) {
        ReaderStyle(
            appearance = appearance,
            background = background,
            foreground = foreground,
            textStyle = readerTextStyle(base, prefs.type),
            paragraphSpacing = paragraphSpacing,
            horizontalPadding = NrReadingGeometry.pageMargin(prefs.margin),
        )
    }
}

/** The text as the reader will render it, margin included, the one setting that cannot be judged unseen. */
@Composable
fun ReaderPreview(prefs: ReaderSettings, modifier: Modifier = Modifier) {
    val style = rememberReaderStyle(prefs)

    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = NrSpace.lg).clip(PreviewShape)
        .background(style.background).border(NrLayout.hairline, colors.outlineVariant, PreviewShape)
        .padding(horizontal = style.horizontalPadding, vertical = NrSpace.xl)) {
        CompositionLocalProvider(LocalContentColor provides style.foreground.copy(alpha = 0.55f)) {
            NrText(NrTextRole.Meta, stringResource(R.string.reader_chapter_end_heading, PREVIEW_CHAPTER_NUMBER))
        }

        Spacer(Modifier.height(NrSpace.sm))

        val type = style.textStyle.copy(color = style.foreground)
        BasicText(stringResource(R.string.reader_style_preview_text), style = type)
        Spacer(Modifier.height(style.paragraphSpacing))
        BasicText(stringResource(R.string.reader_style_preview_closing_text), style = type)
    }
}
