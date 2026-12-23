package com.novelrealm.mobile.core.ui.imagecrop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import kotlinx.coroutines.launch

/**
 * The full-screen cropper, as X's: one finger moves the picture, a pinch zooms it up to four times, a double tap
 * zooms in or back out, and the picture always fills the frame. Applying hands over the region inside the frame.
 */
@Composable
fun ImageCropper(request: ImageCropRequest, onApply: (CroppedImage) -> Unit, onCancel: () -> Unit,
    modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val source by produceState<CropSource>(CropSource.Loading, request.source) {
        value = loadCropSource(context, request.source)
    }

    val ready = source as? CropSource.Ready
    val crop = ready?.let { rememberImageCropState(it.image, request.target.aspectRatio) }
    val scope = rememberCoroutineScope()
    var applying by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val applyCrop = {
        val bounds = crop?.bounds

        if (ready != null && bounds != null && !applying) {
            applying = true
            failed = false
            scope.launch {
                val cropped = ready.bitmap.cropped(context, crop.transform.region(bounds), request.target)
                applying = false

                if (cropped == null) failed = true else onApply(cropped)
            }
        }
    }

    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalContentColor provides materialColors().onMedia) {
            Column(modifier.fillMaxSize().background(NrPigment.black).safeDrawingPadding()) {
                val bar = CropBarModel(applyStatus(crop != null, applying), crop?.moved == true)
                CropBar(bar, onCancel, { crop?.transform = CropTransform() }, applyCrop)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CropPicture(source, crop, request.target.circle)
                }

                if (failed) CropFailure()
            }
        }
    }
}

@Composable
private fun CropPicture(source: CropSource, crop: ImageCropState?, circle: Boolean) {
    when {
        source is CropSource.Ready && crop != null -> CropCanvas(source.image, circle, crop)
        source == CropSource.Unreadable -> NrText(NrTextRole.Body, stringResource(R.string.ui_crop_unreadable_message))
        else -> NrProgress()
    }
}

/** The picture could not be written: it stays framed as it was, to try again or give up. */
@Composable
private fun CropFailure() {
    NrText(NrTextRole.Body, stringResource(R.string.ui_crop_failed_message),
        Modifier.fillMaxWidth().padding(NrSpace.lg).semantics { liveRegion = LiveRegionMode.Polite },
        NrTextOptions(textAlign = TextAlign.Center))
}

/** A picture to crop: [source] is what Coil loads, a local address or a URL, and [target] the shape it is cut to. */
data class ImageCropRequest(val source: Any, val target: CropTarget)

private fun applyStatus(ready: Boolean, applying: Boolean): NrButtonStatus = when {
    applying -> NrButtonStatus.Loading
    ready -> NrButtonStatus.Ready
    else -> NrButtonStatus.Disabled
}

private data class CropBarModel(val apply: NrButtonStatus, val moved: Boolean) {
    val reset: NrButtonStatus get() = if (moved && apply == NrButtonStatus.Ready) apply else NrButtonStatus.Disabled
}

@Composable
private fun CropBar(model: CropBarModel, onCancel: () -> Unit, onReset: () -> Unit, onApply: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(NrSpace.xs), horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_cancel), Icons.Outlined.Close), onCancel)
        Spacer(Modifier.weight(1f))
        NrIconButton(
            NrIconButtonSpec(stringResource(R.string.common_reset), Icons.Outlined.RestartAlt, state = model.reset),
            onReset)
        NrButton(NrButtonSpec(stringResource(R.string.common_apply), state = model.apply), onApply,
            Modifier.padding(end = NrSpace.sm))
    }
}
