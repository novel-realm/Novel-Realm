package com.novelrealm.mobile.core.designsystem.badge

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

@Composable
fun NrBadgedIconButton(action: NrBadgedIconSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val large = LocalDensity.current.fontScale >= NrSocialGeometry.LARGE_TEXT
    val shift = if (large && action.badge != null) NrSpace.sm else NrSpace.none

    Box(modifier.size(NrSize.touch)) {
        IconButton(onClick, Modifier.matchParentSize().semantics { contentDescription = action.description }) {
            NrIcon(NrIconSpec(action.icon), Modifier.offset(y = shift))
        }

        // The button clips its contents to a circle. Keep the count over its full touch area.
        action.badge?.let { count ->
            val top = if (large) NrSpace.none else NrSpace.xs
            Badge(Modifier.align(Alignment.TopEnd).padding(top = top).clearAndSetSemantics {}) {
                NrText(NrTextRole.Inherit, count)
            }
        }
    }
}
