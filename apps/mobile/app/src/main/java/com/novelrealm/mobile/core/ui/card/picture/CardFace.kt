package com.novelrealm.mobile.core.ui.card.picture

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.novel.chapterNumberArgument

/** The picture of a card, which the image loader reads: the one this phone made, [local], else the server's, [url]. */
@Immutable
data class CardImage(val url: String?, val local: String?, val width: Int, val height: Int)

/**
 * What a screen shows of a quote: the [image] of its card, or a [PlainCard] drawn from the rest, its [words], the
 * [cover] of its novel and what signs them.
 */
@Immutable
data class CardFace(
    val words: String,
    val novel: String,
    /** The number of the chapter at its source, null when it has none. */
    val chapter: Double?,
    val cover: String?,
    val image: CardImage?,
    val novelId: Long = 0,
    val chapterTitle: String = "",
    val language: String? = null,
    val spokenWords: String = words,
) {
    /** The width over the height, known before the picture loads. */
    val ratio: Float get() = image?.run { width.toFloat() / height } ?: NrSocialGeometry.QUOTE_RATIO
}

/** The card of a quote that has none, in the shape of its place, for the image loader to draw from its [face]. */
@Immutable
data class PlainCard(val face: CardFace, val ratio: Float = face.ratio)

/** The novel and the number of the chapter, or the novel alone for a chapter without a number. */
fun passageReference(novel: String, chapter: Double?): UiText = chapter?.let {
    UiText.Resource(R.string.ui_card_reference_label, listOf(novel, chapterNumberArgument(it)))
} ?: UiText.Raw(novel)
