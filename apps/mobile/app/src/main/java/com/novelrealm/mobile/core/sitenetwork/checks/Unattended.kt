package com.novelrealm.mobile.core.sitenetwork.checks

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * The member is not waiting for this particular site. Searches across sources and background work can use the
 * hidden check but cannot open a page. An explicit visit to one source can still join the same hidden attempt.
 */
data object Unattended : AbstractCoroutineContextElement(Key), CoroutineContext.Element {
    object Key : CoroutineContext.Key<Unattended>
}
