package com.novelrealm.mobile.feature.quote.sharing

import android.net.Uri
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneText
import com.novelrealm.mobile.core.data.cardprint.export.CardExporter
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.quote.forge.ForgeAction
import com.novelrealm.mobile.feature.quote.forge.ForgeLaunch
import com.novelrealm.mobile.feature.quote.forge.ForgeUiState
import com.novelrealm.mobile.feature.quote.forge.SendTarget
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal const val REJECTED = "fail-"
private val WRITE_FAILED = UiText.Resource(R.string.quote_share_image_write_failed_message)

/** What the sharing needs of the forge: its state, a way to change it, the words of the card, and the snackbar. */
internal class ForgeHost(
    val read: () -> ForgeUiState,
    val update: ((ForgeUiState) -> ForgeUiState) -> Unit,
    val post: (NrNotice, (() -> Unit)?) -> Unit,
    val text: () -> SceneText,
)

internal data class ShareHooks(val onSave: () -> Unit, val onOpenPost: (Long) -> Unit, val onPublish: () -> Unit)

/**
 * The destinations of the share lane that leave the app or the forge's hands. Each runs once at a time; “Publish”
 * goes to the composer instead, with the card attached.
 */
internal class ForgeSharing(
    private val scope: CoroutineScope,
    private val exporter: CardExporter,
    private val host: ForgeHost,
) {
    private var notices = 0

    fun onAction(action: ForgeAction) {
        when (action) {
            is ForgeAction.Send -> send(action.target)
            is ForgeAction.Document -> document(action.uri)
            else -> Unit
        }
    }

    private fun send(target: SendTarget) {
        val state = host.read()
        val card = state.card ?: return

        if (state.sending != null || !state.canShare) return

        if (target != SendTarget.PUBLISH) run(target) { export(target, card, state.page) }
    }

    /** Writes the card into the file the reader chose, on Android 8 and 9 without the storage permission. */
    private fun document(uri: Uri?) {
        val card = host.read().card ?: return

        if (uri == null) return

        run(SendTarget.GALLERY) {
            exporter.gallery(card, host.text(), uri)
        }
    }

    private suspend fun export(target: SendTarget, card: QuoteCard, page: Int) {
        val text = host.text()

        when (target) {
            SendTarget.STORY -> exporter.story(card, text).let { intent ->
                host.update { it.copy(launch = ForgeLaunch(intent)) }
            }
            SendTarget.GALLERY -> exporter.gallery(card, text, null)
            SendTarget.COPY -> exporter.copy(card, text, page)
            SendTarget.MORE, SendTarget.PUBLISH -> exporter.more(card, text).let { intent ->
                host.update { it.copy(launch = ForgeLaunch(intent)) }
            }
        }
    }

    private fun run(target: SendTarget, block: suspend () -> Unit) {
        host.update { it.copy(sending = target) }
        scope.launch {
            try {
                block()
            } catch (_: IOException) {
                writeFailed()
            } catch (_: SecurityException) {
                writeFailed()
            } finally {
                host.update { it.copy(sending = null) }
            }
        }
    }

    private fun writeFailed() {
        notices++
        host.post(NrNotice("${REJECTED}share-$notices", WRITE_FAILED), null)
    }
}
