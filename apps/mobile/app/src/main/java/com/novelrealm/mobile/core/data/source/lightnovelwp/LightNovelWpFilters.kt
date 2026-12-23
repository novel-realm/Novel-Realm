package com.novelrealm.mobile.core.data.source.lightnovelwp

import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.filter.FilterOption
import com.novelrealm.mobile.core.data.source.filter.OptionGroup
import com.novelrealm.mobile.core.data.source.filter.OptionSelect
import com.novelrealm.mobile.core.data.source.filter.ThemeFilterOptions
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import org.jsoup.nodes.Document

private const val GENRE_INPUT = "genre[]"
private const val TYPE_INPUT = "type[]"

private val filterJson = Json { ignoreUnknownKeys = true }

/** The genres and types of a site, read from the filter form of its series page. */
@Serializable
data class LightNovelWpFilterData(
    val genres: List<FilterOption> = emptyList(),
    val types: List<FilterOption> = emptyList(),
)

internal class SortFilter(options: List<FilterOption>) : OptionSelect(FilterLabel.SORT.key, options)

internal class StatusFilter(options: List<FilterOption>) : OptionSelect(FilterLabel.STATUS.key, options)

internal class TypeList(options: List<FilterOption>) : OptionGroup(FilterLabel.TYPE.key, options)

internal class GenreList(options: List<FilterOption>) : OptionGroup(FilterLabel.GENRES.key, options)

/**
 * The filters of the series page, which a search by words does not take: the order and the status, then the types and
 * genres once fetched.
 */
internal fun lightNovelWpFilters(options: ThemeFilterOptions, data: LightNovelWpFilterData): FilterList =
    FilterList(
        listOfNotNull(
            Filter.Header(FilterLabel.QUERY_IGNORES_FILTERS.key),
            SortFilter(options.orderBy),
            StatusFilter(options.status),
            data.types.takeIf { it.isNotEmpty() }?.let(::TypeList),
            data.genres.takeIf { it.isNotEmpty() }?.let(::GenreList),
        ),
    )

/** Adds [filters] to the query of the series page, `order`, `status`, `type[]` and `genre[]`. */
internal fun HttpUrl.Builder.addLightNovelWpFilters(filters: FilterList): HttpUrl.Builder = apply {
    filters.flatMap(::parametersOf).forEach { (name, value) -> addQueryParameter(name, value) }
}

private fun parametersOf(filter: Filter<*>): List<Pair<String, String>> = when (filter) {
    is SortFilter -> listOf("order" to filter.selectedValue())
    is StatusFilter -> listOf("status" to filter.selectedValue())
    is TypeList -> filter.checkedValues().map { TYPE_INPUT to it }
    is GenreList -> filter.checkedValues().map { GENRE_INPUT to it }
    else -> emptyList()
}.filter { (_, value) -> value.isNotEmpty() }

/**
 * The genres and types of the filter form of [document], each with the label the site gives it: the labels are read
 * once, by the id they are for, as keiyoushi's MangaThemesia reads its genres in one pass of the form.
 */
internal fun filterDataOf(document: Document): LightNovelWpFilterData {
    val labels = document.select("label[for]")
        .distinctBy { it.attr("for") }
        .associate { it.attr("for") to it.text().trim() }

    return LightNovelWpFilterData(
        genres = optionsOf(document, GENRE_INPUT, labels),
        types = optionsOf(document, TYPE_INPUT, labels),
    )
}

/** The filter data kept; an [IllegalArgumentException] when it is not. */
internal fun filterData(data: JsonElement?): LightNovelWpFilterData =
    data?.let { filterJson.decodeFromJsonElement(LightNovelWpFilterData.serializer(), it) } ?: LightNovelWpFilterData()

internal fun LightNovelWpFilterData.toJson(): JsonElement =
    filterJson.encodeToJsonElement(LightNovelWpFilterData.serializer(), this)

private fun optionsOf(document: Document, input: String, labels: Map<String, String>): List<FilterOption> =
    document.select("input[name='$input']").mapNotNull { box ->
        val label = box.id().takeIf(String::isNotBlank)?.let(labels::get) ?: box.parent()?.text()?.trim().orEmpty()

        if (box.`val`().isBlank() || label.isBlank()) null else FilterOption(label, box.`val`())
    }.distinctBy(FilterOption::value)
