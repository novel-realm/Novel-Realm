package com.novelrealm.mobile.feature.card

import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CardRouteTest {
    private val passage = CardPassage("The sea withdrew.", 3, "Tides", null, 9, "The quay")
    private val quotes = (1L..4L).map { ShownCard(CardSource(passage, it), CardOrigin.Quote(it)) }

    @Test
    fun deletingAQuoteBeforeTheOneShownKeepsThatOneShown() {
        val left = CardRoute.of(quotes, 0).withoutQuote(1, index = 2)

        assertEquals(quotes.drop(1), left?.shown())
        assertEquals(1, left?.index)
    }

    @Test
    fun deletingTheLastCardShownGoesBackToTheOneBefore() {
        assertEquals(2, CardRoute.of(quotes, 3).withoutQuote(4, index = null)?.index)
    }

    @Test
    fun deletingTheOnlyCardClosesItsScreen() {
        assertNull(CardRoute.of(quotes.take(1)).withoutQuote(1, index = 0))
    }

    @Test
    fun aPostKeepsItsCardOnceItsQuoteIsDeleted() {
        val route = CardRoute.of(listOf(ShownCard(CardSource(passage, 1, 8), CardOrigin.Post(8))))

        assertSame(route, route.withoutQuote(1, index = 0))
    }
}
