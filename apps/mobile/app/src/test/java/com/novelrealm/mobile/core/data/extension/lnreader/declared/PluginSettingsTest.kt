package com.novelrealm.mobile.core.data.extension.lnreader.declared

import com.novelrealm.mobile.core.data.extension.lnreader.engine.PluginFacts
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginStorage
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val DECLARED = """{"settings":{
    "url":{"label":"Address","value":"https://shelf.test"},
    "locked":{"type":"Switch","label":"Hide locked chapters","value":true},
    "sort":{"type":"Select","label":"Order","value":"new","options":[{"label":"Newest","value":"new"},{"label":"Oldest","value":"old"}]},
    "parts":{"type":"CheckboxGroup","label":"Parts","value":["a"],"options":[{"label":"A","value":"a"},{"label":"B","value":"b"}]}
}}"""

class PluginSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val orders = listOf(SourceSetting.Option("new", "Newest"), SourceSetting.Option("old", "Oldest"))
    private val parts = listOf(SourceSetting.Option("a", "A"), SourceSetting.Option("b", "B"))

    private fun settings(place: File) = PluginSettings(PluginFacts.of(DECLARED).settings, PluginStorage(place))

    @Test
    fun theSettingsShowWhatTheProgramDeclaresUntilTheMemberChooses() {
        assertEquals(listOf(
            SourceSetting.Text("url", "Address", "https://shelf.test"),
            SourceSetting.Toggle("locked", "Hide locked chapters", on = true),
            SourceSetting.Choice("sort", "Order", "new", orders),
            SourceSetting.Choices("parts", "Parts", setOf("a"), parts),
        ), settings(folder.root).all())
    }

    @Test
    fun whatTheMemberChoseIsThereAtTheNextStart() {
        val chosen = listOf(
            SourceSetting.Text("url", "Address", "http://192.168.1.4:25600"),
            SourceSetting.Toggle("locked", "Hide locked chapters", on = false),
            SourceSetting.Choice("sort", "Order", "old", orders),
            SourceSetting.Choices("parts", "Parts", setOf("a", "b"), parts),
        )

        chosen.forEach { settings(folder.root).keep(it) }

        assertEquals(chosen, settings(folder.root).all())
    }

    @Test
    fun theSettingsOfARemovedExtensionDoNotBringItsFolderBack() {
        val place = folder.newFolder("removed")
        val settings = settings(place)

        place.delete()
        settings.keep(SourceSetting.Toggle("locked", "Hide locked chapters", on = false))

        assertEquals(false, place.exists())
    }
}
