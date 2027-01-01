package com.novelrealm.mobile.core.data.extension.lnreader.listing

import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import org.junit.Assert.assertEquals
import org.junit.Test

class PluginLanguagesTest {

    @Test
    fun theNamesOfAListAreFiledUnderTheLanguagesOfExplorer() {
        assertEquals(listOf("fr", "zh", "ko", "all"),
            listOf("Français", "中文, 汉语, 漢語", "조선말, 한국어", "Multi").map(::languageCode))
    }

    @Test
    fun aNameThatCarriesAReadingMarkIsStillKnown() {
        assertEquals("ar", languageCode("\u200Eالعربية"))
    }

    @Test
    fun aLanguageNobodyNamedGoesWithTheOthers() {
        assertEquals(SourceLanguages.OTHER, languageCode("Klingon"))
    }
}
