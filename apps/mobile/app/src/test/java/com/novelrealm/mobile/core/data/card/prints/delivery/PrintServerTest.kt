package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.client.api.QuotePrintApi
import com.novelrealm.client.model.QuotePrintResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.prints.image.live
import com.novelrealm.mobile.core.data.card.prints.image.toCardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.atomicWrite
import com.novelrealm.mobile.core.network.dataOrNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MultipartBody
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import com.novelrealm.client.model.CardRecipe as WireRecipe

class PrintServerTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun printsFromBeforeTheChapterTitleOptionStillOpenForEditing() {
        val wire = CardRecipe().cardFields<CardRecipe, WireRecipe>()
        val older = wire.copy(credits = wire.credits.copy(chapterTitle = null))

        val received = QuotePrintResponse("2026-12-28", 1350, 7L, "/print", null, older, 1080)

        assertEquals(CardRecipe(), received.toCardPrint().recipe)
    }

    @Test
    fun choosingAnEarlierPrintOnAnotherPhoneSupersedesTheNewerImage() {
        val wire = CardRecipe().cardFields<CardRecipe, WireRecipe>()
        val current = CardPrint(id = 8L, createdAt = "2026-12-28T01:00:00Z")

        val chosen = QuotePrintResponse("2026-12-28T00:00:00Z", 1350, 7L, "/print", null, wire, 1080,
            selectedAt = "2026-12-28T02:00:00Z").toCardPrint()

        assertEquals(chosen, current.live(chosen))
        assertEquals(chosen, chosen.live(current))
    }

    @Test
    fun sendsThePhotoSeparatelyAndRecoversTheCompleteRecipeOnAnotherDevice() = runTest {
        val files = CardFiles(temp.newFolder(), temp.newFolder())
        val disk = CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }
        val recipe = CardRecipe(
            CardLook(size = .8f, italic = true, tint = CardColor("#AABBCC")),
            picture = CardPicture(PictureSource.PHOTO, panX = 20),
            credits = CardCredits(chapterTitle = true),
            words = CardText(marks = listOf(CardMark(0, 1, CardPen.MARKER_AND_PEN))),
        )

        files.image("image").atomicWrite { it.write(1) }
        files.photo("background").atomicWrite { it.write(2) }

        val api = PrintApi()
        val server = PrintServer(disk, api) { files.photo(it) }
        val print = CardPrint(recipe = recipe, local = "image", photo = "background")
        val uploaded = server.send(3L, print, current = false).dataOrNull()

        assertEquals(recipe, uploaded?.recipe)
        assertEquals("/photo", uploaded?.photo)
        assertEquals("/print", uploaded?.imageUrl)

        repeat(2) { server.send(3L, print, current = true) }
        assertEquals(listOf(null, "image", "image"), api.keys)
    }
}

private class PrintApi : QuotePrintApi {
    val keys = mutableListOf<String?>()

    override suspend fun create(
        quoteId: Long,
        current: Boolean,
        image: MultipartBody.Part,
        recipe: WireRecipe,
        idempotencyKey: String?,
        photo: MultipartBody.Part?,
    ): QuotePrintResponse {
        assertEquals(3L, quoteId)
        assertEquals(keys.isNotEmpty(), current)
        keys += idempotencyKey
        assertEquals(1L, image.body.contentLength())
        assertEquals(1L, photo?.body?.contentLength())
        assertEquals("marker-and-pen", recipe.words.marks.single().pen)

        return QuotePrintResponse("2026-12-28", 1350, 7L, "/print", "/photo", recipe, 1080)
    }
}
