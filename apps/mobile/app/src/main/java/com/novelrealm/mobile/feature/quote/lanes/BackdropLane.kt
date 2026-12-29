package com.novelrealm.mobile.feature.quote.lanes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.toColorInt
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.cardprint.drafting.CardEdit
import com.novelrealm.mobile.core.data.quotecard.CardTint
import com.novelrealm.mobile.core.data.quotecard.PictureSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.editor.NrSwatch
import com.novelrealm.mobile.core.designsystem.editor.NrSwatchSpec
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.quote.forge.CoverStatus
import com.novelrealm.mobile.feature.quote.forge.ForgeAction
import com.novelrealm.mobile.feature.quote.stage.StageContext

/** A swatch of the background tool: its spec, what it draws and what its tap does. */
private data class BackdropChoice(val key: String, val spec: NrSwatchSpec, val draw: @Composable () -> Unit,
    val onClick: () -> Unit)

/**
 * The background tool: the cover and a photo of the reader's for the templates with a picture, then the tints, the
 * automatic one first. The pictures stay in the row, faint, on the templates without one, and the cover stays faint
 * for a novel without one. The swatches touch, their circles keeping their own margin, so that the row fits a phone.
 */
@Composable
internal fun BackdropLane(context: StageContext, onPickPhoto: () -> Unit, modifier: Modifier = Modifier) {
    val choices = pictureChoices(context, onPickPhoto) + tintChoices(context)

    LazyRow(modifier, contentPadding = PaddingValues(horizontal = NrSpace.sm), horizontalArrangement =
        Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        items(choices, key = { it.key }) { choice ->
            val gap = if (choice.key == CardTint.AUTO.name) Modifier.padding(start = NrSpace.sm) else Modifier

            NrSwatch(choice.spec, choice.onClick, gap) { choice.draw() }
        }
    }
}

/** What the two picture swatches share: the forge, its card, and whether the card's template takes a picture. */
private class PictureSwatches(val context: StageContext, val card: QuoteCard, val enabled: Boolean,
    val reject: () -> Unit) {
    /** A tap on a template without a picture only refuses. */
    fun guard(action: () -> Unit) = if (enabled) action() else reject()
}

@Composable
private fun pictureChoices(context: StageContext, onPickPhoto: () -> Unit): List<BackdropChoice> {
    val state = context.state
    val card = state.card ?: return emptyList()
    val haptics = rememberNrHaptics()
    val enabled = state.scenes.current?.scene?.frame?.template?.hasPicture == true
    val cover = remember(state.swatches.cover) { state.swatches.cover?.asImageBitmap() }
    val photo = remember(state.swatches.photo) { state.swatches.photo?.asImageBitmap() }
    val swatches = PictureSwatches(context, card, enabled) { haptics.reject() }

    return listOf(coverChoice(swatches, cover), photoChoice(swatches, photo, onPickPhoto))
}

/** The cover of the novel, its retry once it failed to load, or a faint swatch for a novel without one. */
@Composable
private fun coverChoice(swatches: PictureSwatches, cover: ImageBitmap?): BackdropChoice {
    val context = swatches.context
    val state = context.state
    val coverless = state.cover == CoverStatus.None
    val failed = state.cover == CoverStatus.Failed
    val usable = swatches.enabled && !coverless
    val chosen = swatches.card.picture.source == PictureSource.COVER && usable
    val retry = stringResource(R.string.quote_backdrop_retry_cover_label)
    val coverLabel = stringResource(R.string.quote_backdrop_cover_label)
    val spec = NrSwatchSpec(if (failed) retry else coverLabel, chosen, dimmed = !usable, picture = true)
    val tap = {
        swatches.guard {
            when {
                coverless -> swatches.reject()
                failed -> context.onAction(ForgeAction.RetryCover)
                else -> context.onAction(ForgeAction.Edit(CardEdit.Picture(PictureSource.COVER, null)))
            }
        }
    }

    return BackdropChoice("cover", spec, {
        when {
            cover != null -> Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            failed -> NrIcon(NrIconSpec(Icons.Outlined.Refresh, null))
            coverless -> NrIcon(NrIconSpec(Icons.Outlined.HideImage, null))
            else -> Box(Modifier.fillMaxSize().background(state.swatches.palette.firstOrNull()?.let(NrPigment::argb)
                ?: NrPigment.transparent))
        }
    }, tap)
}

/** The reader's photo, chosen again from the swatch once picked, or the picker before. */
@Composable
private fun photoChoice(swatches: PictureSwatches, photo: ImageBitmap?, onPickPhoto: () -> Unit): BackdropChoice {
    val picture = swatches.card.picture
    val chosen = picture.source == PictureSource.PHOTO
    val choosePhoto = stringResource(R.string.quote_backdrop_choose_photo_label)
    val photoLabel = stringResource(R.string.quote_backdrop_photo_label)
    val spec = NrSwatchSpec(if (photo == null) choosePhoto else photoLabel, chosen && swatches.enabled,
        dimmed = !swatches.enabled, picture = true)
    val tap = {
        swatches.guard {
            if (photo != null && !chosen) {
                swatches.context.onAction(ForgeAction.Edit(CardEdit.Picture(PictureSource.PHOTO, picture.photo)))
            } else {
                onPickPhoto()
            }
        }
    }

    return BackdropChoice("photo", spec, {
        if (photo == null) NrIcon(NrIconSpec(Icons.Outlined.AddPhotoAlternate, null))
        else Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }, tap)
}

@Composable
private fun tintChoices(context: StageContext): List<BackdropChoice> {
    val state = context.state
    val card = state.card ?: return emptyList()
    val colors = state.scenes.current?.scene?.frame?.catalogue?.colors
    val palette = state.swatches.palette.map(NrPigment::argb)
    val fallback = materialAppearance().colors
    val fixed = listOf(
        Triple(CardTint.PAPER, stringResource(R.string.quote_backdrop_paper_label), colors?.paper?.let(::parsed)),
        Triple(CardTint.NIGHT, stringResource(R.string.quote_backdrop_night_label), colors?.night?.let(::parsed)),
        Triple(CardTint.PALETTE_1, stringResource(R.string.quote_backdrop_cover_color_one_label), palette.getOrNull(0)),
        Triple(CardTint.PALETTE_2, stringResource(R.string.quote_backdrop_cover_color_two_label), palette.getOrNull(1)),
        Triple(CardTint.PALETTE_3, stringResource(R.string.quote_backdrop_cover_color_three_label),
            palette.getOrNull(2)),
    )

    val auto = BackdropChoice(CardTint.AUTO.name, NrSwatchSpec(
        stringResource(R.string.quote_backdrop_auto_label), card.look.tint == CardTint.AUTO), {
        SplitCircle(palette.getOrElse(0) { fallback.outlineStrong }, palette.getOrElse(1) { fallback.outline })
    }) { context.onAction(ForgeAction.Edit(CardEdit.Tint(CardTint.AUTO))) }

    return listOf(auto) + fixed.map { (tint, label, color) ->
        BackdropChoice(tint.name, NrSwatchSpec(label, card.look.tint == tint, dimmed = color == null), {
            Box(Modifier.fillMaxSize().background(color ?: fallback.outline))
        }) { if (color != null) context.onAction(ForgeAction.Edit(CardEdit.Tint(tint))) }
    }
}

@Composable
private fun SplitCircle(first: Color, second: Color) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(first, size = size.copy(width = size.width / 2))
        drawRect(second, topLeft = Offset(size.width / 2, 0f),
            size = size.copy(width = size.width / 2))
    }
}

private fun parsed(hex: String) = NrPigment.argb(hex.toColorInt())
