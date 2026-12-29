package com.novelrealm.mobile.feature.quote.forge

import android.net.Uri
import com.novelrealm.mobile.core.data.cardprint.drafting.CardEdit
import com.novelrealm.mobile.core.data.quotecard.CardArchive
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.data.quotecard.QuoteCardStore
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import java.io.IOException

/** What the saved looks of the template strip do: save the current look, remove one, or put one back. */
internal sealed interface LookCommand {
    data object Save : LookCommand
    data class Remove(val look: CardLook, val index: Int) : LookCommand
    data class Restore(val look: CardLook, val index: Int) : LookCommand
}

internal sealed interface ForgeAction {
    /** A change of the card; a [final] one ends a gesture and makes one undo step of all its moves. */
    data class Edit(val edit: CardEdit, val final: Boolean = true) : ForgeAction
    data class History(val back: Boolean) : ForgeAction
    data class Tool(val tool: ForgeTool?) : ForgeAction
    data class Page(val delta: Int) : ForgeAction
    data class Rewrite(val open: Boolean) : ForgeAction

    /** Shows the whole passage in the text tool, to trim the excerpt and mark its words, or goes back to the card. */
    data class Excerpt(val open: Boolean) : ForgeAction
    data class Looks(val command: LookCommand) : ForgeAction

    /** A photo picked for the background; null when the picker was closed without one. */
    data class Photo(val uri: Uri?) : ForgeAction
    data class Send(val target: SendTarget) : ForgeAction

    /** The file the reader chose to save the card in, on Android 8 and 9 without the storage permission. */
    data class Document(val uri: Uri?) : ForgeAction
    data object RetryCover : ForgeAction
    data class Notice(val id: String, val result: NrNoticeResult) : ForgeAction
    data class Consumed(val event: ForgeEvent) : ForgeAction
    /** Saves the card as it stands: the profile shows it, and the drafts kept on the way are done with. */
    data object Save : ForgeAction

    /** Saves the card on screen, the server's copy included, then opens the composer with it. */
    data object Publish : ForgeAction
    data object Leave : ForgeAction
}

/** The archive after a command on the saved looks; [current] is the look "+" saves. */
internal fun QuoteCardStore.change(command: LookCommand, current: CardLook): CardArchive = when (command) {
    LookCommand.Save -> saveLook(current)
    is LookCommand.Remove -> removeLook(command.look)
    is LookCommand.Restore -> restoreLook(command.look, command.index)
}

/** The archive after a command on the saved looks, null when this device could not write it. */
internal suspend fun CardMediaRepository.changed(store: QuoteCardStore, command: LookCommand, current: CardLook):
    CardArchive? = try {
    prepare { store.change(command, current) }
} catch (_: IOException) {
    null
}

/** Only a removal needs a shortcut to put the look back in its original position. */
internal fun lookNotice(command: LookCommand, count: Int, onAction: (ForgeAction) -> Unit):
    Pair<NrNotice, () -> Unit>? = when (command) {
    LookCommand.Save, is LookCommand.Restore -> null
    is LookCommand.Remove -> NrNotice("look-$count", UiText.Resource(R.string.quote_style_removed_message),
        UiText.Resource(R.string.common_undo)) to {
        onAction(ForgeAction.Looks(LookCommand.Restore(command.look, command.index)))
    }
}
