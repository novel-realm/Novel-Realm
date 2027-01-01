package com.novelrealm.mobile.core.sitenetwork.checks

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/** One way to get past the check of a site. */
interface CheckStep {

    /** Whether [check] was passed, so that the request that met it can leave again. */
    suspend fun pass(check: SiteCheck): Boolean

    /** The request met [check] again after a step said it was passed: the site refuses the app itself. */
    fun didNotHelp(check: SiteCheck) = Unit
}

/**
 * What every engine of the extensions asks when a site answers with a check in place of a page. The [steps] are tried
 * in their order until one passes it, in [scope]. A host has one check at a time: the calls that meet it meanwhile
 * wait for the same answer.
 */
class SiteChecks(private val steps: List<CheckStep>, private val scope: CoroutineScope) {

    private val running = ConcurrentHashMap<String, Deferred<Boolean>>()

    /** Whether [check] was passed: the caller then sends its request again, once. */
    suspend fun pass(check: SiteCheck): Boolean = checkNotNull(running.compute(check.url.host) { _, current ->
        current?.takeUnless { it.isCompleted }
            ?: scope.async(start = CoroutineStart.LAZY) { steps.any { it.pass(check) } }
    }).await()

    /** To call when the request sent again met [check] once more. */
    fun didNotHelp(check: SiteCheck) = steps.forEach { it.didNotHelp(check) }
}
