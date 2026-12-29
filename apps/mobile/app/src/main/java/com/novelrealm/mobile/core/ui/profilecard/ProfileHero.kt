package com.novelrealm.mobile.core.ui.profilecard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceTint
import com.novelrealm.mobile.core.designsystem.surface.overlapping
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.AccentPalette
import com.novelrealm.mobile.core.network.resolveImageUrl

private const val UNKNOWN_INITIAL = "?"
private const val FADE_MIDDLE = 0.55f
private const val FADE_MIDDLE_ALPHA = 0.35f
private const val SCRIM_ALPHA = 0.4f
private const val PARALLAX = 0.5f
private const val AVATAR_MIN_SCALE = 0.6f

private val BANNER_HEIGHT = NrSocialGeometry.bannerHeight
private val AVATAR_SIZE = NrSocialGeometry.profileAvatar
private val AVATAR_BORDER = NrSpace.xs
private val SCRIM_HEIGHT = NrSocialGeometry.scrimHeight

/** The pictures of a profile, as the server stores them: relative paths, or null when the user has none. */
@Immutable
data class ProfileHeader(
    val pseudo: String,
    val bannerUrl: String?,
    val avatarUrl: String?,
)

/**
 * [accent] is the profile colour's name, for the banner without a picture. [topInset] grows the banner under the
 * status bar. [scrolled] gives how far the header has scrolled away, in pixels, for the parallax. [onAvatar] opens
 * the picture. [bannerBadge] and [avatarBadge] lay a control over the banner's top end and the avatar's bottom end.
 * [actions] fill the band beside the avatar, aligned to the end, as X lays its message and follow buttons.
 */
data class ProfileHeroStyle(
    val accent: String? = null,
    val topInset: Dp = NrSpace.none,
    val scrolled: () -> Float = { 0f },
    val onAvatar: (() -> Unit)? = null,
    val bannerBadge: (@Composable BoxScope.() -> Unit)? = null,
    val avatarBadge: (@Composable BoxScope.() -> Unit)? = null,
    val actions: (@Composable RowScope.() -> Unit)? = null,
)

/** The banner, then the avatar on its bottom start edge with [ProfileHeroStyle.actions] beside it, then [content]. */
@Composable
fun ProfileHero(header: ProfileHeader, style: ProfileHeroStyle, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) {
    val moving = platformMotion() == NrMotion.Full
    val bannerHeight = BANNER_HEIGHT + style.topInset

    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(bannerHeight)) {
            Box(Modifier.matchParentSize().graphicsLayer {
                if (moving) translationY = style.scrolled() * PARALLAX
            }) {
                BannerPicture(header.bannerUrl, style.accent, Modifier.fillMaxSize())
                BannerFade()
            }

            if (style.topInset > NrSpace.none) TopScrim(style.topInset)
            style.bannerBadge?.let { Box(Modifier.align(Alignment.TopEnd).padding(NrSpace.sm)) { it() } }
        }

        HeroBand(header, style, bannerHeight)
        Column(Modifier.fillMaxWidth().padding(top = NrSpace.sm), content = content)
    }
}

@Composable
private fun HeroBand(header: ProfileHeader, style: ProfileHeroStyle, bannerHeight: Dp) {
    val moving = platformMotion() == NrMotion.Full

    Row(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg), verticalAlignment = Alignment.Top) {
        Box(Modifier.overlapping(AVATAR_SIZE / 2).graphicsLayer {
            if (!moving) return@graphicsLayer

            val progress = (style.scrolled() / (bannerHeight - AVATAR_SIZE / 2).toPx()).coerceIn(0f, 1f)
            val scale = 1f - (1f - AVATAR_MIN_SCALE) * progress
            scaleX = scale
            scaleY = scale
            alpha = 1f - progress
        }) {
            AvatarFrame(style.onAvatar.takeIf { header.avatarUrl != null }) {
                AvatarPicture(header.avatarUrl, header.pseudo)
            }

            style.avatarBadge?.let { Box(Modifier.align(Alignment.BottomEnd)) { it() } }
        }

        Row(Modifier.weight(1f).padding(start = NrSpace.md, top = NrSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically) {
            style.actions?.invoke(this)
        }
    }
}

private val LOCAL_SCHEMES = listOf("android.resource://", "content://", "file://")

/** A picture of the device, such as one just picked and not saved yet, loads as it is; the server's from its base. */
internal fun pictureUrl(path: String?): String? =
    if (path != null && LOCAL_SCHEMES.any(path::startsWith)) path else resolveImageUrl(path)

/** The banner's height once the header sits under a status bar of [topInset]. */
fun profileBannerHeight(topInset: Dp): Dp = BANNER_HEIGHT + topInset

@Composable
internal fun BannerPicture(bannerUrl: String?, accent: String?, modifier: Modifier = Modifier) {
    val url = pictureUrl(bannerUrl)

    if (url != null) {
        AsyncImage(url, null, modifier, contentScale = ContentScale.Crop)
    } else {
        val scheme = MaterialTheme.colorScheme
        val palette = AccentPalette.find(accent)
        val colors = if (palette != null) listOf(palette.base, palette.light)
            else listOf(scheme.primary, scheme.tertiary)
        Box(modifier.background(Brush.linearGradient(colors)))
    }
}

@Composable
private fun AvatarFrame(onOpen: (() -> Unit)?, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val open = onOpen?.let { Modifier.clickable(role = Role.Image,
        onClickLabel = stringResource(R.string.ui_profile_expand_photo_description), onClick = it) }
    val tint = NrSurfaceTint(scheme.primaryContainer, scheme.onPrimaryContainer)
    val frame = Modifier.size(AVATAR_SIZE).border(AVATAR_BORDER, scheme.background, NrShape.circle)
        .clip(NrShape.circle).then(open ?: Modifier)

    NrSurface(NrSurfaceSpec(shape = NrShape.circle, tint = tint), frame, content = content)
}

@Composable
private fun AvatarPicture(avatarUrl: String?, pseudo: String) {
    val url = pictureUrl(avatarUrl)

    if (url != null) {
        AsyncImage(url, stringResource(R.string.ui_profile_photo_description, pseudo), Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            NrText(NrTextRole.Display, pseudo.take(1).uppercase().ifBlank { UNKNOWN_INITIAL },
                options = NrTextOptions(fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer))
        }
    }
}

@Composable
fun ProfileChip(text: String, modifier: Modifier = Modifier) {
    NrSurface(NrSurfaceSpec(NrSurfaceRole.Subtle, NrShape.pill), modifier) {
        NrText(NrTextRole.Caption, text,
            Modifier.padding(horizontal = NrSpace.md, vertical = NrSpace.xs + NrSpace.hair),
            NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
    }
}

@Composable
private fun BoxScope.BannerFade() {
    val background = MaterialTheme.colorScheme.background
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to NrPigment.transparent,
        FADE_MIDDLE to background.copy(alpha = FADE_MIDDLE_ALPHA), 1f to background)))
}

@Composable
private fun BoxScope.TopScrim(topInset: Dp) {
    Box(Modifier.fillMaxWidth().height(SCRIM_HEIGHT + topInset).align(Alignment.TopCenter).background(
        Brush.verticalGradient(listOf(NrPigment.black.copy(alpha = SCRIM_ALPHA), NrPigment.transparent))))
}
