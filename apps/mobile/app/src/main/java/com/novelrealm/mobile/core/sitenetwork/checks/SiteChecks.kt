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
    private val passedBy = ConcurrentHashMap<String, CheckStep>()

    /** Whether [check] was passed: the caller then sends its request again, once. */
    suspend fun pass(check: SiteCheck): Boolean {
        val mayAsk = currentCoroutineContext()[Unattended.Key] == null

        return withMember.underWay(check)?.await() ?: (alone.pass(check) || mayAsk && withMember.pass(check))
    }

    /** To call when the request sent again met [check] once more. */
    fun didNotHelp(check: SiteCheck) {
        passedBy[check.url.host]?.didNotHelp(check)
    }

    private inner class Round(private val steps: List<CheckStep>) {
        private val running = ConcurrentHashMap<String, Deferred<Boolean>>()

        fun underWay(check: SiteCheck): Deferred<Boolean>? = running[check.url.host]?.takeUnless { it.isCompleted }

        suspend fun pass(check: SiteCheck): Boolean = checkNotNull(running.compute(check.url.host) { _, current ->
            current?.takeUnless { it.isCompleted } ?: scope.async(start = CoroutineStart.LAZY) { tried(check) }
        }).await()

        private suspend fun tried(check: SiteCheck): Boolean {
            val step = steps.firstOrNull { it.pass(check) } ?: return false

            passedBy[check.url.host] = step

            return true
        }
    }
}
