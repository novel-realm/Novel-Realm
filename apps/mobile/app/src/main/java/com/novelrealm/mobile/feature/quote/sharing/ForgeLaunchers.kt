package com.novelrealm.mobile.feature.quote.sharing

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.ui.sendto.ShareEffect
import com.novelrealm.mobile.feature.quote.forge.ForgeAction
import com.novelrealm.mobile.feature.quote.forge.ForgeEvent
import com.novelrealm.mobile.feature.quote.forge.ForgeLaunch
import com.novelrealm.mobile.feature.quote.forge.SendTarget

/** What the forge starts outside itself: the photo picker, and the save to the gallery with its permission. */
internal data class ForgeLaunchers(val pickPhoto: () -> Unit, val save: () -> Unit)

/**
 * The launchers of the forge. On Android 8 and 9 the gallery needs the storage permission, asked at the gesture;
 * refused, the card is saved in a file the reader chooses. [launch] is started once, then reported consumed.
 */
@Composable
internal fun rememberForgeLaunchers(launch: ForgeLaunch?, chapter: Int, onAction: (ForgeAction) -> Unit):
    ForgeLaunchers {
    val context = LocalContext.current
    val latest = rememberUpdatedState(onAction)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        latest.value(ForgeAction.Photo(it))
    }

    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CardMediaRepository.MIME)) {
        latest.value(ForgeAction.Document(it))
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) latest.value(ForgeAction.Send(SendTarget.GALLERY))
        else document.launch(CardMediaRepository.filename(chapter))
    }

    ShareEffect(launch?.intent) { latest.value(ForgeAction.Consumed(ForgeEvent.LAUNCH)) }

    return ForgeLaunchers(
        pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        save = {
            val granted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || ContextCompat.checkSelfPermission(context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

            if (granted) latest.value(ForgeAction.Send(SendTarget.GALLERY))
            else permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        },
    )
}
