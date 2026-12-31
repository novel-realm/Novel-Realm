package com.novelrealm.mobile.feature.profile.overview

import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback

sealed interface ProfileAction {
    data object Refresh : ProfileAction
    data object Poll : ProfileAction
    data object Pull : ProfileAction
    data class Change(val command: MemberCommand) : ProfileAction
    data class ChooseAlerts(val open: Boolean) : ProfileAction
    data class Alerts(val level: FollowAlerts) : ProfileAction
    data class AskBlock(val open: Boolean) : ProfileAction
    data class SuggestionError(val feedback: MemberFeedback) : ProfileAction
    data class NoticeHandled(val id: String) : ProfileAction
    data object CloseSimilar : ProfileAction
}
