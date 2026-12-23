package com.novelrealm.mobile.feature.profile.customize

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FormatColorReset
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.editor.NrSwatch
import com.novelrealm.mobile.core.designsystem.editor.NrSwatchSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.AccentPalette
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.ui.profilecard.PROFILE_COLOURS_NONE
import com.novelrealm.mobile.core.ui.profilecard.pictureUrl

private val accentNames = mapOf("crimson" to R.string.profile_accent_crimson_label,
    "ember" to R.string.profile_accent_ember_label, "amber" to R.string.profile_accent_amber_label,
    "emerald" to R.string.profile_accent_emerald_label, "azure" to R.string.profile_accent_azure_label,
    "violet" to R.string.profile_accent_violet_label)

/**
 * The colours of the profile, which every visitor sees: the banner's (a null choice, the default), none (the app's
 * own), or one of the six. The banner's shows the banner itself, [bannerUrl].
 */
@Composable
internal fun AccentSwatches(selected: String?, bannerUrl: String?, enabled: Boolean, onSelect: (String?) -> Unit) {
    val muted = SolidColor(MaterialTheme.colorScheme.surfaceVariant)

    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = NrSpace.lg, vertical = NrSpace.sm)
        .selectableGroup(), horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        Swatch(SwatchChoice(stringResource(R.string.profile_accent_banner_label), muted,
            Icons.Outlined.Wallpaper, bannerUrl), selected == null,
            enabled) { onSelect(null) }
        Swatch(SwatchChoice(stringResource(R.string.profile_accent_none_label), muted,
            Icons.Outlined.FormatColorReset), selected == PROFILE_COLOURS_NONE,
            enabled) { onSelect(PROFILE_COLOURS_NONE) }
        AccentPalette.named.forEach { (name, palette) ->
            val fill = Brush.linearGradient(listOf(palette.base, palette.light))
            val label = accentNames[name]?.let { stringResource(it) } ?: name
            Swatch(SwatchChoice(label, fill), selected == name, enabled) { onSelect(name) }
        }
    }
}

/** A swatch: its [fill], or the [picture] over it; [icon] marks a choice that is not a colour. */
private data class SwatchChoice(val label: String, val fill: Brush, val icon: ImageVector? = null,
    val picture: String? = null)

@Composable
private fun Swatch(swatch: SwatchChoice, chosen: Boolean, enabled: Boolean, select: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val url = pictureUrl(swatch.picture)
    val ink = when {
        url != null -> NrSharedTokens.Dark.onMedia
        swatch.icon != null -> scheme.onSurfaceVariant
        else -> scheme.onPrimary
    }

    NrSwatch(NrSwatchSpec(swatch.label, chosen, enabled = enabled, palette = swatch.fill), select) {
        url?.let { AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }

        if (url != null && chosen) {
            Box(Modifier.matchParentSize().background(NrPigment.black.copy(alpha = NrSharedTokens.Opacity.scrim)))
        }

        CompositionLocalProvider(LocalContentColor provides ink) {
            when {
                chosen -> NrIcon(NrIconSpec(Icons.Outlined.Check, null, NrSize.iconInline))
                url == null && swatch.icon != null -> NrIcon(NrIconSpec(swatch.icon, null, NrSize.iconInline))
            }
        }
    }
}
