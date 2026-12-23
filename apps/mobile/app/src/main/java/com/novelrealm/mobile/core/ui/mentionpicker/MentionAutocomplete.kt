package com.novelrealm.mobile.core.ui.mentionpicker

import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.mention.MentionToken
import com.novelrealm.mobile.core.ui.mention.activeMentionToken
import com.novelrealm.mobile.core.ui.mention.findMentionSpans
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val MENTION_SEARCH_DEBOUNCE_MILLIS = 120L

private const val MAX_KEPT_ANSWERS = 24

/**
 * Suggests whom the `@` at the caret may mention, in the [place] where the text is written, and remembers whom the
 * writer picked. While [suggestions] answers, the people [known] to the phone stand in for it, else the last ones
 * shown.
 */
internal class MentionAutocomplete<P : Any>(
    private val suggestions: suspend (P, String) -> ApiResult<List<MentionSuggestionResponse>>,
    private val scope: CoroutineScope,
    private val place: () -> P?,
    private val known: (P, String) -> List<MentionSuggestionResponse> = { _, _ -> emptyList() },
    private val onState: (MentionSuggestionsUiState) -> Unit,
) {
    var pickedMentions: Map<Long, String> = emptyMap()
        private set
    private var searchJob: Job? = null
    private var shown = MentionSuggestionsUiState.Closed
    private var dismissedAt: Int? = null
    private val answers = LinkedHashMap<Pair<P, String>, List<MentionSuggestionResponse>>()

    fun restore(picked: Map<Long, String>) {
        forget()
        pickedMentions = picked
    }

    fun remember(userId: Long, pseudo: String) {
        pickedMentions = pickedMentions + (userId to pseudo)
    }

    fun forget() {
        pickedMentions = emptyMap()
        answers.clear()
        dismissedAt = null
        cancelSearch()
    }

    fun cancelSearch() {
        searchJob?.cancel()
        shown = MentionSuggestionsUiState.Closed
    }

    fun dismiss(draft: String, caret: Int = draft.length) {
        dismissedAt = activeMentionToken(draft, caret)?.start
        close()
    }

    /** The users picked whose `@pseudo` is still in [body]; the server checks them again. */
    fun mentionedUserIds(body: String): List<Long> {
        val matched = findMentionSpans(body, pickedMentions).mapTo(mutableSetOf()) { it.userId }

        return pickedMentions.keys.filter { it in matched }
    }

    fun suggest(draft: String, caret: Int = draft.length) {
        val token = activeMentionToken(draft, caret)
        val at = place()

        if (token?.start != dismissedAt) dismissedAt = null

        when {
            token == null || at == null || token.start == dismissedAt -> close()
            token.query.any { it.isWhitespace() || it in ",;:!?()[]{}" } -> narrowOnly(token)
            else -> search(at, token)
        }
    }

    /** Pseudos can contain spaces. After a space, narrow the current suggestions locally. */
    private fun narrowOnly(token: MentionToken) {
        val narrowed = if (token.query.isBlank()) emptyList() else narrowSuggestions(shown.suggestions, token.query)

        searchJob?.cancel()

        if (narrowed.isEmpty()) close() else show(MentionSuggestionsUiState(token.query, narrowed))
    }

    private fun search(at: P, token: MentionToken) {
        val answered = answers[at to token.query]

        searchJob?.cancel()

        if (answered != null) {
            show(MentionSuggestionsUiState(token.query, answered))

            return
        }

        val standIns = known(at, token.query).ifEmpty { narrowSuggestions(shown.suggestions, token.query) }

        show(MentionSuggestionsUiState(token.query, standIns, loading = true))
        searchJob = scope.launch {
            if (token.query.isNotEmpty()) delay(MENTION_SEARCH_DEBOUNCE_MILLIS)

            when (val result = suggestions(at, token.query)) {
                is ApiResult.Success -> {
                    if (answers.size >= MAX_KEPT_ANSWERS) answers.remove(answers.keys.first())

                    answers[at to token.query] = result.data
                    show(MentionSuggestionsUiState(token.query, result.data))
                }

                is ApiResult.Error -> if (shown.suggestions.isEmpty()) close() else show(shown.copy(loading = false))
            }
        }
    }

    private fun close() {
        searchJob?.cancel()

        if (shown.isOpen) show(MentionSuggestionsUiState.Closed)
    }

    private fun show(state: MentionSuggestionsUiState) {
        shown = state
        onState(state)
    }
}
