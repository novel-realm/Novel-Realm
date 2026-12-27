package com.novelrealm.mobile.core.ui.attachment.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.retain.RetainedEffect
import androidx.compose.runtime.retain.retain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/** Keep the snapshot and outstanding requests through rotation, releasing both when the drawer closes. */
@Composable
internal inline fun <reified T : Any> rememberDrawer(crossinline create: (CoroutineScope) -> T): T {
    val scope = retain { MainScope() }

    RetainedEffect(scope) { onRetire { scope.cancel() } }

    return retain { create(scope) }
}
