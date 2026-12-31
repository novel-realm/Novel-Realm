package com.novelrealm.mobile.feature.forge.editor

import android.net.Uri
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.view.ForgeView

internal sealed interface ForgeAction {
    data class Edit(val edit: CardEdit) : ForgeAction

    /** An edit under a finger, shown at once and kept by [Settle]; null gives it up. */
    data class Preview(val edit: CardEdit?) : ForgeAction

    data object Settle : ForgeAction

    data object Undo : ForgeAction

    data object Redo : ForgeAction

    data class Show(val view: ForgeView) : ForgeAction

    /** The photo the member chose, null when they chose none. */
    data class Photo(val uri: Uri?) : ForgeAction

    data class Style(val command: StyleCommand) : ForgeAction

    data object Close : ForgeAction

    data object Save : ForgeAction

    /** The editor leaves the screen, the card as it stands being kept as a draft. */
    data object Pause : ForgeAction

    data class Share(val style: SceneEdit.Dress? = null) : ForgeAction

    /** Saves the picture in the gallery, or in [document] where the gallery is closed to the app. */
    data class Download(val document: Uri? = null) : ForgeAction

    data object Retry : ForgeAction

    data class Notice(val id: String, val result: NrNoticeResult) : ForgeAction

    /** What [ForgeUiState.exit] asked for is done. */
    data object Left : ForgeAction
}

/** What the member does to the styles kept in their account. */
internal sealed interface StyleCommand {
    data object Keep : StyleCommand

    data class Rename(val id: String, val name: String) : StyleCommand

    /** New cards start with the style, or no longer do. */
    data class First(val style: SavedStyle) : StyleCommand

    data class Delete(val style: SavedStyle) : StyleCommand
}
