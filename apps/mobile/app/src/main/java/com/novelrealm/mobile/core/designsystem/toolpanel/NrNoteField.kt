package com.novelrealm.mobile.core.designsystem.toolpanel

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

private val HEIGHT = 44.dp

/** A few words to add, in a rounded line of an editor's panel; [hint] shows while there are none. */
@Composable
fun NrNoteField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    maxLength: Int = Int.MAX_VALUE) {
    Box(modifier.fillMaxWidth().heightIn(min = HEIGHT)
        .border(NrLayout.hairline, MaterialTheme.colorScheme.outline, NrShape.pill)
        .padding(horizontal = NrSpace.lg), Alignment.CenterStart) {
        val spec = NrInlineFieldSpec(hint, NrInlineKind.Line, maxLength = maxLength)

        NrInlineField(value, onChange, spec, Modifier.fillMaxWidth())
    }
}
