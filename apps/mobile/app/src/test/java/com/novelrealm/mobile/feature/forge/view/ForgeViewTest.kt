package com.novelrealm.mobile.feature.forge.view

import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.designsystem.palette.NrHsv
import com.novelrealm.mobile.feature.forge.edit.CardTint
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgeViewTest {
    private val view = ForgeView()

    @Test
    fun anOpenWritingDialogSurvivesRestorationUntilDismissed() {
        for (layer in listOf(ForgeLayer.Correction, ForgeLayer.Rename("mine"))) {
            val open = view.copy(layer = layer)
            val back = Json.decodeFromString<ForgeView>(Json.encodeToString(open))

            assertEquals(open, back)
            assertEquals(view, back.back())
        }
    }

    @Test
    fun backClosesWhatIsOnTopFirst() {
        val covered = view.opened(ForgeTab.TEXT).aloneOnScreen().copy(layer = ForgeLayer.Styles)
        val alone = requireNotNull(covered.back())
        val tools = requireNotNull(alone.back())

        assertTrue(alone.alone && alone.layer == null)
        assertEquals(view.opened(ForgeTab.TEXT), tools)
        assertNull(tools.back())
    }

    @Test
    fun theRingStandsOnWhatTheToolChanges() {
        assertNull(view.held)
        assertEquals(CardPiece.PICTURE, view.opened(ForgeTab.GROUND).held)
        assertEquals(CardPiece.TEXT, view.opened(ForgeTab.TEXT).held)
        assertNull(view.paged(TextPage.MARK).held)
        assertEquals(CardPiece.SIGNATURE, view.opened(ForgeTab.SIGNATURE).held)
        assertNull(view.opened(ForgeTab.TEXT).aloneOnScreen().held)
    }

    @Test
    fun wordToolsHideTheHandleOnEntryAndRestoreItOnReturn() {
        for (page in listOf(TextPage.PHRASE, TextPage.MARK)) {
            val words = view.paged(page)
            val preview = words.aloneOnScreen().toggleTools()
            val tab = words.opened(ForgeTab.STYLE).opened(ForgeTab.TEXT)

            assertNull(words.held)
            assertEquals(words.copy(held = CardPiece.TEXT), preview)
            assertEquals(preview, tab)
            assertTrue(tab.byWord)
            assertNull(tab.paged(page).held)
        }
    }

    @Test
    fun aTabComesBackOnThePageItWasLeftOn() {
        val left = view.paged(TextPage.DECOR).opened(ForgeTab.STYLE)

        assertEquals(TextPage.DECOR, left.opened(ForgeTab.TEXT).textPage)
    }

    @Test
    fun seeingTheCardAloneDoesNotCloseTheColourPicker() {
        val picker = ForgeLayer.Picker(CardTint.LETTERS, NrHsv(10f, .4f, .6f), touched = true)
        val tools = view.opened(ForgeTab.TEXT).copy(layer = picker)
        val preview = tools.toggleTools()

        assertEquals(tools, preview.toggleTools())
        assertEquals(tools, preview.back())
        assertNull(tools.back()?.picker)
        assertNull(tools.opened(ForgeTab.GROUND).picker)
    }

    @Test
    fun theWordsAreTakenOneByOneOnTheirPagesOnly() {
        assertTrue(view.paged(TextPage.MARK).byWord)
        assertFalse(view.paged(TextPage.MARK).shortening)
        assertTrue(view.paged(TextPage.PHRASE).shortening)
        assertFalse(view.paged(TextPage.PHRASE).opened(ForgeTab.GROUND).byWord)
        assertFalse(view.paged(TextPage.PHRASE).aloneOnScreen().shortening)
    }

    @Test
    fun theEditorComesBackWhereItWasWithNothingOverTheTools() {
        val left = view.paged(TextPage.MARK).copy(pen = null, layer = ForgeLayer.Paintings)
        val back = Json.decodeFromString<ForgeView>(Json.encodeToString(left))

        assertEquals(left.copy(layer = null), back)
        assertEquals(CardPen.MARKER, Json.decodeFromString<ForgeView>("{}").pen)
    }
}
