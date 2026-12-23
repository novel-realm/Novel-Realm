package com.novelrealm.mobile.feature.auth.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.brand.NrBrandLockup
import com.novelrealm.mobile.core.designsystem.keyboard.rememberKeyboardOpening
import com.novelrealm.mobile.core.designsystem.keyboard.revealedBy
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import kotlin.math.roundToInt

private const val FIELDS_LINE = 0.46f

/** [extra] holds the fields only the sign-up asks: without it, the sign-in keeps their place, for its [help]. */
internal class AuthSlots(
    val fields: @Composable () -> Unit,
    val extra: (@Composable () -> Unit)?,
    val help: @Composable () -> Unit,
    val action: @Composable () -> Unit,
    val switch: @Composable () -> Unit,
)

/**
 * The brand, the fields and the action sit at the same places in both forms, so that switching from one to the other
 * only reveals the field the sign-up adds. The action follows the form while the page has room for both, and rests at
 * the bottom of the page otherwise, over the keyboard once it opens: the brand and the link to the other form fold away
 * as the keyboard rises.
 */
@Composable
internal fun AuthLayout(slots: AuthSlots, modifier: Modifier = Modifier) {
    val keyboard = rememberKeyboardOpening()
    val unfolded = { 1f - keyboard() }
    val scroll = rememberScrollState()

    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = maxHeight
        val column = Modifier.widthIn(max = NrLayout.formWidth).fillMaxWidth()
        val parts = listOf<@Composable () -> Unit>(
            { Column(column.verticalScroll(scroll)) { FormColumn(page, unfolded, slots) } },
            { Box(column.padding(bottom = NrSpace.md)) { slots.action() } },
            {
                Box(column.revealedBy(unfolded).padding(bottom = NrSpace.lg), Alignment.Center) { slots.switch() }
            },
        )

        Layout(parts, Modifier.fillMaxSize().padding(horizontal = NrSpace.xxl)) { (form, action, link), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val bottom = link.single().measure(loose)
            val button = action.single().measure(loose)
            val room = (constraints.maxHeight - button.height - bottom.height).coerceAtLeast(0)
            val fields = form.single().measure(loose.copy(maxHeight = room))
            val center = { part: Placeable -> (constraints.maxWidth - part.width) / 2 }

            layout(constraints.maxWidth, constraints.maxHeight) {
                fields.place(center(fields), 0)
                button.place(center(button), fields.height)
                bottom.place(center(bottom), constraints.maxHeight - bottom.height)
            }
        }
    }
}

@Composable
private fun FormColumn(page: Dp, unfolded: () -> Float, slots: AuthSlots) {
    val brand: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().revealedBy(unfolded), horizontalAlignment = Alignment.CenterHorizontally) {
            NrBrandLockup(stringResource(R.string.auth_tagline))
            Spacer(Modifier.height(NrSpace.hero))
        }
    }

    val form: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
            slots.fields()
            slots.extra?.invoke()
        }
    }

    val keepsExtra = slots.extra == null
    val help: @Composable () -> Unit = { Box(Modifier.fillMaxWidth()) { slots.help() } }

    Layout(listOf(brand, form, help)) { (brandPart, formPart, helpPart), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val top = brandPart.single().measure(loose)
        val fields = formPart.single().measure(loose)
        val answer = helpPart.single().measure(loose)
        val gap = NrSpace.lg.roundToPx()
        val margin = NrSpace.xxl.roundToPx()
        val line = maxOf(margin + top.height, (page.toPx() * FIELDS_LINE * unfolded()).roundToInt())
        // The sign-in keeps the place of the sign-up's third field: half of its own two, with one gap more.
        val third = maxOf((fields.height + gap) / 2, gap + answer.height)
        val reserved = if (keepsExtra) fields.height + third else fields.height

        layout(constraints.maxWidth, line + reserved + margin) {
            top.place(0, line - top.height)
            fields.place(0, line)
            answer.place(0, line + fields.height + gap)
        }
    }
}
