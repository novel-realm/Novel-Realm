package com.novelrealm.mobile.core.data.extension.lnreader.listing

import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginListTest {

    private fun entry(id: String, site: String, more: String = "") = """{
        "id":"$id","name":"Name of $id","site":"$site","lang":"English","version":"1.2.0",
        "url":"https://files.test/$id.js"$more
    }"""

    @Test
    fun aListOfLnReaderGivesItsExtensionsWithTheirFileAndTheirIcon() {
        val icon = ""","iconUrl":"https://files.test/l.png""""
        val offers = pluginOffers("[${entry("lumiere", "https://lumiere.test/", icon)}]")

        assertEquals(listOf(ExtensionOffer("lumiere", "Name of lumiere", "en", "1.2.0", "https://files.test/lumiere.js",
            "https://files.test/l.png", "https://lumiere.test/", personal = false, ContentRating.SAFE)), offers)
    }

    @Test
    fun anExtensionWhoseSiteIsNoAddressReadsAServerOfTheReader() {
        val offer = pluginOffers("[${entry("shelf", "Configure me")}]")?.single()

        assertEquals(true to null, offer?.let { it.personal to it.site })
    }

    @Test
    fun anEntryThatLacksAFieldDoesNotHideTheOthers() {
        val offers = pluginOffers("""[{"id":"half"}, ${entry("whole", "https://whole.test/")}, 3]""")

        assertEquals(listOf("whole"), offers?.map { it.id })
    }

    @Test
    fun aListOfAnotherShapeIsLeftToTheOtherEngines() {
        assertNull(pluginOffers("""{"extensions":[${entry("lumiere", "https://lumiere.test/")}]}"""))
        assertNull(pluginOffers("""[{"pkg":"eu.example","name":"Example"}]"""))
        assertNull(pluginOffers("<html>Not found</html>"))
    }
}
