package com.novelrealm.mobile.core.data.extension.lnreader.declared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
internal data class DeclaredOption(val label: String = "", val value: String = "")

/** A filter or a setting as its program declares it; a setting without a [type] is a text. */
@Serializable
internal data class DeclaredInput(
    val type: String = "Text",
    val label: String = "",
    val value: JsonElement = JsonNull,
    val options: List<DeclaredOption> = emptyList(),
)

/** The text of a declared or stored value, empty when it is none. */
internal fun JsonElement?.text(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()

/** The texts of a declared or stored list. */
internal fun JsonElement?.texts(): List<String> = (this as? JsonArray)?.map { it.text() }.orEmpty()
