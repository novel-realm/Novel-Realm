package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.designsystem.text.UiText

/** A comment being written, as its composer holds it. */
internal data class WrittenComment(
    val text: String,
    val caret: Int,
    val gif: GifResponse?,
    val mentions: Map<Long, String>,
    val spoiler: Boolean = false,
    val error: UiText? = null,
)

/**
 * The comments put aside while another one is written, each under the [T] it goes to: what is written to one person
 * never becomes an answer to another, nor a new comment. The chapter and its passages share this rule.
 */
internal class TargetDrafts<T : Any> {
    private val aside = mutableMapOf<T, WrittenComment>()

    fun keep(target: T, written: WrittenComment) {
        if (written.text.isNotBlank() || written.gif != null) aside[target] = written
    }

    fun resume(target: T): WrittenComment? = aside.remove(target)

    /** Says [error] on the comment for [target], once its composer shows again. */
    fun fail(target: T, error: UiText) {
        aside[target]?.let { aside[target] = it.copy(error = error) }
    }
}
