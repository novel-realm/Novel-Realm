package com.novelrealm.mobile.core.designsystem.toolpanel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors

private val START = 18.dp

/** A line that says how a gesture works, until the member has made it once. */
@Composable
fun NrHelpLine(text: String, modifier: Modifier = Modifier) {
    val muted = materialColors().inkMuted

    Row(modifier.padding(horizontal = START), Arrangement.spacedBy(NrSpace.sm), Alignment.CenterVertically) {
        NrIcon(NrIconSpec(Icons.Outlined.Info, size = NrSize.iconCompact), tint = muted)
        NrText(NrTextRole.Secondary, text, options = NrTextOptions(muted))
    }
}
