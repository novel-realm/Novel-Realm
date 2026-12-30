package com.novelrealm.mobile.core.data.card.prints.styles

import com.novelrealm.client.api.CardStyleApi
import com.novelrealm.client.model.CardStyleRequest
import com.novelrealm.client.model.CardStyleResponse
import com.novelrealm.client.model.UpdateCardStyleRequest
import java.io.IOException
import java.util.UUID

internal class StyleDeliveryFixtureTest : CardStyleApi {
    val rows = mutableMapOf<UUID, CardStyleResponse>()
    val edits = mutableListOf<UUID?>()
    var loseNextReply = false
    private var next = 0L

    override suspend fun list(): List<CardStyleResponse> = rows.values.toList().reversed()

    override suspend fun create(cardStyleRequest: CardStyleRequest): CardStyleResponse {
        val request = cardStyleRequest
        val row = rows.getOrPut(requireNotNull(request.clientId)) {
            if (request.first) clearFirst()

            CardStyleResponse(request.first, ++next, request.look, request.name, request.painting)
        }

        if (loseNextReply) {
            loseNextReply = false

            throw IOException("Lost response")
        }

        return row
    }

    override suspend fun delete(id: Long) {
        rows.entries.removeAll { it.value.id == id }
    }

    override suspend fun update(id: Long, updateCardStyleRequest: UpdateCardStyleRequest): CardStyleResponse {
        val request = updateCardStyleRequest
        edits += request.clientId

        if (request.first == true) clearFirst()

        val (key, old) = rows.entries.single { it.value.id == id }
        val changed = old.copy(name = request.name ?: old.name, first = request.first ?: old.first)

        rows[key] = changed

        return changed
    }

    private fun clearFirst() = rows.replaceAll { _, style -> style.copy(first = false) }
}
