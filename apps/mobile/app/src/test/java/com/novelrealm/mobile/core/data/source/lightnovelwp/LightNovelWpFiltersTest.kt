package com.novelrealm.mobile.core.data.source.lightnovelwp

import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterOption
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.themeSettingsOf
import com.novelrealm.mobile.core.data.source.themedSite
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

private val OPTIONS = themeSettingsOf(themedSite("lightnovelwp", "https://lnwp.test")).filters

private val DATA = LightNovelWpFilterData(
    genres = listOf(
        FilterOption("Action", "action"),
        FilterOption("Slice of Life", "slice-of-life"),
        FilterOption("Drama", "drama"),
    ),
    types = listOf(FilterOption("Web Novel", "web-novel"), FilterOption("Light Novel", "light-novel")),
)

class LightNovelWpFiltersTest {

    @Test
    fun theGenresAndTypesAreReadFromTheFilterFormWithTheirLabels() {
        val data = filterDataOf(Jsoup.parse(recorded("lightnovelwp/series.html"), "https://lnwp.test/series/"))

        assertEquals(DATA, data)
    }

    @Test
    fun theFiltersAreTheOrderTheStatusTheTypesAndTheGenresWhichASearchByWordsIgnores() {
        val names = lightNovelWpFilters(OPTIONS, DATA).map { it.name }

        val labels = listOf(FilterLabel.QUERY_IGNORES_FILTERS, FilterLabel.SORT, FilterLabel.STATUS, FilterLabel.TYPE,
            FilterLabel.GENRES)

        assertEquals(labels.map { it.key }, names)
        assertEquals(3, lightNovelWpFilters(OPTIONS, LightNovelWpFilterData()).size)
    }

    @Test
    fun theFiltersChosenAreTheQueryOfTheSeriesPage() {
        val filters = lightNovelWpFilters(OPTIONS, DATA)

        filters.filterIsInstance<SortFilter>().single().state = 1
        filters.filterIsInstance<StatusFilter>().single().state = 2
        filters.filterIsInstance<TypeList>().single().state[0].state = true
        filters.filterIsInstance<GenreList>().single().state.drop(1).forEach { it.state = true }

        val url = "https://lnwp.test/series/".toHttpUrl().newBuilder().addLightNovelWpFilters(filters).build()

        assertEquals("title", url.queryParameter("order"))
        assertEquals("hiatus", url.queryParameter("status"))
        assertEquals(listOf("web-novel"), url.queryParameterValues("type[]"))
        assertEquals(listOf("slice-of-life", "drama"), url.queryParameterValues("genre[]"))
    }

    @Test
    fun theFiltersLeftAloneAddNothing() {
        val url = "https://lnwp.test/series/".toHttpUrl().newBuilder()
            .addLightNovelWpFilters(lightNovelWpFilters(OPTIONS, DATA))
            .build()

        assertEquals(null, url.query)
    }

    @Test
    fun theDataKeptReadsBack() {
        assertEquals(DATA, filterData(DATA.toJson()))
        assertEquals(LightNovelWpFilterData(), filterData(null))
    }
}
