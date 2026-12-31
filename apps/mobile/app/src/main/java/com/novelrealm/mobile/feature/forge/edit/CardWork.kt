package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft

private const val DEPTH = 50
private const val PAUSE = 900L

/**
 * A card being made, with the states before and after it. Edits of one [thread] that follow each other without a
 * [PAUSE] are one step.
 */
internal data class CardWork(
    val draft: CardDraft,
    private val past: List<CardDraft> = emptyList(),
    private val next: List<CardDraft> = emptyList(),
    private val thread: String? = null,
    private val at: Long = 0,
) {
    val canUndo: Boolean get() = past.isNotEmpty()

    val canRedo: Boolean get() = next.isNotEmpty()

    /** The last ground that showed a picture, the one a picture comes back on. */
    val ground: CardGround
        get() = draft.recipe.look.ground.takeIf { it.pictured } ?: draft.lastPicture.takeIf { it.pictured }
            ?: CardGround.COVER

    fun edited(draft: CardDraft, thread: String? = null, now: Long = 0): CardWork {
        val updated = if (draft.recipe.look.ground.pictured) draft else draft.copy(lastPicture = ground)
        val goesOn = thread != null && thread == this.thread && now - at in 0 until PAUSE

        return when {
            updated == this.draft -> if (goesOn) copy(at = now) else this
            goesOn -> copy(draft = updated, next = emptyList(), at = now)
            else -> CardWork(updated, (past + this.draft).takeLast(DEPTH), thread = thread, at = now)
        }
    }

    fun undone(): CardWork {
        val last = past.lastOrNull() ?: return this

        return CardWork(last, past.dropLast(1), listOf(draft) + next)
    }

    fun redone(): CardWork {
        val first = next.firstOrNull() ?: return this

        return CardWork(first, past + draft, next.drop(1))
    }
}
