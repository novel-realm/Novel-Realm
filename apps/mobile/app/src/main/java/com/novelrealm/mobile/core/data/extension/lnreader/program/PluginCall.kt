package com.novelrealm.mobile.core.data.extension.lnreader.program

import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginStorage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The program of an extension: the [name] it runs under, what it keeps, and its [code], read when it first starts. */
internal class PluginProgram(val name: String, val storage: PluginStorage, val code: () -> String) {

    /** Made by the one worker that runs the program, and shared by its contexts. */
    var compiled: CompiledPlugin? = null
}

/** One of the functions `calls.js` runs, with the filters the member chose, null for those of the program. */
internal data class PluginCall(
    val operation: String,
    val path: String = "",
    val page: Int = 1,
    val filters: JsonObject? = null,
) {
    fun expression() = "__run(${JsonPrimitive(operation)}, ${JsonPrimitive(path)}, $page, ${filters ?: "null"})"
}

/** What a call answers, a text or JSON, and whether there is nothing in it. */
internal class PluginAnswer(val data: String, val isEmpty: Boolean)

/**
 * An error the program ended on: its context is still sound, and keeps what it learnt. The engine [raised] it, as on
 * a page that lacks what the program looks for, or else its author wrote it.
 */
internal class ProgramException(message: String, val raised: Boolean) : Exception(message)
