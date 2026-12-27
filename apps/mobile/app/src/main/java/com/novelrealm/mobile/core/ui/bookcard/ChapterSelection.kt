package com.novelrealm.mobile.core.ui.bookcard

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve

@Composable
internal fun ChapterSelection(line: UiText, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.primary
    val choose = stringResource(R.string.ui_book_choose_chapter_description)
    val large = LocalDensity.current.fontScale >= NrSocialGeometry.LARGE_TEXT
    val target = if (large) NrSize.touch else 30.dp

    Row(modifier.compactTouchTarget(target).clickable(role = Role.Button, onClickLabel = choose, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Label, line.resolve(), Modifier.weight(1f, fill = false),
            NrTextOptions(color = tint, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis))
        NrIcon(NrIconSpec(Icons.Outlined.ExpandMore, null, NrSize.iconInline), tint = tint)
    }
}

@Composable
internal fun RemoveAttachment(@StringRes description: Int, remove: () -> Unit, modifier: Modifier = Modifier) {
    NrIconButton(NrIconButtonSpec(stringResource(description), Icons.Outlined.Close), remove,
        modifier.compactTouchTarget(NrSpace.section, NrSpace.section))
}
