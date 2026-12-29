package com.novelrealm.mobile.core.designsystem.sheetmotion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/**
 * A sheet that goes on to its next [step] in place: the contents fade into each other while the sheet takes the height
 * of the new one, instead of a sheet that closes for another to open.
 */
@Composable
internal fun <T : Any> NrSheetSteps(step: T, content: @Composable (T) -> Unit) {
    val motion = materialAppearance().motion

    AnimatedContent(step, Modifier.fillMaxWidth().then(OverflowBelow), transitionSpec = {
        fadeIn(motion.effect()) togetherWith fadeOut(motion.effect(Duration.fast)) using
            SizeTransform(clip = false) { _, _ -> motion.resizeSpring() }
    }, contentAlignment = Alignment.TopCenter, label = "sheet step") { shown -> content(shown) }
}

/**
 * A height still on its way can pass the room that a rising keyboard leaves. What passes goes under the keyboard: by
 * default it would be shared between both ends, and the title would leave the sheet.
 */
private val OverflowBelow = Modifier.layout { measurable, constraints ->
    val content = measurable.measure(constraints)

    layout(content.width, content.height) { content.place(0, (content.measuredHeight - content.height) / 2) }
}
