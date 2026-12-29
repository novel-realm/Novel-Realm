package com.novelrealm.mobile.feature.quote.lanes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.feature.quote.stage.StageContext

private val DOT = NrSpace.xs + NrSpace.hair

/** The lane when no tool is open: the name of the template and a dot for each of the five, the current one lit. */
@Composable
internal fun IdleCaption(context: StageContext, modifier: Modifier = Modifier) {
    val state = context.state
    val colors = context.appearance.colors
    val lit = state.pagerIndex.takeIf { it < CardTemplateId.entries.size }
    val templateId = state.scenes.current?.scene?.frame?.template?.id
    val template = CardTemplateId.entries.firstOrNull { it.key == templateId } ?: CardTemplateId.PAGE
    val templateLabel = stringResource(template.label)

    Column(modifier, Arrangement.spacedBy(NrSpace.sm), Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalContentColor provides colors.inkMuted) {
            NrText(NrTextRole.Label, templateLabel)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            CardTemplateId.entries.forEach { template ->
                val color = if (template.ordinal == lit) colors.ink else colors.inkMuted.copy(alpha = FAINT)

                Box(Modifier.size(DOT).background(color, NrShape.circle))
            }
        }
    }
}

internal const val FAINT = 0.38f
