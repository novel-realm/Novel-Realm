package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.extension.lnreader.engine.pluginJson
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginCall
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginProgram
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginRunner
import com.novelrealm.mobile.core.data.source.novel.NovelsPage

/**
 * The lists of novels of [program]. As in LNReader the pages go on until an empty one. A site that has a single one
 * often answers it again whatever the page asked for, and the list, which hides the novels it already shows, would
 * then ask for ever.
 */
internal class PluginLists(private val program: PluginProgram, private val runner: PluginRunner) {

    private class Listed(val call: PluginCall, val paths: List<String>)

    private var listed: Listed? = null

    suspend fun open(call: PluginCall): NovelsPage {
        val novels = pluginJson.decodeFromString<List<PluginNovel>>(runner.run(program, call).data)
        val paths = novels.map { it.path }
        val before = listed

        listed = Listed(call, paths)

        val isRepeated = before?.call == call.copy(page = call.page - 1) && before.paths == paths

        return NovelsPage(novels.map(PluginNovel::row).filter { it.title.isNotEmpty() },
            hasNextPage = paths.isNotEmpty() && !isRepeated)
    }
}
