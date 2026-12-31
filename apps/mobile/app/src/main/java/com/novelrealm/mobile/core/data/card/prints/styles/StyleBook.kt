package com.novelrealm.mobile.core.data.card.prints.styles

import com.novelrealm.mobile.core.data.card.store.files.CARD_KEY
import java.util.UUID
import kotlinx.serialization.Serializable


@Serializable
internal data class StyleBook(
    val styles: List<SavedStyle> = emptyList(),
    val remoteIds: Map<String, Long> = emptyMap(),
    val changes: List<StyleChange> = emptyList(),
) {
    fun add(saved: SavedStyle): StyleBook {
        val style = saved.copy(look = saved.look.copy(style = saved.id))
        val change = StyleChange(style.id, create = style, client = UUID.randomUUID().toString())
        val others = if (style.first) styles.map { it.copy(first = false) } else styles

        return copy(styles = listOf(style) + others, changes = changes + change)
    }

    fun rename(id: String, name: String): StyleBook = copy(
        styles = styles.map { if (it.id == id) it.copy(name = name) else it },
        changes = changes + StyleChange(id, client = UUID.randomUUID().toString(), name = name),
    )

    fun choose(id: String?): StyleBook {
        val target = id ?: styles.find { it.first }?.id ?: return this

        return copy(
            styles = styles.map { it.copy(first = it.id == id) },
            changes = changes + StyleChange(target, client = UUID.randomUUID().toString(), first = id != null),
        )
    }

    fun remove(id: String) = copy(
        styles = styles.filterNot { it.id == id },
        changes = changes + StyleChange(id),
    )

    fun sent(change: StyleChange, remote: Long?): StyleBook {
        require(changes.first() == change)

        val ids = when {
            remote != null -> remoteIds + (change.id to remote)
            change.delete -> remoteIds - change.id
            else -> remoteIds
        }

        return copy(remoteIds = ids, changes = changes.drop(1))
    }

    fun refreshed(fresh: List<RemoteStyle>): StyleBook {
        if (changes.isNotEmpty()) return this

        val local = remoteIds.entries.associate { it.value to it.key }
        val ids = mutableMapOf<String, Long>()
        val received = fresh.map { (number, style) ->
            val key = local[number] ?: style.look.style.takeIf { it !in ids && CARD_KEY.matches(it) }
            val id = key ?: number.toString()

            ids[id] = number
            style.copy(id = id, look = style.look.copy(style = id))
        }

        return StyleBook(received, ids).orderedLike(styles)
    }

    /** The server gives a restored style a new number. Only unfamiliar styles belong at the front. */
    fun orderedLike(before: List<SavedStyle>): StyleBook {
        val order = before.mapIndexed { index, style -> style.id to index }.toMap()

        return copy(styles = styles.sortedBy { order[it.id] ?: -1 })
    }
}

internal data class RemoteStyle(val number: Long, val style: SavedStyle)

@Serializable
internal data class StyleChange(
    val id: String,
    val create: SavedStyle? = null,
    val client: String? = null,
    val name: String? = null,
    val first: Boolean? = null,
) {
    val delete: Boolean get() = create == null && first == null && name == null
}
