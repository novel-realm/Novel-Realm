package com.novelrealm.mobile.feature.profile.alerts

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceRow
import com.novelrealm.mobile.core.designsystem.choice.NrRadioRow
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetHandle
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private enum class Choice(val level: FollowAlerts, @param:StringRes val title: Int, @param:StringRes val detail: Int) {
    Posts(FollowAlerts.POSTS, R.string.profile_alerts_posts, R.string.profile_alerts_posts_detail),
    Replies(FollowAlerts.POSTS_AND_REPLIES, R.string.profile_alerts_replies, R.string.profile_alerts_replies_detail),
    Reviews(FollowAlerts.REVIEWS, R.string.profile_alerts_reviews, R.string.profile_alerts_reviews_detail),
    Off(FollowAlerts.OFF, R.string.profile_alerts_off, R.string.profile_alerts_off_detail),
}

@StringRes
internal fun FollowAlerts.alertTitle(): Int? = Choice.entries.firstOrNull { it.level == this }?.title

@Composable
internal fun AlertsSheet(name: String, level: FollowAlerts, exit: NrSheetExit, select: (FollowAlerts) -> Unit) {
    val title = stringResource(R.string.profile_alerts_title)

    NrSheet(NrSheetSpec(title, initiallyExpanded = true, allowPartial = false, titled = false), exit) {
        NrSheetHandle()
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = NrSpace.lg)) {
            NrText(NrTextRole.Subhead, title, Modifier.padding(horizontal = NrSpace.xl),
                NrTextOptions(fontWeight = FontWeight.Bold))
            NrText(NrTextRole.Post, name, Modifier.padding(horizontal = NrSpace.xl).padding(bottom = NrSpace.sm),
                NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Column(Modifier.selectableGroup().padding(horizontal = NrSpace.xs)) {
                Choice.entries.forEach { choice ->
                    val detail = stringResource(choice.detail, name)
                    val row = NrChoiceRow(stringResource(choice.title), detail, prominent = true)

                    NrRadioRow(row, level == choice.level, { select(choice.level) })
                }
            }
        }
    }
}
