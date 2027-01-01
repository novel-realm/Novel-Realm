package com.novelrealm.mobile.core.data.extension.lnreader.program

import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginHost
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val WORKERS = 4

/** Two calls of a program run side by side: a chapter opens while a long list loads. */
private const val LANES = 2

/** Runs the programs of the extensions, each on the worker it was given, with the scripts of the app [read] gives. */
internal class PluginRunner(read: (String) -> String, host: PluginHost, patience: Duration = 30.seconds) {

    private val libraries = PluginLibraries(read)
    private val next = AtomicInteger()
    private val seats = ConcurrentHashMap<PluginProgram, Seat>()

    private val workers = List(WORKERS) { index ->
        PluginWorker("LNReader-$index", patience) { program, dispatcher ->
            PluginSession(program, libraries, host, dispatcher)
        }
    }

    private class Seat(val worker: PluginWorker, val lanes: List<Lane>)

    /**
     * The answer of [program] to [call].
     *
     * @throws java.io.IOException when the site is out of reach, refuses, or asks for a check nobody passed
     * @throws com.novelrealm.mobile.core.data.extension.engine.ExtensionException with what the program says is wrong
     */
    suspend fun run(program: PluginProgram, call: PluginCall): PluginAnswer {
        val seat = seats.computeIfAbsent(program) {
            Seat(workers[next.getAndIncrement() % WORKERS], List(LANES) { Lane(program) })
        }

        return seat.worker.run(seat.lanes, call)
    }

    /** Closes what runs of [program], which starts again at its next call. */
    fun close(program: PluginProgram) {
        seats.remove(program)?.let { it.worker.close(it.lanes) }
    }

    /** Closes what runs under [name]. */
    fun release(name: String) = seats.keys.filter { it.name == name }.forEach(::close)
}
