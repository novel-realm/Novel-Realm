package com.novelrealm.mobile.feature.reader.gif.picker

import com.novelrealm.client.model.GifResponse

sealed interface GifPickerAction {
    /** Starts afresh on the trending GIFs, at each opening. */
    data object Open : GifPickerAction

    data object Retry : GifPickerAction

    data class ChangeQuery(val query: String) : GifPickerAction

    /** A chip tapped while the reader types, or the page of the pager it settled on: it empties the field. */
    data class SelectShelf(val shelf: GifShelf) : GifPickerAction

    data object LoadMore : GifPickerAction

    data object RetryMore : GifPickerAction

    data class ToggleFavorite(val gif: GifResponse) : GifPickerAction

    data object NoticeShown : GifPickerAction

    /** Hands the GIF to the composer that opened the picker. */
    data class Pick(val gif: GifResponse) : GifPickerAction
}
