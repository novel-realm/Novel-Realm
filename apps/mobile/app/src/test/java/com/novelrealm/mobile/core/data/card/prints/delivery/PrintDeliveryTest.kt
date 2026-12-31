package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.mobile.core.data.card.dressing.picturing
import com.novelrealm.mobile.core.data.card.dressing.wear
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.AccountCards
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.atomicWrite
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrintDeliveryTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles(temp.newFolder(), temp.newFolder()) }
    private val passage = CardPassage("Night", 1, "Story", null, 7, "The end")
    private val page = CardDraft(CardRecipe(CardStyle.PAGE.look))
    private val sky = CardDraft(CardRecipe(CardStyle.GREAT_SKY.look))

    private fun TestScope.phone() = CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }

    private fun cards(disk: CardDisk) = AccountCards(disk, { _, draft ->
        val local = draft.recipe.look.style
        files.image(local).atomicWrite { it.write(1) }

        ApiResult.Success(CardPrint(recipe = draft.recipe, photo = draft.photo, local = local))
    }) {}

    @Test
    fun aCoverPickedByHandSurvivesReopeningTheDraftAndUploadingThePrint() = runTest {
        val disk = phone()
        val store = cards(disk)
        val recipe = page.recipe.picturing(CardPicture(), sky.recipe.look.ground, page.recipe.look)
        val draft = CardDraft(recipe)
        val delivery = PrintDelivery(disk, { _, print, _ ->
            ApiResult.Success(print.copy(id = 5, recipe = recipe.copy(picture = CardPicture())))
        }) {}

        store.writeDraft(1, passage, draft)
        assertEquals(draft, store.open(1, passage, null))
        store.save(1, passage, draft)
        assertTrue(delivery.flush())

        val saved = store.open(1, passage, null)
        assertEquals(draft, saved)
        assertTrue(saved.recipe.wear(CardStyle.ANNOTATED.look).look.ground.pictured)
    }

    @Test
    fun savesAndDraftsSurviveOfflineAndOnlyTheSavedPictureLeavesOnRestart() = runTest {
        val store = saveOfflineAndClose()
        val back = phone()
        val reopened = cards(back)
        val sent = mutableListOf<CardPrint>()
        val delivery = PrintDelivery(back, { _, print, _ ->
            sent += print

            ApiResult.Success(print.copy(id = 10))
        }) {}

        assertNull(store.card(1).first())
        assertEquals(page, reopened.card(1).first()?.draft)
        assertEquals(sky, reopened.open(1, passage, null))

        assertTrue(delivery.flush())
        assertTrue(delivery.flush())
        assertEquals(page, sent.single().draft)
        assertEquals(10L, reopened.card(1).first()?.id)

        assertEquals(listOf(CardColor("#002244")), reopened.preferences.first().recent)
        assertTrue(reopened.preferences.first().marked)
        assertEquals(page.recipe, reopened.preferences.first().start)
    }

    private suspend fun TestScope.saveOfflineAndClose(): AccountCards {
        val disk = phone()
        val store = cards(disk)

        store.save(1, passage, page)
        store.writeDraft(1, passage, sky)
        store.marked()
        store.picked(CardColor("#002244"))
        store.picked(CardColor("#002244"))

        assertFalse(PrintDelivery(disk, { _, _, _ -> ApiResult.Error(null, "") }) {}.flush())
        disk.close()

        return store
    }

    @Test
    fun aLateAnswerCannotReplaceANewerSaveAndSendingTheOldPictureDoesNotMakeItCurrent() = runTest {
        val disk = phone()
        val store = cards(disk)
        val old = store.save(2, passage, page).dataOrNull()
        val paused = PausedUploads(disk)

        val first = async { paused.delivery.flush() }
        paused.started.await()
        store.save(2, passage, sky)

        val second = async { paused.delivery.flush() }
        paused.finish.complete(Unit)

        assertTrue(first.await())
        assertTrue(second.await())
        assertEquals(3L, paused.delivery.ensure(2, old).dataOrNull())
        assertEquals(listOf(page to true, sky to true, page to false), paused.uploads)
        assertEquals(sky, store.card(2).first()?.draft)
        assertEquals(2L, store.card(2).first()?.id)
    }

    @Test
    fun renewingAnExpiredAttachmentNeverReplacesTheAuthorsCard() = runTest {
        val disk = phone()
        val store = cards(disk)
        val delivery = PrintDelivery(disk, { _, print, current ->
            assertFalse(current)
            assertNull(print.id)
            assertEquals("expired", print.local)

            ApiResult.Success(print.copy(id = 45))
        }) {}

        store.save(1, passage, page)

        assertEquals(45L, delivery.renew(1, CardPrint(5, sky.recipe, local = "expired")).dataOrNull())
        assertEquals(page, store.card(1).first()?.draft)
        assertNull(store.card(1).first()?.id)
    }

    @Test
    fun aSavedCardWaitsForThePrintEndpointWithoutReplacingItsDraft() = runTest {
        val disk = phone()
        val store = cards(disk)
        val errors = mutableListOf<ApiResult.Error>()
        val delivery = PrintDelivery(disk, { _, _, _ ->
            ApiResult.Error(HTTP_NOT_FOUND, "", reason = "RESOURCE_NOT_FOUND")
        }, errors::add)

        store.save(1, passage, page)
        store.writeDraft(1, passage, sky)

        assertFalse(delivery.flush())
        assertTrue(errors.isEmpty())
        assertEquals(page, store.card(1).first()?.draft)
        assertEquals(sky, store.draft(1).first())

        val retry = PrintDelivery(disk, { _, print, _ -> ApiResult.Success(print.copy(id = 9)) }, errors::add)

        assertTrue(retry.flush())
        assertEquals(9L, store.card(1).first()?.id)
        assertEquals(sky, store.open(1, passage, null))
    }

    @Test
    fun anUnreadableUploadReplyLeavesTheSamePictureQueuedUntilTheServerReturnsItsId() = runTest {
        val disk = phone()
        val store = cards(disk)
        val errors = mutableListOf<ApiResult.Error>()
        val delivery = PrintDelivery(disk, { _, _, _ -> ApiResult.Error(null, "", ApiErrorKind.Decode) },
            errors::add)

        store.save(2, passage, page)

        assertFalse(delivery.flush())
        assertTrue(errors.isEmpty())

        val retry = PrintDelivery(disk, { _, print, _ -> ApiResult.Success(print.copy(id = 20)) }, errors::add)

        assertTrue(retry.flush())
        assertEquals(20L, store.card(2).first()?.id)
    }

    @Test
    fun removalRetiresTheUploadedCardButRecoversItsNewerDraftOnlyOnce() = runTest {
        val disk = phone()
        val store = cards(disk)
        val errors = mutableListOf<String?>()
        val delivery = PrintDelivery(disk, { _, print, _ -> ApiResult.Success(print.copy(id = 8)) }) {
            errors += it.reason
        }

        store.save(2, passage, page)
        assertTrue(delivery.flush())
        store.writeDraft(2, passage, sky)
        delivery.removed(2)
        delivery.removed(2)

        assertNull(store.card(2).first())
        assertNull(store.draft(2).first())
        assertEquals(sky, store.open(null, passage, null))
        assertEquals(listOf("QUOTE_NOT_FOUND"), errors)
    }

    @Test
    fun aGoneQuoteReportsTheRefusalAndLeavesTheDraftForTheSamePassage() = runTest {
        val disk = phone()
        val store = cards(disk)
        val errors = mutableListOf<Int?>()
        val delivery = PrintDelivery(disk, { _, _, _ -> ApiResult.Error(HTTP_GONE, "") }) { errors += it.code }

        store.save(1, passage, sky)
        assertTrue(delivery.flush())
        assertTrue(delivery.flush())

        assertEquals(listOf(HTTP_GONE), errors)
        assertNull(store.card(1).first())
        assertEquals(sky, store.open(3, passage, null))
    }
}

private class PausedUploads(disk: CardDisk) {
    val started = CompletableDeferred<Unit>()
    val finish = CompletableDeferred<Unit>()
    val uploads = mutableListOf<Pair<CardDraft?, Boolean>>()
    val delivery = PrintDelivery(disk, { _, print, current ->
        uploads += print.draft to current
        started.complete(Unit)
        finish.await()

        ApiResult.Success(print.copy(id = uploads.size.toLong()))
    }) {}
}
