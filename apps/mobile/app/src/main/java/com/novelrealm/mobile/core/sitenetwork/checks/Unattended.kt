package com.novelrealm.mobile.core.sitenetwork.checks

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Marks the coroutine of what the app does by itself, which the member is not waiting for: the next chapter, the
 * update of the library, the downloads. [SiteChecks] never shows them a page for it.
 */
data object Unattended : AbstractCoroutineContextElement(Key), CoroutineContext.Element {
    object Key : CoroutineContext.Key<Unattended>
}
