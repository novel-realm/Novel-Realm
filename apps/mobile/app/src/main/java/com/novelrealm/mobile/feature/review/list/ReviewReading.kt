package com.novelrealm.mobile.feature.review.list

/** What the list needs of its reader: whether they are [caughtUp], and [openMember], the way to an author. */
internal data class ReviewReading(val caughtUp: Boolean, val openMember: (Long) -> Unit)
