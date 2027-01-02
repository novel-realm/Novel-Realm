package com.novelrealm.mobile.core.data.extension.lnreader.program

import com.dokar.quickjs.QuickJsException
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import java.util.concurrent.Executors
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val CONTEXTS = 8
private const val LOAD_FACTOR = 0.75f

/** The parser of pages goes deep into a page that nests its elements. */
private const val STACK_BYTES = 8L shl 20

/** One call at a time of [program], in a context of its own. */
internal class Lane(val program: PluginProgram) {
    val lock = Mutex()
}

/**
 * A thread and the contexts that live on it: a context never leaves the thread it was made on, and only the last used
 * stay. While a program waits for its site, the thread runs the others.
 */
internal class PluginWorker(
    name: String,
    private val patience: Duration,
    private val watcher: CoroutineDispatcher = Dispatchers.Default,
    private val newSession: (PluginProgram, CoroutineDispatcher) -> PluginSession,
) {
    private val dispatcher = Executors.newSingleThreadExecutor { job ->
        Thread(null, job, name, STACK_BYTES).apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }.asCoroutineDispatcher()

    private val scope = CoroutineScope(dispatcher + SupervisorJob())
    private val room = Semaphore(CONTEXTS)
    private val sessions = LinkedHashMap<Lane, PluginSession>(CONTEXTS, LOAD_FACTOR, true)

    /** Runs [call] in the first of [lanes] that is free. */
    suspend fun run(lanes: List<Lane>, call: PluginCall): PluginAnswer = withContext(dispatcher) {
        val lane = lanes.firstOrNull { !it.lock.isLocked } ?: lanes.last()

        lane.lock.withLock { room.withPermit { answer(lane, call) } }
    }

    /** Closes the contexts of [lanes], each once its call is over. */
    fun close(lanes: List<Lane>) = scope.launch {
        lanes.forEach { lane -> lane.lock.withLock { sessions.remove(lane)?.close() } }
    }

    private suspend fun answer(lane: Lane, call: PluginCall): PluginAnswer {
        val session = sessionOf(lane)
        var isSound = false

        try {
            val answer = watched(session) { session.run(call) }

            isSound = true

            return session.network.orRefusal(call, answer)
        } catch (error: ProgramException) {
            isSound = true

            throw session.network.reasonOf(error)
        } catch (error: QuickJsException) {
            throw ExtensionException(error.words(), error)
        } finally {
            if (!isSound) sessions.remove(lane)?.close()
        }
    }

    private fun sessionOf(lane: Lane): PluginSession = sessions.getOrPut(lane) {
        if (sessions.size >= CONTEXTS) {
            val oldest = sessions.entries.first { !it.value.round.isRunning }.key

            sessions.remove(oldest)?.close()
        }

        newSession(lane.program, dispatcher)
    }

    // A program may wait for its site as long as it takes. One that neither waits nor answers holds the thread.
    private suspend fun <T> watched(session: PluginSession, block: suspend () -> T): T = coroutineScope {
        val watch = launch(watcher) {
            while (session.round.busyTime() < patience) delay(1.seconds)

            session.interrupt()

            throw ExtensionException("The extension did not answer in time")
        }

        try {
            block()
        } finally {
            watch.cancel()
        }
    }
}

/** What an error says without the trace the engine writes after it, nor the name that every plain error has. */
private fun QuickJsException.words(): String =
    message.orEmpty().substringBefore("\n    at ").trim().removePrefix("Error: ")
