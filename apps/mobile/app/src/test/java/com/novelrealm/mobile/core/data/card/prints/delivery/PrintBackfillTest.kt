package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.client.model.CardLook
import com.novelrealm.client.model.CardPicture
import com.novelrealm.client.model.CardPictureSource
import com.novelrealm.client.model.CardRatio
import com.novelrealm.client.model.CardSignature
import com.novelrealm.client.model.CardTemplate
import com.novelrealm.client.model.CardTint
import com.novelrealm.client.model.QuoteCardDesign
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.StoredCard
import com.novelrealm.mobile.core.data.card.store.files.saveCard
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.passage.quotePage
import com.novelrealm.mobile.core.network.ApiResult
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

class PrintBackfillTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles(temp.newFolder(), temp.newFolder()) }
    private val api = FakeQuoteApi()
    private val old = earlierQuote()

    private val uploads = mutableListOf<CardPrint>()
    private var offline = false

    private fun TestScope.scanner(onDraw: () -> Unit = {}): PrintBackfill {
        val disk = CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }
        val delivery = PrintDelivery(disk, { _, print, current ->
            assertTrue(current)
            uploads += print

            ApiResult.Success(print.copy(id = 8, createdAt = old.createdAt))
        }) {}

        return PrintBackfill(disk, api, { _, draft ->
            onDraw()

            if (offline) ApiResult.Error(null, "Cannot fetch photo")
            else ApiResult.Success(CardPrint(recipe = draft.recipe, local = "jpeg", photo = draft.photo))
        }, delivery)
    }

    @Test
    fun aRestartContinuesWithTheFailedPageAndConvertsTheServerDesignOnlyOnce() = runTest {
        val pages = mutableListOf<Int>()
        api.onList = { _, page ->
            pages += page

            if (page == 1 && pages.size == 2) throw IOException("Offline")

            quotePage(listOf(old), page, 2, 2)
        }

        assertFalse(scanner().run())
        assertTrue(scanner().run())
        assertTrue(scanner().run())
        assertEquals(listOf(0, 1, 1), pages)
        assertEquals(CardStyle.HALF.look, uploads.single().recipe?.look)
        assertEquals("/photo", uploads.single().photo)
        assertEquals(8L, files.saved("3")?.print?.id)
    }

    @Test
    fun losingTheNetworkWhileLoadingAPhotoDoesNotMarkThePageAsDone() = runTest {
        api.onList = { _, page -> quotePage(emptyList(), page, 0, 1) }

        assertTrue(scanner().run())

        api.onList = { _, page -> quotePage(listOf(old), page, 1, 1) }
        offline = true

        assertFalse(scanner().received(listOf(old)))
        assertFalse(scanner().run())
        assertTrue(uploads.isEmpty())

        offline = false

        assertTrue(scanner().run())
        assertEquals("/photo", uploads.single().photo)
    }

    @Test
    fun anEditDuringDrawingTakesPrecedenceOverTheOldDesign() = runTest {
        val now = StoredCard(CardPrint(recipe = CardRecipe(), local = "latest"))
        val conversion = scanner { files.saveCard("3", now) }

        assertTrue(conversion.update(old))
        assertTrue(uploads.isEmpty())
        assertEquals(now, files.saved("3"))
    }
}

internal fun earlierQuote() = quote(3, 5, 7, "Night").let { quote ->
    val look = CardLook(null, null, null, CardTemplate.FENETRE, CardTint.AUTO)
    val picture = CardPicture(null, null, CardPictureSource.PHOTO, 1f)
    val design = QuoteCardDesign(null, null, look, null, picture, CardRatio.STORY, null, 2,
        CardSignature(true, false, false))

    quote.copy(card = QuoteCardResponse(design, "/photo", quote.createdAt))
}
