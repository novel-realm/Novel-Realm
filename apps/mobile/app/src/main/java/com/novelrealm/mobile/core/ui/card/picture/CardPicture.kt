package com.novelrealm.mobile.core.ui.card.picture

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.card.alone.CardGround
import com.novelrealm.mobile.core.ui.card.flight.cardSpot
import kotlin.math.abs

private const val SAME_SHAPE = 0.01f

/**
 * A quote as every screen shows it: the picture of its card, at its own ratio before it loads, or a plain card of its
 * words when the quote has none, and while its picture cannot be loaded. In a grid, whose cells share one [ratio], a
 * plain card takes that shape and a picture of another one stands whole over itself, blurred.
 */
@Composable
fun CardPicture(card: CardFace, modifier: Modifier = Modifier, author: String? = null, ratio: Float = card.ratio) {
    val description = cardDescription(card, author)
    val place = modifier.aspectRatio(ratio).semantics {
        contentDescription = description
        role = Role.Image
    }

    if (card.image == null || abs(ratio - card.ratio) < SAME_SHAPE) LoadedCard(card, ratio, place)
    else Box(place, Alignment.Center) {
        CardGround(card.image, Modifier.matchParentSize(), PlainCard(card))
        LoadedCard(card, card.ratio, Modifier.aspectRatio(card.ratio))
    }
}

@Composable
private fun LoadedCard(card: CardFace, ratio: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].toLanguageTag()
    val pictures = remember(card, ratio, context, language) {
        card.pictures(ratio).map { context.request(it, language) }
    }

    var missing by remember(pictures) { mutableIntStateOf(0) }
    val placeholder = ColorPainter(materialColors().surfaceSubtle)

    AsyncImage(pictures[missing], null, modifier.cardSpot(card.words),
        placeholder = placeholder, error = placeholder, contentScale = ContentScale.Crop,
        onError = { if (missing < pictures.lastIndex) missing++ })

    if (missing > 0) BackOnline { missing = 0 }
}

/** What to show of a card, best first: its print, its words on the cover of the novel, or on a painting. */
private fun CardFace.pictures(ratio: Float): List<Any> =
    listOfNotNull(image, PlainCard(this, ratio), PlainCard(copy(cover = null), ratio).takeIf { cover != null })

/** One key for a card at every size, so that a larger one starts from the picture already on screen. */
private fun Context.request(picture: Any, language: String): ImageRequest {
    val key = if (picture is CardImage) picture.local ?: picture.url else "$language;$picture"

    return ImageRequest.Builder(this).data(picture).memoryCacheKey(key).placeholderMemoryCacheKey(key).build()
}

/** Calls [onBack] when the network comes back, never when it was there all along. */
@Composable
private fun BackOnline(onBack: () -> Unit) {
    val online = networkAvailable()
    val missed = remember { mutableStateOf(false) }

    SideEffect(online) {
        if (online && missed.value) onBack()

        missed.value = !online
    }
}

/** What a screen reader says of a card: who quoted it when its screen knows, the novel, the chapter and the words. */
@Composable
internal fun cardDescription(card: CardFace, author: String?): String {
    val reference = passageReference(card.novel, card.chapter).resolve()

    return if (author == null) stringResource(R.string.ui_card_description, reference, card.spokenWords)
    else stringResource(R.string.ui_card_member_description, author, reference, card.spokenWords)
}
