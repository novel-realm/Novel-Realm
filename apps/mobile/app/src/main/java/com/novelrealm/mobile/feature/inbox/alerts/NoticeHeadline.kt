package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.data.inbox.NoticeHeadline
import com.novelrealm.mobile.core.data.inbox.noticeHeadline

internal fun NoticeGroup.headline(): NoticeHeadline = noticeHeadline(lead.noticeKind, actorNames(), people)

private fun NoticeGroup.actorNames(): List<UiText> = actors.mapNotNull { actor ->
    if (actor.deleted) UiText.Resource(R.string.common_deleted_account_label)
    else actor.pseudo?.takeIf(String::isNotBlank)?.let(UiText::Raw)
}
