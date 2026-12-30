package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.dressing.decorated
import com.novelrealm.mobile.core.data.card.dressing.fitted
import com.novelrealm.mobile.core.data.card.dressing.keeping
import com.novelrealm.mobile.core.data.card.dressing.mixed
import com.novelrealm.mobile.core.data.card.dressing.onto
import com.novelrealm.mobile.core.data.card.dressing.penned
import com.novelrealm.mobile.core.data.card.dressing.picturing
import com.novelrealm.mobile.core.data.card.dressing.reshaped
import com.novelrealm.mobile.core.data.card.dressing.restored
import com.novelrealm.mobile.core.data.card.dressing.rewritten
import com.novelrealm.mobile.core.data.card.dressing.shown
import com.novelrealm.mobile.core.data.card.dressing.textured
import com.novelrealm.mobile.core.data.card.dressing.voiced
import com.novelrealm.mobile.core.data.card.dressing.wear
import com.novelrealm.mobile.core.data.card.dressing.withinPrint
import com.novelrealm.mobile.core.data.card.dressing.worn
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import kotlin.random.Random

/** The photo of a picture chosen before stays at hand while the card wears another. */
internal fun CardDraft.edited(edit: CardEdit, base: CardBase): CardDraft =
    CardDraft(recipe.edited(edit, base), (edit as? SceneEdit.Picture)?.photo ?: photo)

internal fun CardRecipe.edited(edit: CardEdit, base: CardBase): CardRecipe = when (edit) {
    is LookEdit -> copy(look = look.edited(edit, base.style), moved = moved.after(edit))
    is WordEdit -> worded(edit, base.passage)
    is SceneEdit -> staged(edit, base)
}

private fun CardLook.edited(edit: LookEdit, style: CardLook): CardLook = when (edit) {
    is LookEdit.Tint -> edit.target.on(this, edit.color)
    is LookEdit.Level -> edit.target.set(this, edit.value)
    is LookEdit.Face -> edit.face.turned(this)
    is LookEdit.Voice -> voiced(edit.voice)
    is LookEdit.Matter -> textured(edit.matter)
    is LookEdit.Frame -> copy(frame = edit.frame)
    is LookEdit.Decor -> decorated(edit.decor, style)
    is LookEdit.Glow -> copy(glow = edit.glow)
    is LookEdit.Align -> copy(align = edit.align)
    is LookEdit.Place -> copy(place = edit.place)
    is LookEdit.Signature -> copy(signature = edit.signature)
}

/** Choosing a place takes back what a finger had moved. */
private fun CardMoves.after(edit: LookEdit): CardMoves = when (edit) {
    is LookEdit.Align -> copy(textX = 0)
    is LookEdit.Place -> copy(textY = 0)
    is LookEdit.Signature -> copy(creditX = 0, creditY = 0)
    else -> this
}

private fun CardRecipe.worded(edit: WordEdit, passage: String): CardRecipe = when (edit) {
    is WordEdit.Keep -> copy(words = words.keeping(edit.range, passage))
    is WordEdit.Correct -> copy(words = words.rewritten(edit.text, passage))
    is WordEdit.Mark -> copy(words = words.penned(edit.range, edit.pen, words.worn(passage, look)))
    is WordEdit.Note -> copy(credits = credits.copy(note = edit.text.fitted(CardCredits.MAX_NOTE)))
    is WordEdit.Credit -> credited(edit.line)
    WordEdit.Restore -> copy(words = words.restored())
}

/** A line shown again on a card without a signature brings one. */
private fun CardRecipe.credited(line: CreditLine): CardRecipe {
    val shown = line.turned(credits)
    val hidden = look.signature == CardSignature.NONE && line.of(shown)

    return copy(credits = shown, look = if (hidden) look.copy(signature = CardSignature.LEFT) else look)
}

private fun CardRecipe.staged(edit: SceneEdit, base: CardBase): CardRecipe = when (edit) {
    is SceneEdit.Dress -> wear(base.limits.dress(edit.look), edit.painting)
    is SceneEdit.Mix -> mixed(words.shown(base.passage), base.limits, Random(edit.seed))
    is SceneEdit.Ground -> onto(edit.ground, base.style)
    is SceneEdit.Picture -> picturing(edit.picture, base.ground, base.style)
    is SceneEdit.Shape -> reshaped(edit.ratio)
    is SceneEdit.Move -> copy(moved = edit.moves.withinPrint())
    is SceneEdit.Aim -> copy(picture = picture.copy(panX = edit.panX, panY = edit.panY, zoom = edit.zoom))
}
