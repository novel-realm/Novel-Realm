// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.row

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun NrListRow(
    row: NrRowSpec,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) =
    materialAppearance().NrListRow(row, modifier, leading, trailing)

@Composable
fun NrAppearance.NrListRow(
    row: NrRowSpec,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val colors = this.colors
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val title = if (row.prominent) type.titleMedium else type.bodyMedium
    val supporting = if (row.prominent) type.bodyMedium else type.bodySmall
    val input = when {
        row.onClick == null -> Modifier.semantics(mergeDescendants = true) {}
        row.enabled && row.onLongClick != null -> Modifier.nrPress(
            NrPressActions(row.clickLabel ?: stringResource(R.string.common_open), row.onClick,
                stringResource(R.string.common_select), row.onLongClick))
        else -> Modifier.clickable(row.enabled, onClickLabel = row.clickLabel, role = Role.Button,
            onClick = row.onClick)
    }

    Row(
        modifier.fillMaxWidth().then(input).heightIn(min = row.leastHeight())
            .padding(NrLayout.rowPadding),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
            row.overline?.let { Text(it, style = type.labelMedium, color = colors.inkMuted) }
            Text(row.title, style = title,
                color = when {
                    !row.enabled || row.subdued -> colors.inkMuted
                    row.destructive -> scheme.error
                    else -> scheme.onSurface
                })
            row.supporting?.let {
                Text(it, style = supporting, color = colors.inkMuted)
            }
        }

        trailing?.invoke()
    }
}

/** The height the kit gives a row of one line or of two, unless the row gives its own. */
private fun NrRowSpec.leastHeight(): Dp =
    minHeight ?: if (supporting == null && overline == null) NrSize.row else NrSize.twoLineRow
