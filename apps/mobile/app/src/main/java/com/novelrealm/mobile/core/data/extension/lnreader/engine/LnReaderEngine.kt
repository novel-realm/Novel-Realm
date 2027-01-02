package com.novelrealm.mobile.core.data.extension.lnreader.engine

import com.novelrealm.mobile.core.data.extension.engine.ExtensionEngine
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.engine.ExtensionPlace
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginHost
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginStorage
import com.novelrealm.mobile.core.data.extension.lnreader.listing.pluginOffers
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginCall
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginProgram
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginRunner
import com.novelrealm.mobile.core.data.extension.lnreader.source.PluginSource
import com.novelrealm.mobile.core.data.extension.lnreader.source.SetPluginSource
import com.novelrealm.mobile.core.data.source.online.HttpSource
import java.util.concurrent.ConcurrentHashMap
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Runs the extensions of LNReader as LNReader 2.1.5 does, each in contexts of its own: the JavaScript of the extension,
 * the libraries and the modules it asks for, read with [script] from the files of the app, and the sites of [host].
 */
internal class LnReaderEngine(script: (String) -> String, private val host: PluginHost) : ExtensionEngine {

    private val runner = PluginRunner(script, host)
    private val installed = ConcurrentHashMap<String, PluginProgram>()

    override val format = "lnreader"

    override fun read(list: String): List<ExtensionOffer>? = pluginOffers(list)

    override suspend fun open(offer: ExtensionOffer, code: String): String {
        val program = PluginProgram(offer.id, PluginStorage()) { code }

        val facts = try {
            // The worker times startup too. A second clock would charge the program for the member's check.
            PluginFacts.of(runner.run(program, PluginCall("facts")).data)
        } finally {
            runner.close(program)
        }

        if (facts.id != offer.id) throw ExtensionException("The file is the extension ${facts.id}, not ${offer.id}")

        return facts.copy(site = facts.site?.takeIf { it.toHttpUrlOrNull() != null }).text()
    }

    override fun sources(place: ExtensionPlace): List<HttpSource> {
        if (!place.code.isFile) throw ExtensionException("The file of the extension is missing")

        val facts = PluginFacts.of(place.facts)
        val program = PluginProgram(place.name, PluginStorage(place.folder)) { place.code.readText() }
        val source = if (facts.settings.isEmpty()) PluginSource(place.offer, facts, program, runner, host.client)
        else SetPluginSource(place.offer, facts, program, runner, host.client)

        installed[place.name] = program

        return listOf(source)
    }

    override fun release(name: String) {
        val program = installed.remove(name) ?: return

        program.storage.detach()
        runner.close(program)
    }
}
