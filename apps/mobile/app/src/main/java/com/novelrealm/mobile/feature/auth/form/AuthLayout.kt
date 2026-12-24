package com.novelrealm.mobile.feature.auth.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.brand.NrBrandLockup
import com.novelrealm.mobile.core.designsystem.keyboard.rememberKeyboardOpening
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import kotlin.math.roundToInt

/**
 * The whole form hangs from the top of the page: the keyboard covers the bottom of it and moves nothing. Where the
 * page is too short for the form, the action rests at its bottom, over the keyboard once it opens, and the fields
 * scroll above it, no further than the one in use needs. The link to the other form fades where the keyboard would cut
 * it.
 */
@Composable
internal fun AuthLayout(slots: AuthSlots, modifier: Modifier = Modifier) {
    val keyboard = rememberKeyboardOpening()
    val scroll = rememberScrollState()
    val column = Modifier.widthIn(max = NrLayout.formWidth).fillMaxWidth()
    val parts = listOf<@Composable () -> Unit>(
        { Column(column.verticalScroll(scroll)) { FormColumn(slots) } },
        { Box(column.padding(top = NrSpace.lg, bottom = NrSpace.md)) { slots.action() } },
        { Box(column, Alignment.Center) { slots.switch() } },
    )

    Layout(parts, modifier.fillMaxSize().padding(horizontal = NrSpace.xxl)) { (form, action, link), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val button = action.single().measure(loose)
        val other = link.single().measure(loose)
        val closed = 1f - keyboard()
        val below = button.height + (other.height * closed).roundToInt()
        val fields = form.single().measure(loose.copy(maxHeight = (constraints.maxHeight - below).coerceAtLeast(0)))
        val center = { part: Placeable -> (constraints.maxWidth - part.width) / 2 }

        layout(constraints.maxWidth, constraints.maxHeight) {
            fields.place(center(fields), 0)
            button.place(center(button), fields.height)

            val line = fields.height + button.height
            val shown = if (line + other.height <= constraints.maxHeight) 1f else closed

            if (shown > 0f) other.placeWithLayer(center(other), line) { alpha = shown }
        }
    }
}

/** [help] follows the fields of the sign-in, in the place of the third field of the sign-up. */
internal class AuthSlots(
    val fields: @Composable () -> Unit,
    val help: (@Composable () -> Unit)?,
    val action: @Composable () -> Unit,
    val switch: @Composable () -> Unit,
)

@Composable
private fun FormColumn(slots: AuthSlots) {
    Column(Modifier.fillMaxWidth().padding(top = NrSpace.lg), Arrangement.spacedBy(NrSpace.md)) {
        NrBrandLockup(stringResource(R.string.auth_tagline), Modifier.fillMaxWidth().padding(bottom = NrSpace.xs))
        slots.fields()
        slots.help?.let { help -> Box(Modifier.fillMaxWidth().heightIn(min = NrSize.bar)) { help() } }
    }
}
