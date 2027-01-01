package com.novelrealm.mobile.core.data.extension.lnreader.declared

import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.filter.FilterOption
import com.novelrealm.mobile.core.data.source.filter.OptionGroup
import com.novelrealm.mobile.core.data.source.filter.OptionSelect
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** A filter its program knows by its [key], and what the member set in it, as LNReader hands it back. */
private interface DeclaredFilter {
    val key: String

    fun chosen(): JsonElement
}

private class TextFilter(override val key: String, input: DeclaredInput) :
    Filter.Text(input.label, input.value.text()), DeclaredFilter {

    override fun chosen() = JsonPrimitive(state)
}

/** Several texts in one field, separated by commas. */
private class TextsFilter(override val key: String, input: DeclaredInput) :
    Filter.Text(input.label, input.value.texts().joinToString(", ")), DeclaredFilter {

    override fun chosen() = arrayOf(state.split(',').map(String::trim).filter(String::isNotEmpty))
}

private class SwitchFilter(override val key: String, input: DeclaredInput) :
    Filter.CheckBox(input.label, (input.value as? JsonPrimitive)?.booleanOrNull == true), DeclaredFilter {

    override fun chosen() = JsonPrimitive(state)
}

private class PickerFilter(override val key: String, input: DeclaredInput) :
    OptionSelect(input.label, choicesOf(input), indexOf(input)), DeclaredFilter {

    override fun chosen() = JsonPrimitive(selectedValue())
}

private class BoxesFilter(override val key: String, input: DeclaredInput) :
    OptionGroup(input.label, optionsOf(input)), DeclaredFilter {

    init {
        val ticked = input.value.texts()

        state.forEach { it.state = it.value in ticked }
    }

    override fun chosen() = arrayOf(checkedValues())
}

private class ThreeStateOption(option: FilterOption, input: JsonObject?) : Filter.TriState(option.label) {
    val value = option.value

    init {
        state = when (value) {
            in input?.get(INCLUDE).texts() -> STATE_INCLUDE
            in input?.get(EXCLUDE).texts() -> STATE_EXCLUDE
            else -> STATE_IGNORE
        }
    }
}

private class ExcludableBoxesFilter(override val key: String, input: DeclaredInput) :
    Filter.Group<ThreeStateOption>(input.label,
        optionsOf(input).map { ThreeStateOption(it, input.value as? JsonObject) }), DeclaredFilter {

    override fun chosen() = JsonObject(mapOf(
        INCLUDE to arrayOf(state.filter { it.isIncluded() }.map { it.value }),
        EXCLUDE to arrayOf(state.filter { it.isExcluded() }.map { it.value }),
    ))
}

private const val INCLUDE = "include"
private const val EXCLUDE = "exclude"

/** The filters a program declares, which only its popular novels take: a search by words ignores them. */
internal fun filterListOf(declared: Map<String, DeclaredInput>): FilterList {
    val filters = declared.mapNotNull { (key, input) -> filterOf(key, input) }

    return if (filters.isEmpty()) FilterList()
    else FilterList(listOf(Filter.Header(FilterLabel.QUERY_IGNORES_FILTERS.key)) + filters)
}

/** What the member set in [filters], by the key of each. */
internal fun chosenOf(filters: FilterList): JsonObject =
    JsonObject(filters.filterIsInstance<DeclaredFilter>().associate { it.key to it.chosen() })

private fun filterOf(key: String, input: DeclaredInput): Filter<*>? = when (input.type) {
    "Text" -> TextFilter(key, input)
    "MultiText" -> TextsFilter(key, input)
    "Switch" -> SwitchFilter(key, input)
    "Picker" -> PickerFilter(key, input)
    "Checkbox" -> BoxesFilter(key, input)
    "XCheckbox" -> ExcludableBoxesFilter(key, input)
    else -> null
}

private fun optionsOf(input: DeclaredInput) = input.options.map { FilterOption(it.label, it.value) }

/** A value that is none of the options, as for no genre at all, comes before them: the first would be sent in its place. */
private fun choicesOf(input: DeclaredInput): List<FilterOption> {
    val options = optionsOf(input)
    val own = input.value.text()

    return if (options.any { it.value == own }) options else listOf(FilterOption(FilterLabel.ANY.key, own)) + options
}

private fun indexOf(input: DeclaredInput) =
    input.options.indexOfFirst { it.value == input.value.text() }.coerceAtLeast(0)

private fun arrayOf(values: List<String>) = JsonArray(values.map(::JsonPrimitive))
