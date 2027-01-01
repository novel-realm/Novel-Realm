package com.novelrealm.mobile.core.data.extension.lnreader.program

import com.dokar.quickjs.QuickJs
import java.util.concurrent.ConcurrentHashMap

private val HOST = listOf("host/web.js", "host/address.js", "host/fetch.js", "host/modules.js", "host/calls.js")

/** The libraries, each loaded only for a program that says one of its words. */
private val LIBRARIES = mapOf(
    "libraries/cheerio.js" to listOf("cheerio", "htmlparser2"),
    "libraries/long-pages.js" to listOf("cheerio"),
    "libraries/dayjs.js" to listOf("dayjs"),
    "libraries/dayjs-localized-format.js" to listOf("dayjs"),
    "libraries/protobuf.js" to listOf("fetchProto", "protobufjs"),
)

/** A program ready to run, and the scripts of the app it runs after. */
internal class CompiledPlugin(val bytes: ByteArray, val scripts: List<String>)

/** The scripts of the app that make LNReader around a program, given by [read] and compiled once each. */
internal class PluginLibraries(private val read: (String) -> String) {

    private val compiled = ConcurrentHashMap<String, ByteArray>()

    fun script(js: QuickJs, name: String): ByteArray =
        compiled.computeIfAbsent(name) { js.compile(read(it), it, asModule = false) }

    fun compile(js: QuickJs, code: String): CompiledPlugin {
        val asked = LIBRARIES.filterValues { words -> words.any(code::contains) }.keys

        return CompiledPlugin(js.compile(wrapped(code), "index.js", asModule = false), HOST + asked)
    }
}

/** The program as LNReader calls it, src/plugins/pluginManager.ts; it ends on the address of its site. */
private fun wrapped(code: String) = """
    globalThis.sourcePlugin = (function (require, module) {
    const exports = module.exports = {};
    $code
    ;return exports.default;
    })(__require, {});
    String(globalThis.sourcePlugin?.site ?? '');
"""
