package com.novelrealm.mobile.feature.gallery.viewer

import android.net.Uri

internal sealed interface GalleryAction {
    data class Show(val index: Int) : GalleryAction
    data object Share : GalleryAction

    /** [document] is the file chosen on Android 8 and 9 when the gallery is refused. */
    data class Save(val document: Uri? = null) : GalleryAction
    data object Consumed : GalleryAction
}
