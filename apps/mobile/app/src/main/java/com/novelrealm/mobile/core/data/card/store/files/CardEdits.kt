package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.live
import com.novelrealm.mobile.core.data.card.prints.styles.StyleBook
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.cards.CardSettings
import java.io.File
import java.io.IOException

internal fun CardFiles.preferences(): CardSettings = settings.record<CardSettings>() ?: CardSettings()

internal fun CardFiles.styles(): StyleBook = styles.record<StyleBook>() ?: StyleBook()

internal fun CardFiles.saveCard(key: String, value: StoredCard) {
    if (saved(key) == null) card(key).preserve()

    card(key).replace(value)
}

internal fun CardFiles.saveDraft(key: String, value: CardDraft?, passage: String? = null) {
    val file = draft(key)

    if (pending(key) == null) file.preserve()

    if (value != null) file.replace(DraftCopy(value, passage = passage)) else file.remove()
}

internal fun CardFiles.keep(keys: CardKeys, print: CardPrint) {
    val recipe = requireNotNull(print.recipe)
    val oldDraft = pending(keys.current) ?: pending(keys.passage)

    settings.replace(preferences().copy(last = recipe.look))
    saveCard(keys.current, StoredCard(print, keys.passage, dismissed = oldDraft?.revision))
    drop(keys)

    if (keys.quote != null && saved(keys.passage) != null) card(keys.passage).remove()
}

internal fun CardFiles.reopen(local: CardPrint?, remote: CardPrint?): CardDraft? {
    val selected = local.live(remote)
    val key = selected?.photo?.takeIf(CARD_KEY::matches) ?: return selected?.draft
    val fallback = remote?.takeIf { it.id == selected.id }?.photo

    return if (fallback != null && !photo(key).isFile && original(key) == null) {
        selected.draft?.copy(photo = fallback)
    } else selected.draft
}

internal fun CardFiles.resume(keys: CardKeys): CardDraft? {
    val copy = saved(keys.current) ?: saved(keys.passage)
    val unsaved = pending(keys.current) ?: pending(keys.passage)

    return unsaved?.takeUnless { it.revision == copy?.dismissed }?.draft
}

internal fun CardFiles.drop(keys: CardKeys) {
    saveDraft(keys.current, null)

    if (keys.quote != null) saveDraft(keys.passage, null)
}

internal fun File.remove() {
    if (exists() && !delete()) throw IOException("Cannot remove card file")
}
