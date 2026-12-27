package com.novelrealm.mobile.core.data.carddesign

import com.novelrealm.client.model.QuoteCardDesign
import com.novelrealm.mobile.core.data.quotecard.CardAlign
import com.novelrealm.mobile.core.data.quotecard.CardFamily
import com.novelrealm.mobile.core.data.quotecard.CardLayer
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardPicture
import com.novelrealm.mobile.core.data.quotecard.CardRange
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.core.data.quotecard.CardSignature
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.data.quotecard.CardTint
import com.novelrealm.mobile.core.data.quotecard.LayerPlacement
import com.novelrealm.mobile.core.data.quotecard.PictureSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.client.model.CardAlign as WireAlign
import com.novelrealm.client.model.CardFamily as WireFamily
import com.novelrealm.client.model.CardLayer as WireLayer
import com.novelrealm.client.model.CardLayerPlacement as WirePlacement
import com.novelrealm.client.model.CardLook as WireLook
import com.novelrealm.client.model.CardPicture as WirePicture
import com.novelrealm.client.model.CardPictureSource as WireSource
import com.novelrealm.client.model.CardRange as WireRange
import com.novelrealm.client.model.CardRatio as WireRatio
import com.novelrealm.client.model.CardSignature as WireSignature
import com.novelrealm.client.model.CardTemplate as WireTemplate
import com.novelrealm.client.model.CardTint as WireTint

private const val MAX_ZOOM = 1.8f
private const val MIN_SCALE = 0.5f
private const val MAX_SCALE = 2.5f
private const val SMALLEST_SHARE = 0.001f

/**
 * The card as the server keeps it. The id of its photo stays on this device: the photo travels as a file. Every value
 * is held within the server's limits, which a float rounded on the way could cross.
 */
fun QuoteCard.toDesign(): QuoteCardDesign = QuoteCardDesign(
    kept = kept?.let { WireRange(start = it.start, end = it.end) },
    layout = layout.map { (layer, place) -> place.toWire(layer) },
    look = WireLook(template = WireTemplate.valueOf(look.template.name), tint = WireTint.valueOf(look.tint.name),
        family = look.family?.let { WireFamily.valueOf(it.name) }, italic = look.italic,
        align = look.align?.let { WireAlign.valueOf(it.name) }),
    marks = marks.map { WireRange(start = it.start, end = it.end) },
    picture = WirePicture(source = WireSource.valueOf(picture.source.name), focusX = picture.focusX?.coerceIn(0f, 1f),
        focusY = picture.focusY?.coerceIn(0f, 1f), zoom = picture.zoom.coerceIn(1f, MAX_ZOOM)),
    ratio = ratio.toWire(),
    rewrite = rewrite,
    schema = schema,
    signature = WireSignature(chapterTitle = signature.chapterTitle, author = signature.author,
        reader = signature.reader),
)

internal fun CardRatio.toWire(): WireRatio = WireRatio.valueOf(name)

/** The card the server keeps, or null when a value is one this app does not know: the default card prints then. */
fun QuoteCardDesign.toCard(): QuoteCard? {
    val look = look.toLook()
    val ratio = ratio.mapped<CardRatio>()
    val picture = picture.toPicture()

    if (look == null || ratio == null || picture == null) return null

    return layout.orEmpty().toLayout()?.let { layout ->
        QuoteCard(
            look = look,
            ratio = ratio,
            picture = picture,
            signature = CardSignature(signature.chapterTitle, signature.author, signature.reader),
            kept = kept?.let { CardRange(it.start, it.end) },
            rewrite = rewrite,
            marks = marks.orEmpty().map { CardRange(it.start, it.end) },
            layout = layout,
            schema = schema,
        )
    }
}

private fun WirePicture.toPicture(): CardPicture? =
    source.mapped<PictureSource>()?.let { CardPicture(it, focusX = focusX, focusY = focusY, zoom = zoom) }

/** The places of the text blocks, or null when a block is one this app does not know. */
private fun List<WirePlacement>.toLayout(): Map<CardLayer, LayerPlacement>? {
    val layers = mapNotNull { placement -> placement.layer.mapped<CardLayer>() }

    if (layers.size != size) return null

    return layers.zip(this) { layer, place -> layer to LayerPlacement(place.x, place.y, place.scale, place.height) }
        .toMap()
}

private fun WireLook.toLook(): CardLook? {
    val knownFamily = family?.mapped<CardFamily>()
    val knownAlign = align?.mapped<CardAlign>()
    val knownTemplate = template.mapped<CardTemplateId>()
    val knownTint = tint.mapped<CardTint>()
    val unknown = (family != null && knownFamily == null) || (align != null && knownAlign == null)

    if (unknown || knownTemplate == null || knownTint == null) return null

    return CardLook(knownTemplate, knownTint, knownFamily, italic, knownAlign)
}

private fun LayerPlacement.toWire(layer: CardLayer) = WirePlacement(
    height = height?.coerceIn(SMALLEST_SHARE, 1f),
    layer = WireLayer.valueOf(layer.name),
    scale = scale.coerceIn(MIN_SCALE, MAX_SCALE),
    x = x.coerceIn(0f, 1f),
    y = y.coerceIn(0f, 1f),
)

/** The value of the same name, null for one this app does not have, such as `UNKNOWN_DEFAULT_OPEN_API`. */
private inline fun <reified T : Enum<T>> Enum<*>.mapped(): T? = enumValues<T>().firstOrNull { it.name == name }
