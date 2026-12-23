package com.novelrealm.mobile.feature.member.search

import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.data.readersearch.RecentReader
import com.novelrealm.mobile.feature.member.rows.PeoplePage
import java.util.UUID

/**
 * The page before typing shows [recents] and [suggestions], and [results] once a query is typed: those of the query
 * [found], which stay while the member types the next one.
 */
data class ReaderSearchUiState(
    val query: String = "",
    val found: String = "",
    val recents: List<RecentReader> = emptyList(),
    val suggestions: PeoplePage<MemberSuggestionResponse> = PeoplePage(),
    val results: PeoplePage<MemberSummaryResponse> = PeoplePage(),
    val busy: Set<Long> = emptySet(),
    val refreshing: Boolean = false,
    val notices: List<ReaderNotice> = emptyList(),
) {
    val idle: Boolean get() = query.isBlank()
}

/**
 * Where the suggestions go on. The server counts its pages in rows, and a member followed or dismissed leaves its
 * list: the page after starts under the rows still suggested, or it would skip as many readers.
 */
internal fun PeoplePage<MemberSuggestionResponse>.following(): String? =
    cursor?.let { rows.count { row -> row.member.relation == MemberRelationStatus.NONE }.toString() }

data class ReaderNotice(val message: UiText, val cleared: List<RecentReader> = emptyList(),
    val id: String = UUID.randomUUID().toString())

/** The member as the page last saw them, in the results or the suggestions. */
internal fun ReaderSearchUiState.member(id: Long): MemberSummaryResponse? =
    results.rows.firstOrNull { it.id == id } ?: suggestions.rows.firstOrNull { it.member.id == id }?.member

internal fun ReaderSearchUiState.withRelation(id: Long, relation: MemberRelationStatus): ReaderSearchUiState = copy(
    results = results.copy(rows = results.rows.map { if (it.id == id) it.copy(relation = relation) else it }),
    suggestions = suggestions.copy(rows = suggestions.rows.map {
        if (it.member.id == id) it.copy(member = it.member.copy(relation = relation)) else it
    }),
)

internal fun ReaderSearchUiState.withoutSuggestion(id: Long): ReaderSearchUiState =
    copy(suggestions = suggestions.without(id) { it.member.id })

internal fun ReaderSearchUiState.withoutProfile(id: Long): ReaderSearchUiState = copy(
    results = results.without(id) { it.id },
    recents = recents.filterNot { it.id == id },
    notices = notices.map { notice -> notice.copy(cleared = notice.cleared.filterNot { it.id == id }) },
)
