package com.novelrealm.mobile.feature.card

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.card.shown.face
import com.novelrealm.mobile.core.data.card.shown.groundPicture
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.ui.card.alone.CardGround
import com.novelrealm.mobile.core.ui.card.alone.cardPlace
import com.novelrealm.mobile.core.ui.card.flight.flying
import com.novelrealm.mobile.core.ui.card.flight.waiting
import com.novelrealm.mobile.core.ui.card.picture.CardPicture
import com.novelrealm.mobile.core.ui.card.picture.PlainCard
import kotlin.math.absoluteValue

private const val EDGE_ALPHA = 0.1f

/** The cards side by side, each at the same place between the bars. */
@Composable
internal fun CardPages(cards: List<ShownCard>, stage: CardStage, room: PaddingValues, modifier: Modifier = Modifier) {
    HorizontalPager(stage.pager, modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { page ->
        val card = cards[page]
        val face = card.source.face
        val edge = Modifier.clip(NrShape.large)
            .border(NrLayout.hairline, NrPigment.white.copy(alpha = EDGE_ALPHA), NrShape.large)

        Box(Modifier.fillMaxSize().cardPlace(face.ratio, room)) {
            val flying = if (page == stage.pager.currentPage) Modifier.flying(stage.flight)
                else Modifier.waiting(stage.flight)

            CardPicture(face, flying.fillMaxSize().then(edge), card.author?.pseudo)
        }
    }
}

/** The ground of the card shown, into which the next one fades as a swipe brings it. */
@Composable
internal fun CardGrounds(cards: List<ShownCard>, pager: PagerState, modifier: Modifier = Modifier) {
    val near = (pager.settledPage - 1..pager.settledPage + 1).filter { it in cards.indices }

    Box(modifier.fillMaxSize()) {
        near.sortedBy { it != pager.settledPage }.forEach { page ->
            val card = cards[page].source

            CardGround(card.groundPicture, Modifier.fillMaxSize().graphicsLayer {
                val away = (pager.currentPage - page + pager.currentPageOffsetFraction).absoluteValue

                alpha = if (page == pager.settledPage) 1f else (1f - away).coerceIn(0f, 1f)
            }, spare = PlainCard(card.face))
        }
    }
}
