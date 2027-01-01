package com.novelrealm.mobile.core.data.extension.lnreader.program

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.binding.function
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginHost
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginNetwork
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginRound
import com.novelrealm.mobile.core.data.extension.lnreader.host.bindCipher
import com.novelrealm.mobile.core.data.extension.lnreader.host.bindText
import com.novelrealm.mobile.core.data.extension.lnreader.longpage.bindLongPages
import kotlinx.coroutines.CoroutineDispatcher

private const val STACK = 2L shl 20
private const val MEMORY = 256L shl 20

/** One context of the engine, where a program starts at the first call and keeps what it learns until it is closed. */
internal class PluginSession(
    private val program: PluginProgram,
    private val libraries: PluginLibraries,
    host: PluginHost,
    dispatcher: CoroutineDispatcher,
) {
    val round = PluginRound()
    val network = PluginNetwork(host, round)

    private val js = QuickJs.create(dispatcher)
    private var started = false
    private var answer: Result<PluginAnswer>? = null

    fun interrupt() = js.interruptEvaluation()

    fun close() = js.close()

    suspend fun run(call: PluginCall): PluginAnswer = round.during {
        answer = null
        network.begin()

        try {
            if (!started) start()

            evaluate(call)
        } finally {
            program.storage.save()
        }
    }

    private suspend fun evaluate(call: PluginCall): PluginAnswer {
        try {
            js.evaluate<Any?>(call.expression(), asModule = false)
        } catch (late: QuickJsException) {
            // What a program does after its answer no longer counts.
            if (answer == null) throw late
        }

        val given = answer ?: throw ExtensionException("The extension ended without an answer")

        return given.getOrThrow()
    }

    private suspend fun start() {
        js.memoryLimit = MEMORY
        js.maxStackSize = STACK

        js.bindText()
        js.bindCipher()
        js.bindLongPages()
        program.storage.bind(js)
        round.bind(js)
        network.bind(js)
        bindAnswers()

        val plugin = program.compiled ?: libraries.compile(js, program.code()).also { program.compiled = it }

        plugin.scripts.forEach { js.evaluate<Any?>(libraries.script(js, it)) }
        program.storage.site = js.evaluate<Any?>(plugin.bytes) as? String
        started = true
    }

    // What the program still waits for ends with its answer: a race it lost, the timer of a request that came back.
    private fun bindAnswers() {
        js.function("__answer") { (data, isEmpty) ->
            answer = Result.success(PluginAnswer(data.toString(), isEmpty == true))
            round.end()
        }

        js.function("__failed") { (message, raised) ->
            answer = Result.failure(ProgramException(message.toString(), raised == true))
            round.end()
        }
    }
}
