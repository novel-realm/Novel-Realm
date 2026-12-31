package com.novelrealm.mobile.core.designsystem.field

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * A delayed echo from the ViewModel must preserve newer keystrokes and the caret. An external draft moves the caret to
 * its end.
 */
@Stable
class DraftFieldState(initial: String, caret: Int = initial.length) {

    var value by mutableStateOf(TextFieldValue(initial, TextRange(caret.coerceIn(0, initial.length))))
        private set

    private val sent = ArrayDeque<String>()
    private var followed = initial

    fun sync(draft: String, caret: Int = draft.length) {
        // The field is redrawn at each keystroke, before the ViewModel answered the last ones.
        if (draft == followed && sent.isNotEmpty()) return

        val echo = sent.indexOf(draft)

        followed = draft

        when {
            draft == value.text -> sent.clear()
            echo >= 0 -> repeat(echo + 1) { sent.removeFirst() }
            else -> {
                sent.clear()
                value = TextFieldValue(draft, TextRange(caret.coerceIn(0, draft.length)))
            }
        }
    }

    fun edit(edited: TextFieldValue): String? {
        val changed = edited.text != value.text
        value = edited

        if (!changed) return null

        sent.addLast(edited.text)

        return edited.text
    }
}

@Composable
fun rememberDraftFieldState(draft: String, caret: Int = draft.length): DraftFieldState {
    val field = remember { DraftFieldState(draft, caret) }

    SideEffect { field.sync(draft, caret) }

    return field
}

/** What was typed, or [before] once it is longer than [limit]. */
fun TextFieldValue.within(limit: Int, before: TextFieldValue): TextFieldValue =
    if (text.length <= limit || text.length < before.text.length) this else before
