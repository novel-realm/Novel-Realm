package com.novelrealm.mobile.feature.forge.keep

import android.net.Uri
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.CardPrints
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeExit
import com.novelrealm.mobile.feature.forge.editor.ForgeTask
import kotlinx.coroutines.launch

/** Sends the card as it stands on the screen, saved or not. */
internal class CardSending(private val host: ForgeHost, private val prints: CardPrints, private val quoteId: Long?) {
    fun share(style: SceneEdit.Dress?) = run(ForgeTask.SHARE, R.string.forge_share_failed_message, style) { print ->
        val shared = CardSource(host.state.value.passage, quoteId, print = print)

        host.change { it.copy(exit = ForgeExit(shared)) }
        true
    }

    fun download(document: Uri?) = run(ForgeTask.DOWNLOAD, R.string.ui_image_download_failed_message) { print ->
        (prints.download(print, document) == null).also { done ->
            if (done) host.say(UiText.Resource(R.string.forge_download_done_message))
        }
    }

    private fun run(task: ForgeTask, failure: Int, style: SceneEdit.Dress? = null,
        send: suspend (CardPrint) -> Boolean) {
        val state = host.state.value
        val draft = state.forPrint(style)

        if (draft == null || state.task != null) return

        host.change { it.copy(task = task) }
        host.scope.launch {
            val print = (prints.print(state.passage, draft) as? ApiResult.Success)?.data
            val done = print != null && send(print)

            host.change { it.copy(task = null) }

            if (!done) host.say(UiText.Resource(failure))
        }
    }
}
