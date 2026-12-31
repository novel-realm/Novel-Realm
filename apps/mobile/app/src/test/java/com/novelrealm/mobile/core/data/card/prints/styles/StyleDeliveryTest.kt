package com.novelrealm.mobile.core.data.card.prints.styles

import com.novelrealm.client.api.CardStyleApi
import com.novelrealm.client.model.CardStyleRequest
import com.novelrealm.client.model.CardStyleResponse
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.preferences
import com.novelrealm.mobile.core.data.card.store.files.styles
import com.novelrealm.mobile.core.network.dataOrNull
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StyleDeliveryTest {
    @get:Rule val temp = TemporaryFolder()

    private val server = StyleDeliveryFixtureTest()
    private val recipe = CardRecipe(CardStyle.PAGE.look, picture = CardPicture(PictureSource.PAINTING, "vesuvius"))

    private fun freshFiles() = CardFiles(temp.newFolder(), temp.newFolder())

    private fun TestScope.phone(files: CardFiles = freshFiles()) =
        CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }

    private fun styles(disk: CardDisk) = CardStyles(disk, { "Style $it" }) {}

    @Test
    fun keepingTheSameLookTwiceReturnsTheOriginalStyleEvenWithNewFraming() = runTest {
        val disk = phone()
        val local = styles(disk)
        val framed = recipe.copy(picture = recipe.picture.copy(zoom = 50, panX = 80))
        val saved = requireNotNull(local.keep(framed).dataOrNull())
        val other = requireNotNull(local.keep(CardRecipe(CardStyle.HALF.look)).dataOrNull())
        val again = local.keep(recipe.copy(look = saved.look)).dataOrNull()

        assertEquals(saved, again)
        assertEquals(listOf(other, saved), local.styles.first())
        assertEquals(2, disk.files.styles().changes.size)
    }

    @Test
    fun aStyleKeptBeforeTheServerUpdateReachesTheOtherPhoneAfterwards() = runTest {
        val disk = phone()
        val local = styles(disk)
        val saved = requireNotNull(local.keep(recipe).dataOrNull())
        val older = object : CardStyleApi by server {
            override suspend fun create(cardStyleRequest: CardStyleRequest): CardStyleResponse =
                throw refusal(HTTP_NOT_FOUND, "RESOURCE_NOT_FOUND")
        }

        assertFalse(StyleDelivery(disk, older).sync())
        assertEquals(saved, local.styles.first().single())

        local.rename(saved.id, "Volcano")
        disk.close()

        assertTrue(StyleDelivery(phone(disk.files), server).sync())

        val other = phone()
        assertTrue(StyleDelivery(other, server).sync())
        assertEquals("Volcano", styles(other).styles.first().single().name)
    }

    @Test
    fun aCreationWithALostAnswerKeepsItsKeyAcrossDeathAndLaterEdits() = runTest {
        val disk = phone()
        val local = styles(disk)
        val saved = requireNotNull(local.keep(recipe).dataOrNull())
        assertEquals("Style 1", saved.name)
        server.loseNextReply = true

        assertFalse(StyleDelivery(disk, server).sync())
        local.rename(saved.id, "Lava")
        local.chooseFirst(saved.id)

        val edits = disk.files.styles().changes.drop(1).map { it.client }
        disk.close()

        val back = syncedPhone(disk.files)
        val other = syncedPhone()

        assertRecoveredStyle(other, saved.id, edits)
        assertTrue(styles(back).styles.first().single().first)
        assertTrue(local.styles.first().isEmpty())
    }

    private suspend fun TestScope.syncedPhone(files: CardFiles = freshFiles()): CardDisk {
        val disk = phone(files)
        assertTrue(StyleDelivery(disk, server).sync())

        return disk
    }

    private suspend fun assertRecoveredStyle(other: CardDisk, id: String, edits: List<String?>) {
        assertEquals(1, server.rows.size)
        assertEquals(2, server.edits.filterNotNull().distinct().size)
        assertEquals(edits, server.edits.map { it.toString() })
        assertEquals("Lava", styles(other).styles.first().single().name)
        assertEquals(id, styles(other).styles.first().single().id)

        val chosen = recipe.copy(look = recipe.look.copy(style = id), picture = recipe.picture.copy(chosen = false))
        assertEquals(chosen, other.files.preferences().preferences(other.files.styles()).start)
    }

    @Test
    fun undoPutsAStyleBetweenItsNeighboursEvenAfterSync() = runTest {
        val disk = phone()
        val local = styles(disk)
        val sync = StyleDelivery(disk, server)

        local.keep(recipe)

        val middle = requireNotNull(local.keep(CardRecipe(CardStyle.HALF.look)).dataOrNull())

        local.keep(CardRecipe(CardStyle.ETCHING.look))
        assertTrue(sync.sync())

        val before = local.styles.first()

        local.delete(middle.id)
        assertTrue(sync.sync())
        local.undo(middle, before)
        assertEquals(before, local.styles.first())
        assertTrue(sync.sync())
        assertEquals(before, styles(phone(disk.files)).styles.first())
    }

    @Test
    fun deleteAndUndoStayInOrderOfflineAndTheOtherPhoneCanRemoveTheFirstChoice() = runTest {
        val disk = phone()
        val local = styles(disk)

        deleteAndRestoreDefault(local)
        assertTrue(StyleDelivery(disk, server).sync())

        val other = phone()
        val remote = styles(other)
        assertTrue(StyleDelivery(other, server).sync())
        assertEquals("Style 2", remote.styles.first().single { it.first }.name)

        remote.chooseFirst(null)
        assertTrue(StyleDelivery(other, server).sync())
        assertTrue(StyleDelivery(disk, server).sync())
        assertFalse(local.styles.first().any { it.first })
    }

    private suspend fun deleteAndRestoreDefault(local: CardStyles) {
        val first = requireNotNull(local.keep(recipe).dataOrNull())
        val second = requireNotNull(local.keep(CardRecipe(CardStyle.HALF.look)).dataOrNull())
        assertEquals("Style 2", second.name)
        local.chooseFirst(first.id)
        local.chooseFirst(second.id)

        val before = local.styles.first()
        val chosen = before.single { it.first }

        local.delete(chosen.id)
        assertEquals(listOf(first), local.styles.first())
        local.undo(chosen, before)
        assertEquals(before, local.styles.first())
    }
}
