package com.novelrealm.mobile.feature.settings.more

internal data class QueueSummary(val queued: Int = 0, val paused: Boolean = false)

internal data class MoreUiState(val downloadedOnly: Boolean, val privateReading: Boolean,
    val queue: QueueSummary = QueueSummary())
