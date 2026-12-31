package com.novelrealm.mobile.core.designsystem.preferencescreen

import org.junit.Assert.assertEquals
import org.junit.Test

class PreferenceScreenTest {
    private val items = listOf(
        Preference.Text("Télécharger uniquement en Wi-Fi"),
        Preference.Group("Suppression", listOf(Preference.Switch("Après lecture", false, {}))),
        Preference.Group("Caché", listOf(Preference.Text("Invisible")), visible = false),
        Preference.Group("Automatique", listOf(
            Preference.Switch("Nouveaux chapitres", false, {}, visible = false),
            Preference.Text("Dernier"),
        )),
    )

    @Test
    fun theHighlightedRowIsCountedAsTheListLaysOutHeadersRowsAndGaps() {
        assertEquals(0, items.highlightIndex("Télécharger uniquement en Wi-Fi"))
        assertEquals(1, items.highlightIndex("Suppression"))
        assertEquals(2, items.highlightIndex(preferenceKey("Suppression", "Après lecture")))
        assertEquals(4, items.highlightIndex("Automatique"))
        assertEquals(6, items.highlightIndex(preferenceKey("Automatique", "Dernier")))
    }

    @Test
    fun aRowAndAHeaderSharingATitleAreToldApartByTheGroupOfTheRow() {
        val shared = listOf(
            Preference.Group("Sur cet appareil", listOf(Preference.Text("Messages privés"))),
            Preference.Group("Messages privés", listOf(Preference.Switch("Aperçu", true, {}))),
        )

        assertEquals(1, shared.highlightIndex(preferenceKey("Sur cet appareil", "Messages privés")))
        assertEquals(3, shared.highlightIndex("Messages privés"))
    }

    @Test
    fun aRowOfAHiddenGroupOrAnUnknownTitleHasNoPlace() {
        assertEquals(-1, items.highlightIndex(preferenceKey("Caché", "Invisible")))
        assertEquals(-1, items.highlightIndex("Inconnu"))
    }

    @Test
    fun severalChoicesReadAsTheirLabelsOrAsTheWordOfTheRowWithoutAny() {
        val entries = mapOf("read" to "Lus", "started" to "Commencés")
        val row = Preference.MultiChoice("Ignorer", setOf("started"), entries, {}, "Jamais")

        assertEquals("Commencés", row.subtitle)
        assertEquals("Jamais", row.copy(values = emptySet()).subtitle)
    }
}
