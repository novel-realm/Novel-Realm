package com.novelrealm.mobile.core.ui.composer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/** The field at rest: the comment left unsent, headed by [answered], whom it answers, or the invitation to write. */
@Composable
fun ComposerPrompt(keptDraft: String?, onOpen: () -> Unit, modifier: Modifier = Modifier,
    answered: String? = null) {
    val colors = MaterialTheme.colorScheme
    val prompt = NrSurfaceSpec(NrSurfaceRole.Transparent, shape = NrShape.pill,
        border = BorderStroke(NrLayout.hairline, colors.outline),
        clickLabel = stringResource(R.string.ui_composer_write_description))

    NrSurface(prompt, modifier.fillMaxWidth(), onOpen) {
        Row(Modifier.heightIn(min = NrSize.touch).padding(NrLayout.rowPadding),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
            NrIcon(NrIconSpec(Icons.Outlined.ChatBubbleOutline, size = NrSize.iconMeta))
            NrText(NrTextRole.Secondary,
                keptDraft?.onRunningLines()?.takeIf(String::isNotEmpty)
                    ?.let { listOfNotNull(answered, it).joinToString(" · ") }
                    ?: stringResource(R.string.ui_composer_add_hint),
                options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis))
        }
    }
}
