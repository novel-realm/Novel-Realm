package com.novelrealm.mobile.core.ui.sendto

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext

internal fun Context.launchShare(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Unit
    }
}

@Composable
internal fun ShareEffect(intent: Intent?, consumed: () -> Unit) {
    val context = LocalContext.current

    SideEffect(intent) {
        if (intent == null) return@SideEffect

        context.launchShare(intent)
        consumed()
    }
}
