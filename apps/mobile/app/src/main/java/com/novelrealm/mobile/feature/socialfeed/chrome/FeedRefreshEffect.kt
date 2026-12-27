package com.novelrealm.mobile.feature.socialfeed.chrome

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.ui.lifecycle.PollEffect

@Composable
internal fun FeedRefreshEffect(onResume: (() -> Unit)? = null, poll: () -> Unit) {
    PollEffect(onResume = { returning ->
        if (onResume != null) onResume() else if (returning) poll()
    }, poll = poll)
}
