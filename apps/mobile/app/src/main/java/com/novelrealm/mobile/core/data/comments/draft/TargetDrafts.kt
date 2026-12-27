package com.novelrealm.mobile.core.data.comments.draft

import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState

internal data class WrittenComment(
    val text: String,
    val caret: Int,
    val gif: GifResponse?,
    val mentions: Map<Long, String>,
    val spoiler: Boolean = false,
    val error: UiText? = null,
)

internal class TargetDrafts<T : Any> {
    private val aside = mutableMapOf<T, WrittenComment>()

    fun keep(target: T, written: WrittenComment) {
        if (written.text.isNotBlank() || written.gif != null) aside[target] = written
    }

    fun resume(target: T): WrittenComment? = aside.remove(target)

    fun fail(target: T, error: UiText) {
        aside[target]?.let { aside[target] = it.copy(error = error) }
    }
}

internal fun DiscussionUiState.written(mentions: Map<Long, String>) =
    WrittenComment(draft, caret, attachedGif, mentions, spoiler, sendError)
