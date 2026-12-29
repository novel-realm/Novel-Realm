package com.novelrealm.mobile.feature.reader.quote.collection

import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.designsystem.text.UiText

/** The search for the chapter of a quote picked in the drawer: the [chapter] to open once, or why there is none. */
data class QuoteCollectionUiState(
    val locating: Boolean = false,
    val chapter: CommunityChapter? = null,
    val failure: UiText? = null,
)
