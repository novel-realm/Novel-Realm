package com.novelrealm.mobile.core.ui.profilecard

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.image.RemoteImage

private const val MAX_ZOOM = 4f

/** A profile picture in full screen: pinch to zoom, swipe down to close. */
@Composable
fun ProfilePhotoViewer(avatarUrl: String, description: String, onClose: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var drop by remember { mutableFloatStateOf(0f) }
    val gesture = rememberTransformableState { zoom, move, _ ->
        scale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
        pan = if (scale == 1f) Offset.Zero else pan + move
    }

    val dismiss = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(onDragEnd = {
            if (drop > NrSize.touch.toPx() * 2) onClose() else drop = 0f
        }) { _, delta -> if (scale == 1f) drop = (drop + delta).coerceAtLeast(0f) }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(NrPigment.black).then(dismiss)) {
            CompositionLocalProvider(LocalContentColor provides materialColors().onMedia) {
                RemoteImage(resolveImageUrl(avatarUrl), description, Modifier.fillMaxSize().transformable(gesture)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = pan.x
                        translationY = pan.y + drop
                    })

                Box(Modifier.align(Alignment.TopEnd).safeDrawingPadding()) {
                    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Rounded.Close), onClose)
                }
            }
        }
    }
}
