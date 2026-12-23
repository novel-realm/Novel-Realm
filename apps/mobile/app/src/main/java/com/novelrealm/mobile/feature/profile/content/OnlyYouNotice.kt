package com.novelrealm.mobile.feature.profile.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.feature.profile.pager.ProfileTabEdges

/** The first line of a tab members do not see: it says so in words, and offers to show the tab on the profile. */
@Composable
internal fun OnlyYouNotice(onShow: () -> Unit, modifier: Modifier = Modifier, start: Dp = NrSpace.lg) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Row(modifier.fillMaxWidth().padding(start = start, end = NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrIcon(NrIconSpec(Icons.Outlined.VisibilityOff, null), Modifier.size(NrSize.iconMeta), tint = muted)
        CompositionLocalProvider(LocalContentColor provides muted) {
            NrText(NrTextRole.Secondary, stringResource(R.string.profile_only_you_notice), Modifier.weight(1f))
        }

        NrButton(NrButtonSpec(stringResource(R.string.profile_show_tab_label), NrButtonKind.Text), onShow)
    }
}

/** The notice of a tab closed to the members, above the rows it scrolls with. */
internal fun LazyListScope.onlyYouNotice(edges: ProfileTabEdges) {
    edges.onShow?.let { show -> item(key = "only-you") { OnlyYouNotice(show) } }
}
