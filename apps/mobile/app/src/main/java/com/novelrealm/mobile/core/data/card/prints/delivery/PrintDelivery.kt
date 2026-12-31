package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.CardKeys
import com.novelrealm.mobile.core.data.card.store.files.StoredCard
import com.novelrealm.mobile.core.data.card.store.files.remove
import com.novelrealm.mobile.core.data.card.store.files.saveCard
import com.novelrealm.mobile.core.data.card.store.files.saveDraft
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.network.map
import java.net.HttpURLConnection.HTTP_NOT_FOUND

internal fun interface PrintUpload {
    suspend fun send(quoteId: Long, print: CardPrint, current: Boolean): ApiResult<CardPrint>
}

internal class PrintDelivery(
    private val disk: CardDisk,
    private val upload: PrintUpload,
    private val refused: suspend (ApiResult.Error) -> Unit,
) {
    private val sending = KeyedLocks<Long>()

    suspend fun ensure(quoteId: Long, print: CardPrint?): ApiResult<Long?> = sending.withLock(quoteId) {
        val stored = disk.access { saved(quoteId.toString()) }

        val current = print == null || print.local != null && print.local == stored?.print?.local

        if (current) send(quoteId, stored?.print, true, stored?.refused) else send(quoteId, print, false, null)
    }

    suspend fun renew(quoteId: Long, print: CardPrint) = sending.withLock(quoteId) {
        send(quoteId, print.copy(id = null), current = false, refused = null)
    }

    private suspend fun send(quoteId: Long, target: CardPrint?, current: Boolean, refused: Int?): ApiResult<Long?> {
        return when {
            !disk.active -> unavailable()
            target == null -> ApiResult.Success(null)
            target.id != null -> ApiResult.Success(target.id)
            target.local == null -> unavailable()
            refused != null -> ApiResult.Error(refused, "")
            else -> {
                val answer = upload.send(quoteId, target, current)

                if (current) settle(quoteId.toString(), target, answer)

                answer.map { it.id }
            }
        }
    }

    suspend fun flush(): Boolean {
        val pending = disk.access {
            cards.listFiles().orEmpty().filter { it.extension == "json" }.sortedBy { it.lastModified() }
                .mapNotNull { it.nameWithoutExtension.toLongOrNull() }.filter { saved(it.toString())?.pending == true }
        } ?: return !disk.active

        return pending.all { quote ->
            val answer = ensure(quote, null)

            answer !is ApiResult.Error || !answer.retryPrint
        }
    }

    suspend fun removed(id: Long) = sending.withLock(id) {
        val key = id.toString()
        val error = ApiResult.Error(HTTP_NOT_FOUND, "", reason = "QUOTE_NOT_FOUND")
        val recovered = disk.access { retire(key, saved(key)) }

        disk.changed(key)

        if (recovered == true) refused(error)
    }

    private suspend fun settle(key: String, sent: CardPrint, result: ApiResult<CardPrint>) {
        if (result is ApiResult.Error && result.retryPrint) return

        disk.access {
            val kept = saved(key)?.takeIf { it.print.local == sent.local } ?: return@access false

            when (result) {
                is ApiResult.Success -> {
                    // The local recipe remembers who chose the picture. The print API carries only what draws it.
                    val print = result.data.copy(local = sent.local, recipe = sent.recipe,
                        photo = sent.photo ?: result.data.photo)

                    saveCard(key, kept.copy(print = print))
                }
                is ApiResult.Error -> recover(key, kept, result)
            }

            true
        }?.takeIf { it } ?: return

        disk.changed(key)

        if (result is ApiResult.Error) refused(result)
    }

    private fun CardFiles.recover(key: String, kept: StoredCard, error: ApiResult.Error) {
        if (error.isGone) retire(key, kept) else saveCard(key, kept.copy(refused = error.code))
    }

    private fun CardFiles.retire(key: String, stored: StoredCard?): Boolean {
        val draft = pending(key)
        val passage = CardKeys.passageKey(draft?.passage ?: stored?.passage)
        val work = draft?.draft ?: stored?.takeIf { it.pending }?.print?.draft

        if (work != null && passage != null) saveDraft(passage, work)

        when {
            stored == null -> Unit
            stored.pending && passage == null -> saveCard(key, stored.copy(refused = HTTP_NOT_FOUND))
            else -> card(key).remove()
        }

        if (passage != null && draft != null) draft(key).remove()

        return work != null
    }

    private fun unavailable() = ApiResult.Error(null, "Print unavailable")
}
