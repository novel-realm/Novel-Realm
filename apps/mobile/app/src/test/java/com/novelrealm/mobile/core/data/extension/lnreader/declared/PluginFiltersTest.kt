package com.novelrealm.mobile.core.data.extension.lnreader.declared

import com.novelrealm.mobile.core.data.extension.lnreader.engine.PluginFacts
import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OPTIONS =
    """[{"label":"Action","value":"1"},{"label":"Drama","value":"2"},{"label":"Magic","value":"3"}]"""

class PluginFiltersTest {

    private fun filters(declared: String) = filterListOf(PluginFacts.of("""{"filters":$declared}""").filters)

    private fun assertChosen(expected: String, filters: FilterList) =
        assertEquals(Json.parseToJsonElement(expected).jsonObject, chosenOf(filters))

    private inline fun <reified F : Filter<*>> FilterList.named(name: String) =
        filterIsInstance<F>().first { it.name == name }

    @Test
    fun filtersTheMemberLeavesAloneGoBackAsTheProgramSetThem() {
        assertChosen("""{
                "order":"2","genre":["3"],"done":true,"words":"moon","tags":{"include":["1"],"exclude":["2"]}
            }""", filters("""{
                "order":{"type":"Picker","label":"Order","value":"2","options":$OPTIONS},
                "genre":{"type":"Checkbox","label":"Genre","value":["3"],"options":$OPTIONS},
                "done":{"type":"Switch","label":"Finished","value":true},
                "words":{"type":"Text","label":"Words","value":"moon"},
                "tags":{"type":"XCheckbox","label":"Tags","value":{"include":["1"],"exclude":["2"]},"options":$OPTIONS}
            }"""))
    }

    @Test
    fun whatTheMemberSetsReachesTheProgramUnderTheKeyOfEachFilter() {
        val filters = filters("""{
            "order":{"type":"Picker","label":"Order","value":"1","options":$OPTIONS},
            "genre":{"type":"Checkbox","label":"Genre","value":[],"options":$OPTIONS},
            "tags":{"type":"XCheckbox","label":"Tags","value":{},"options":$OPTIONS}
        }""")

        filters.named<Filter.Select<*>>("Order").state = 2
        filters.named<Filter.Group<*>>("Genre").state.filterIsInstance<Filter.CheckBox>().last().state = true
        filters.named<Filter.Group<*>>("Tags").state.filterIsInstance<Filter.TriState>().first().state =
            Filter.TriState.STATE_EXCLUDE

        assertChosen("""{"order":"3","genre":["3"],"tags":{"include":[],"exclude":["1"]}}""", filters)
    }

    @Test
    fun aChoiceSetToNoneOfItsOptionsStaysSoUntilTheMemberPicksOne() {
        val filters = filters("""{"genre":{"type":"Picker","label":"Genre","value":"","options":$OPTIONS}}""")

        assertChosen("""{"genre":""}""", filters)

        filters.named<Filter.Select<*>>("Genre").state = 1

        assertChosen("""{"genre":"1"}""", filters)
    }

    @Test
    fun severalTextsAreWrittenInOneFieldWithCommasBetweenThem() {
        val filters = filters("""{"authors":{"type":"MultiText","label":"Authors","value":["Ann"]}}""")

        filters.named<Filter.Text>("Authors").state = "Ann,  Bo ,"

        assertChosen("""{"authors":["Ann","Bo"]}""", filters)
    }

    @Test
    fun aProgramWithoutFiltersHasNoneToShow() {
        assertEquals(emptyList<Filter<*>>(), filters("{}").toList())
    }
}
