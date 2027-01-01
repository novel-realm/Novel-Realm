package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val OVER = "The program already answered"

/** One call of a program at a time, and all it waits for meanwhile, dropped when it answers. */
internal class PluginRound {

    private val timers = HashMap<String, CompletableDeferred<Unit>>()

    /** That of the call, which tells what the app does by itself from what the member waits for. */
    @Volatile
    private var context: CoroutineContext? = null

    @Volatile
    private var waits = 0

    @Volatile
    private var moved = System.nanoTime()

    val isRunning: Boolean get() = context != null

    /** Only the site and its check stop the clock. A program can keep starting timers forever. */
    fun busyTime(): Duration =
        if (!isRunning || waits > 0) Duration.ZERO else (System.nanoTime() - moved).nanoseconds

    suspend fun <T> during(block: suspend () -> T): T {
        val call = currentCoroutineContext()
        val round = call + Job(call.job)

        moved = System.nanoTime()
        context = round

        try {
            return block()
        } finally {
            round.cancel()
            context = null
        }
    }

    fun end() {
        context?.cancel()
    }

    /** The time spent waiting for the site belongs to neither the program nor its timers. */
    suspend fun <T> waitFor(block: suspend () -> T): T {
        waits++

        try {
            return whileRunning(block)
        } finally {
            moved = System.nanoTime()
            waits--
        }
    }

    private suspend fun <T> whileRunning(block: suspend () -> T): T {
        val round = context?.takeIf { it.isActive } ?: throw IOException(OVER)

        try {
            return withContext(round) { block() }
        } catch (stop: CancellationException) {
            currentCoroutineContext().ensureActive()

            throw IOException(OVER, stop)
        }
    }

    fun bind(js: QuickJs) {
        js.asyncFunction("__delay") { (id, wait) -> isDue(id.toString(), wait.toString().toDouble().milliseconds) }
        js.function("__cancel") { args -> timers.remove(args.first().toString())?.complete(Unit) }
    }

    /** Waits for the timer [id] of the program: whether its time came, rather than its end. */
    private suspend fun isDue(id: String, wait: Duration): Boolean {
        val timer = CompletableDeferred<Unit>()

        timers[id] = timer

        return try {
            whileRunning { withTimeoutOrNull(wait) { timer.await() } == null }
        } catch (_: IOException) {
            false
        } finally {
            timers.remove(id)
        }
    }
}
