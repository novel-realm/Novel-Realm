package com.novelrealm.mobile.feature.profile.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabReading
import com.novelrealm.mobile.feature.profile.pager.ProfileTabRefresh

/**
 * Follows the requests of the profile to a tab: back to its first item, and its content read again. [reading] goes
 * back to the profile, whose pull indicator turns until the tab's first page has arrived too, and whose banner says
 * why it did not.
 */
@Composable
internal fun TabSignals(args: ProfileTabArgs, scrollToTop: suspend () -> Unit, refresh: (ProfileTabRefresh) -> Unit,
    reading: ProfileTabReading) {
    val top by rememberUpdatedState(scrollToTop)
    val reload by rememberUpdatedState(refresh)

    LaunchedEffect(args.scrollToTop) { args.scrollToTop.collect { top() } }
    LaunchedEffect(args.refreshRequests) { args.refreshRequests.collect { reload(it) } }
    DisposableEffect(args.onReading, reading) {
        args.onReading(reading)

        onDispose { args.onReading(ProfileTabReading()) }
    }
}
