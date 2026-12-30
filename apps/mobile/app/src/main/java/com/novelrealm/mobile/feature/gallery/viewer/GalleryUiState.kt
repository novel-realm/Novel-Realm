package com.novelrealm.mobile.feature.gallery.viewer

import android.content.Intent
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

/** What the viewer prepares, one at a time, and what it says when it could not. */
internal enum class GalleryTask(val failure: UiText) {
    SHARE(UiText.Resource(R.string.ui_post_share_failed_message)),
    SAVE(UiText.Resource(R.string.ui_image_download_failed_message)),
}

/**
 * The viewer: its [items] in order and the one shown; [busy] is what it prepares, [send] the share sheet to start once,
 * [notice] what failed last; [notices] counts them, each shown once.
 */
internal data class GalleryUiState(
    val items: List<GalleryItem>,
    val index: Int = 0,
    val busy: GalleryTask? = null,
    val send: Intent? = null,
    val notice: GalleryTask? = null,
    val notices: Int = 0,
) {
    val current: GalleryItem? get() = items.getOrNull(index)
}
