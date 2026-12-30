package com.novelrealm.mobile.core.data.card.store.session

import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.record
import com.novelrealm.mobile.core.data.card.store.files.remove
import com.novelrealm.mobile.core.data.card.store.files.replace
import com.novelrealm.mobile.core.network.ApiResult
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
internal data class CardProblem(val code: Int?, val reason: String?, val id: String = UUID.randomUUID().toString())

internal class CardProblems(private val disk: CardDisk) {
    private val file = File(disk.files.root, "problem.json")

    val pending = disk.observe(file.name) { disk.access { file.record<CardProblem>() } }

    suspend fun report(error: ApiResult.Error) {
        disk.access { file.replace(CardProblem(error.code, error.reason)) }
        disk.changed(file.name)
    }

    suspend fun dismiss(id: String) {
        disk.access {
            if (file.record<CardProblem>()?.id == id) file.remove()
        }

        disk.changed(file.name)
    }
}
