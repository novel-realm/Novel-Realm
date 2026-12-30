package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.client.model.QuotePrintResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.StoredCard
import com.novelrealm.mobile.core.data.card.store.files.saveCard
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.chapterQuote
import com.novelrealm.mobile.core.data.passage.quoteAnchor
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import java.io.IOException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FirstPrintTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles(temp.newFolder(), temp.newFolder()) }
    private var remote: QuoteResponse = earlierQuote()
    private val changed = CardPrint(recipe = CardRecipe(CardStyle.PAGE.look), local = "edit")
    private val sent = mutableListOf<Pair<String?, Boolean>>()
    private val quotes = FakeQuoteApi().apply {
        onAnchor = { quoteAnchor(7, 1, "hash") }
        onListInChapter = { listOf(chapterQuote(remote, 1, "Night")) }
    }

    private fun TestScope.phone(): PrintDelivery {
        val disk = CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }
        val first = FirstPrint(quotes, { _, old ->
            assertEquals(CardStyle.HALF.look, old.recipe.look)
            assertEquals("/photo", old.photo)

            ApiResult.Success(CardPrint(recipe = old.recipe, photo = old.photo, local = "original"))
        }) { _, picture, current ->
            sent += picture.local to current

            if (picture.local == "original") {
                val old = QuotePrintResponse(remote.createdAt, 1920, 8, "/image", picture.photo,
                    requireNotNull(picture.recipe).cardFields(), 1080)
                remote = remote.copy(print = old)
            }

            if (sent.size == 2) ApiResult.Error(null, "lost connection") else ApiResult.Success(picture.copy(id = 9))
        }

        return PrintDelivery(disk, first) {}
    }

    @Test
    fun aSaveBeforeBackfillCompletesTheEarlierPublicationBeforeTheEditAcrossRestarts() = runTest {
        files.saveCard("3", StoredCard(changed))

        assertFalse(phone().flush())
        assertEquals(changed, files.saved("3")?.print)
        assertTrue(phone().flush())

        assertEquals(listOf("original" to false, "edit" to true, "edit" to true), sent)
        assertEquals(9L, files.saved("3")?.print?.id)
        assertEquals(CardStyle.HALF.id, remote.print?.recipe?.look?.style)
    }

    @Test
    fun aSendWaitsForTheOriginalEvenWhenTheFirstLookupFailed() = runTest {
        quotes.onAnchor = { throw IOException("offline") }
        assertTrue(phone().ensure(3, changed) is ApiResult.Error)
        assertTrue(sent.isEmpty())

        quotes.onAnchor = { quoteAnchor(7, 1, "hash") }
        assertTrue(phone().ensure(3, changed) is ApiResult.Error)
        assertEquals(9L, phone().ensure(3, changed).dataOrNull())

        assertEquals(listOf("original" to false, "edit" to false, "edit" to false), sent)
        assertFalse(files.card("3").exists())
    }
}
