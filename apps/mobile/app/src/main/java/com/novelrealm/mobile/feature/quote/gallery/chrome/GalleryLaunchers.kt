package com.novelrealm.mobile.feature.quote.gallery.chrome

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.ui.sendto.ShareEffect
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryAction
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryItem
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryUiState

/**
 * “Download”: on Android 8 and 9 the gallery needs the storage permission, asked at the gesture; refused, the
 * item is saved in a file the member chooses.
 */
@Composable
internal fun rememberGallerySave(state: GalleryUiState, onAction: (GalleryAction) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest = rememberUpdatedState(onAction)
    val chapter = (state.current as? GalleryItem.Card)?.passage?.chapter
    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CardMediaRepository.MIME)) {
        latest.value(GalleryAction.Document(it))
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) latest.value(GalleryAction.Run(GalleryCommand.SAVE))
        else document.launch(CardMediaRepository.filename(chapter))
    }

    return {
        val granted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || ContextCompat.checkSelfPermission(context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

        if (granted) latest.value(GalleryAction.Run(GalleryCommand.SAVE))
        else permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
}

/** Starts the share sheet the ViewModel prepared, once, and buzzes when sharing or downloading fails. */
@Composable
internal fun GalleryEffects(state: GalleryUiState, onAction: (GalleryAction) -> Unit) {
    val haptics = rememberNrHaptics()

    ShareEffect(state.send) { onAction(GalleryAction.Consumed) }

    SideEffect(state.notice) {
        if (state.notice != null) haptics.reject()
    }
}
