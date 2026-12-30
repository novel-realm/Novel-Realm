package com.novelrealm.mobile.core.data.card.prints.styles

import com.novelrealm.client.api.CardStyleApi
import com.novelrealm.client.model.CardStyleRequest
import com.novelrealm.client.model.CardStyleResponse
import com.novelrealm.client.model.UpdateCardStyleRequest
import com.novelrealm.mobile.core.data.card.prints.delivery.retryPrint
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.store.session.CardProblems
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.replace
import com.novelrealm.mobile.core.data.card.store.files.styles
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.network.safeApiCall
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class StyleDelivery(private val disk: CardDisk, private val api: CardStyleApi) {
    private val problems = CardProblems(disk)
    private val sending = Mutex()

    suspend fun sync(): Boolean = sending.withLock {
        while (disk.active) {
            val book = disk.access { styles() } ?: return false
            val change = book.changes.firstOrNull() ?: return refresh(book)

            if (!deliver(change, book.remoteIds[change.id])) return false
        }

        true
    }

    private suspend fun deliver(change: StyleChange, number: Long?): Boolean {
        val answer = send(change, number)

        if (answer is ApiResult.Error) {
            if (answer.retryPrint) return false

            if (!change.delete || !answer.isGone) problems.report(answer)
        }

        return disk.access {
            val latest = styles()
            styles.replace(latest.sent(change, answer.dataOrNull()))
        } != null
    }

    private suspend fun refresh(before: StyleBook): Boolean {
        val result = safeApiCall { api.list().map { it.stored() } }

        if (result is ApiResult.Error) return !result.isTransient

        val fresh = before.refreshed(result.dataOrNull().orEmpty())

        val stored = fresh == before || disk.access {
            if (styles() == before) styles.replace(fresh)
            true
        } == true

        if (stored && fresh != before) {
            disk.changed(CardDisk.STYLES)
            disk.changed(CardDisk.SETTINGS)
        }

        return stored
    }

    private suspend fun send(change: StyleChange, number: Long?): ApiResult<Long?> = safeApiCall {
        val create = change.create

        when {
            create != null -> api.create(CardStyleRequest(create.first, create.look.cardFields(), create.name,
                UUID.fromString(change.client), create.painting)).id
            number == null -> null
            change.delete -> {
                api.delete(number)
                null
            }
            else -> api.update(number, UpdateCardStyleRequest(first = change.first, name = change.name,
                clientId = change.client?.let(UUID::fromString))).id
        }
    }

    private fun CardStyleResponse.stored() =
        RemoteStyle(id, SavedStyle(id.toString(), name, look.cardFields(), painting, first))
}
