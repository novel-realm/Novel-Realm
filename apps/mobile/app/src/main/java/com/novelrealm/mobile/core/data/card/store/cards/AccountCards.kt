package com.novelrealm.mobile.core.data.card.store.cards

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.CardKeys
import com.novelrealm.mobile.core.data.card.store.files.drop
import com.novelrealm.mobile.core.data.card.store.files.keep
import com.novelrealm.mobile.core.data.card.store.files.preferences
import com.novelrealm.mobile.core.data.card.store.files.replace
import com.novelrealm.mobile.core.data.card.store.files.reopen
import com.novelrealm.mobile.core.data.card.store.files.resume
import com.novelrealm.mobile.core.data.card.store.files.saveDraft
import com.novelrealm.mobile.core.data.card.store.files.styles
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.network.ApiResult

internal class AccountCards(
    private val disk: CardDisk,
    private val print: suspend (CardPassage, CardDraft) -> ApiResult<CardPrint>,
    private val schedule: (Long) -> Unit,
) : CardStore {
    private val saving = KeyedLocks<Long?>()

    override val preferences = disk.observe(CardDisk.SETTINGS) {
        disk.access { preferences().preferences(styles()) } ?: CardPreferences()
    }

    override fun card(quoteId: Long) = disk.observe(quoteId.toString()) {
        disk.access {
            val print = saved(quoteId.toString())?.print ?: return@access null
            val file = print.local?.takeIf { image(it).isFile }

            print.copy(local = file).takeIf { file != null || it.imageUrl != null }
        }
    }

    override fun draft(quoteId: Long) = disk.observe(quoteId.toString()) {
        disk.access {
            val key = quoteId.toString()

            pending(key)?.takeUnless { it.revision == saved(key)?.dismissed }?.draft
        }
    }

    override suspend fun open(quoteId: Long?, passage: CardPassage, remote: CardPrint?): CardDraft = disk.access {
        val keys = CardKeys.of(quoteId, passage)
        val local = saved(keys.current)?.print ?: saved(keys.passage)?.print

        val draft = resume(keys) ?: reopen(local, remote) ?: CardDraft(preferences().preferences(styles()).start)

        draft.forPassage(passage.original)
    } ?: CardDraft(CardPreferences().start)

    override suspend fun save(quoteId: Long?, passage: CardPassage, draft: CardDraft): ApiResult<CardPrint> =
        saving.withLock(quoteId) {
            val rendered = print(passage, draft)

            if (rendered is ApiResult.Success) {
                val saved = disk.access { keep(CardKeys.of(quoteId, passage), rendered.data) }

                if (saved == null) return@withLock ApiResult.Error(null, "Cannot save card")

                disk.changed(CardDisk.SETTINGS)
                quoteId?.let {
                    disk.changed(it.toString())
                    schedule(it)
                }
            }

            rendered
        }

    override suspend fun writeDraft(quoteId: Long?, passage: CardPassage, draft: CardDraft): Boolean =
        edit(quoteId, passage) { keys ->
            if (saved(keys.current)?.print?.draft == draft) drop(keys)
            else saveDraft(keys.current, draft, keys.passage)
        }

    override suspend fun dropDraft(quoteId: Long?, passage: CardPassage): Boolean = edit(quoteId, passage) { drop(it) }

    override suspend fun picked(color: CardColor) = remember { it.picked(color) }

    override suspend fun marked() = remember { it.copy(marked = true) }

    private suspend fun remember(change: (CardSettings) -> CardSettings) {
        disk.access {
            val before = preferences()
            val next = change(before)

            if (next != before) settings.replace(next)
        }

        disk.changed(CardDisk.SETTINGS)
    }

    private suspend fun edit(id: Long?, source: CardPassage, action: CardFiles.(CardKeys) -> Unit): Boolean =
        saving.withLock(id) {
            disk.access { action(CardKeys.of(id, source)) } ?: return@withLock false

            id?.let { disk.changed(it.toString()) }

            true
        }
}
