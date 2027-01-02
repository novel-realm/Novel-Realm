package com.novelrealm.mobile.core.sitenetwork.checks

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext

/** One way to get past the check of a site. */
interface CheckStep {

    /** Whether the member takes part in it, by a page shown to them. */
    val needsMember: Boolean get() = false

    /** Whether [check] was passed, so that the request that met it can leave again. */
    suspend fun pass(check: SiteCheck): Boolean

    /** The request met [check] again after this step said it was passed: the site refuses the app itself. */
    fun didNotHelp(check: SiteCheck) = Unit
}

/**
 * What every engine of the extensions asks when a site answers with a check in place of a page. The [steps] are tried
 * in their order, those that need the member last, until one passes it, in [scope]. What is [Unattended] stops before
 * the member is asked: the check waits for them to open something of that site. A host has one check at a time: the
 * calls that meet it meanwhile wait for the same answer.
 */
class SiteChecks(steps: List<CheckStep>, private val scope: CoroutineScope) {

    private val alone = Round(steps.filterNot { it.needsMember })
    private val withMember = Round(steps.filter { it.needsMember })

    /**
     * The attempts belong to the request, even when several requests wait for the same check. A site may still
     * refuse one page after accepting another, or ask again just after the hidden browser reported success.
     */
    inner class Attempt {
        private var passed: CheckStep? = null

        /** Whether to send the same request again. Only the step that led to a refused replay is told about it. */
        suspend fun pass(check: SiteCheck): Boolean {
            val previous = passed

            previous?.didNotHelp(check)

            if (previous?.needsMember == true) return false

            val showing = withMember.underWay(check)
            val mayAsk = currentCoroutineContext()[Unattended.Key] == null

            passed = if (showing != null) {
                showing.await()
            } else {
                val hidden = if (previous == null) alone.pass(check) else null

                hidden ?: if (mayAsk) withMember.pass(check) else null
            }

            return passed != null
        }
    }

    private inner class Round(private val steps: List<CheckStep>) {
        private val running = ConcurrentHashMap<String, Deferred<CheckStep?>>()

        fun underWay(check: SiteCheck): Deferred<CheckStep?>? =
            running[check.url.host]?.takeUnless { it.isCompleted }

        suspend fun pass(check: SiteCheck): CheckStep? {
            if (steps.isEmpty()) return null

            val host = check.url.host
            val task = checkNotNull(running.compute(host) { _, current ->
                current?.takeUnless { it.isCompleted } ?: scope.async(start = CoroutineStart.LAZY) {
                    steps.firstOrNull { it.pass(check) }
                }
            })

            task.invokeOnCompletion { running.remove(host, task) }

            return task.await()
        }
    }
}
