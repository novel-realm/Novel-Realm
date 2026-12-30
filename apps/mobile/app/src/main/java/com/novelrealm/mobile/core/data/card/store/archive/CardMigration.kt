package com.novelrealm.mobile.core.data.card.store.archive

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.prints.styles.StyleBook
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.cards.CardSettings
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.CardKeys
import com.novelrealm.mobile.core.data.card.store.files.DraftCopy
import com.novelrealm.mobile.core.data.card.store.files.StoredCard
import com.novelrealm.mobile.core.data.card.store.files.atomicWrite
import com.novelrealm.mobile.core.data.card.store.files.record
import com.novelrealm.mobile.core.data.card.store.files.recipeJson
import com.novelrealm.mobile.core.data.card.store.files.replace
import com.novelrealm.mobile.core.data.composer.decoded
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
private data class Archive(
    val schema: Int = ARCHIVE_SCHEMA,
    val lastLook: JsonElement? = null,
    val looks: List<JsonElement> = emptyList(),
    val cards: Map<String, JsonElement> = emptyMap(),
    val drafts: Map<String, JsonElement> = emptyMap(),
)

internal class CardMigration(private val files: CardFiles, private val name: (Int) -> String) {
    private var marked = false

    fun run() {
        val partial = File(files.root, "archive-restored")

        if (partial.exists()) return

        val archive = files.archive.record<Archive>()?.takeIf { it.schema == ARCHIVE_SCHEMA } ?: return

        val cards = transfer(archive.cards, draft = false)
        val drafts = transfer(archive.drafts, draft = true)
        val settings = transferSettings(archive)

        if (cards && drafts && settings) files.archive.delete()
        else partial.createNewFile()
    }

    private fun transferSettings(archive: Archive): Boolean {
        val last = archive.lastLook?.let(::look)
        val styles = archive.looks.mapIndexedNotNull { index, old ->
            val saved = look(old) ?: return@mapIndexedNotNull null

            SavedStyle(UUID.randomUUID().toString(), name(archive.looks.size - index), saved)
        }

        if (!files.settings.exists()) {
            files.settings.replace(CardSettings(last, marked = marked))
        }

        if (!files.styles.exists()) files.styles.replace(styles.reversed().fold(StyleBook(), StyleBook::add))

        return (archive.lastLook == null || last != null) && archive.looks.size == styles.size
    }

    private fun look(value: JsonElement) = decoded { recipeJson.decodeFromJsonElement<FormerLook>(value).look() }

    private fun transfer(entries: Map<String, JsonElement>, draft: Boolean): Boolean {
        var complete = true

        for ((oldKey, value) in entries) {
            val key = CardKeys.fromArchive(oldKey)
            val content = decoded { recipeJson.decodeFromJsonElement<FormerCard>(value).draft() }

            if (key == null || content == null) complete = false
            else transfer(key, content, draft)
        }

        return complete
    }

    private fun transfer(key: String, content: CardDraft, draft: Boolean) {
        if (content.recipe.words.marks.isNotEmpty()) marked = true

        content.photo?.let(::preserve)

        val target = if (draft) files.draft(key) else files.card(key)

        if (target.exists()) return

        if (draft) target.replace(DraftCopy(content))
        else target.replace(StoredCard(CardPrint(recipe = content.recipe, photo = content.photo)))
    }

    private fun preserve(key: String) {
        val source = files.original(key)?.takeUnless { it.parentFile == files.photos } ?: return

        File(files.photos, source.name).atomicWrite { out -> source.inputStream().use { it.copyTo(out) } }
    }
}
