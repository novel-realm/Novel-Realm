package com.novelrealm.mobile.core.data.card.store.cards

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.styles.CardStyles
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.StoredCard
import com.novelrealm.mobile.core.data.card.store.files.atomicWrite
import com.novelrealm.mobile.core.data.card.store.files.saveCard
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.network.ApiResult
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccountCardsTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles(temp.newFolder(), temp.newFolder()) }
    private val passage = CardPassage("雨", 1, "Story", null, 2, "Winter")
    private val recipe = CardRecipe(picture = CardPicture(PictureSource.PHOTO))

    private fun TestScope.disk() = CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }

    @Test
    fun theLastPictureEffectTravelsWithThePrivateDraft() = runTest {
        val draft = CardDraft(CardRecipe(), lastPicture = CardGround.HALF)
        val cards = AccountCards(disk(), { _, _ -> error("No print expected") }) {}

        cards.writeDraft(7, passage, draft)

        val reopened = AccountCards(disk(), { _, _ -> error("No print expected") }) {}

        assertEquals(draft, reopened.open(7, passage, null))
    }

    @Test
    fun aStaleExcerptIsIgnoredWithoutOverwritingTheStoredDraft() = runTest {
        val cards = AccountCards(disk(), { _, _ -> error("No print expected") }) {}
        val stale = CardDraft(recipe.copy(words = CardText(kept = CardRange(8, 10))))

        cards.writeDraft(7, passage, stale)

        assertEquals(CardDraft(recipe), cards.open(7, passage, null))
        assertEquals(stale, cards.draft(7).first())
    }

    @Test
    fun reopeningKeepsOnlyMarksThatCoverWholeCharacters() {
        val marks = listOf(CardMark(0, 2), CardMark(1, 2), CardMark(0, 1), CardMark(2, 6))
        val words = CardText(rewrite = "\uD801\uDC00", marks = marks)
        val draft = CardDraft(recipe.copy(words = words))

        assertEquals(listOf(CardMark(0, 2)), draft.forPassage(passage.original).recipe.words.marks)
    }

    @Test
    fun aMissingLocalPhotoCanBeRecoveredOnlyFromTheSamePrint() = runTest {
        val local = CardPrint(3, recipe, "/print", photo = UUID.randomUUID().toString(), local = "print",
            createdAt = "2026-12-30T09:00:00Z")
        val remote = local.copy(photo = "/photo", local = null)
        val cards = AccountCards(disk(), { _, _ -> ApiResult.Success(local) }) {}

        files.saveCard("7", StoredCard(local))

        assertEquals("/photo", cards.open(7, passage, remote).photo)

        val older = remote.copy(id = 2, createdAt = "2026-12-30T08:59:59Z")
        val newer = remote.copy(id = 4, createdAt = "2026-12-30T09:00:00.500Z", photo = "/later")

        assertEquals(local.photo, cards.open(7, passage, older).photo)
        assertEquals("/later", cards.open(7, passage, newer).photo)
        assertNull(cards.card(7).first()?.local)

        files.photo(requireNotNull(local.photo)).atomicWrite { it.write(1) }
        files.image("print").atomicWrite { it.write(1) }

        assertEquals(local.photo, cards.open(7, passage, remote).photo)
        assertEquals("print", cards.card(7).first()?.local)
    }

    @Test
    fun sharingFromAnOpenChapterTakesTheMostRecentOfflineSave() = runTest {
        val offline = CardPrint(recipe = recipe, local = "new")
        val snapshot = CardSource(passage, quoteId = 7, print = CardPrint(3, recipe, "/old"))
        val store = AccountCards(disk(), { _, _ -> ApiResult.Success(offline) }) {}

        files.image("new").atomicWrite { it.write(1) }

        assertEquals(snapshot, store.latest(snapshot))

        store.save(7, passage, CardDraft(recipe))

        assertEquals(offline, store.latest(snapshot).print)
        assertEquals(3L, snapshot.print?.id)
    }

    @Test
    fun clearingTheFavouriteGoesBackToTheLastSaveEvenAfterTryingAnotherStyle() = runTest {
        val disk = disk()
        val styles = CardStyles(disk, { "Style $it" }) {}
        val store = AccountCards(disk, { _, draft -> ApiResult.Success(CardPrint(recipe = draft.recipe)) }) {}
        val saved = CardDraft(CardRecipe(CardStyle.ETCHING.look.copy(split = .42f)))

        styles.keep(CardRecipe(CardStyle.HALF.look))

        val favourite = styles.styles.first().single()

        styles.chooseFirst(favourite.id)
        store.save(7, passage, saved)
        store.writeDraft(8, passage.copy(novelId = 8), CardDraft(CardRecipe(CardStyle.SYSTEM.look)))
        assertEquals(favourite.look, store.preferences.first().start.look)

        styles.chooseFirst(null)

        val next = store.open(9, passage.copy(novelId = 9), null)

        assertEquals(saved, next)
        assertEquals(next.recipe, store.preferences.first().start)
    }

    @Test
    fun aDifferentPassageTakesOnlyTheLastLookAndKeepsItsOwnCover() = runTest {
        val painted = CardPicture(PictureSource.PAINTING, "vesuvius")
        val story = CardDraft(CardRecipe(CardStyle.HALF.look, CardRatio.STORY, painted))
        val store = AccountCards(disk(), { _, draft ->
            ApiResult.Success(CardPrint(recipe = draft.recipe, local = "story"))
        }) {}

        store.save(7, passage, story)

        val next = store.open(8, passage.copy(novelId = 9), null)

        assertEquals(CardRecipe(CardStyle.HALF.look), next.recipe)
        assertEquals(story, store.open(7, passage, null))
    }

    @Test
    fun anEditMadeWhileAnEarlierSaveIsPrintingRemainsADraft() = runTest {
        val started = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val store = AccountCards(disk(), { _, draft ->
            started.complete(Unit)
            done.await()

            ApiResult.Success(CardPrint(recipe = draft.recipe, local = "first"))
        }) {}

        val original = CardDraft(CardRecipe())
        val next = CardDraft(recipe, "second")

        store.writeDraft(7, passage, original)

        val save = async { store.save(7, passage, original) }
        started.await()

        val writing = async { store.writeDraft(7, passage, next) }
        done.complete(Unit)

        assertTrue(save.await() is ApiResult.Success)
        assertTrue(writing.await())
        assertEquals(next, store.draft(7).first())
        assertEquals(next, store.open(7, passage, null))
    }

    @Test
    fun aPrintFinishingAfterAccountErasureDoesNotRestoreAnyFileOrQueueWork() = runTest {
        val disk = disk()
        val started = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val scheduled = mutableListOf<Long>()
        val cards = AccountCards(disk, { _, draft ->
            started.complete(Unit)
            done.await()

            ApiResult.Success(CardPrint(recipe = draft.recipe, local = "picture"))
        }, scheduled::add)

        cards.writeDraft(7, passage, CardDraft(recipe))

        val save = async { cards.save(7, passage, CardDraft(recipe)) }
        started.await()
        disk.close()
        CardDisk.erase(files, 1)
        done.complete(Unit)

        assertTrue(save.await() is ApiResult.Error)
        assertTrue(scheduled.isEmpty())
        assertNull(cards.draft(7).first())
        assertTrue(!files.root.exists() && !files.cache.exists())
    }
}
