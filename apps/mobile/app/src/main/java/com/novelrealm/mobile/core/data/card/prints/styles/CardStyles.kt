package com.novelrealm.mobile.core.data.card.prints.styles

import com.novelrealm.mobile.core.data.card.dressing.still
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.replace
import com.novelrealm.mobile.core.data.card.store.files.styles
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.map
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
data class SavedStyle(
    val id: String,
    val name: String,
    val look: CardLook,
    val painting: String? = null,
    val first: Boolean = false,
)

/** A saved look can be worn on another picture at any framing. Prefer the style just chosen among existing twins. */
internal fun CardRecipe.matchingStyle(styles: List<SavedStyle>): SavedStyle? {
    val matches = styles.filter { still(it.look) }

    return matches.find { it.id == look.style } ?: matches.firstOrNull()
}

class CardStyles internal constructor(
    private val disk: CardDisk,
    private val name: (Int) -> String,
    private val schedule: () -> Unit,
) {
    val styles = disk.observe(CardDisk.STYLES) { disk.access { styles().styles }.orEmpty() }

    suspend fun keep(recipe: CardRecipe): ApiResult<SavedStyle> = edit { book ->
        if (recipe.matchingStyle(book.styles) != null) return@edit book

        val id = UUID.randomUUID().toString()
        val number = book.styles.maxOfOrNull { number(it.name) } ?: 0
        val painting = recipe.picture.painting?.takeIf { recipe.picture.source == PictureSource.PAINTING }

        book.add(SavedStyle(id, name(number + 1), recipe.look, painting))
    }.map { checkNotNull(recipe.matchingStyle(it.styles)) }

    suspend fun rename(id: String, name: String): ApiResult<Unit> {
        val trimmed = name.trim()

        if (trimmed.isEmpty() || trimmed.length > NAME_LIMIT) {
            return ApiResult.Error(HTTP_BAD_REQUEST, "", reason = "CARD_STYLE_NAME")
        }

        return change(id) { it.rename(id, trimmed) }
    }

    suspend fun chooseFirst(id: String?): ApiResult<Unit> = change(id) { it.choose(id) }

    suspend fun delete(id: String): ApiResult<Unit> = change(id) { it.remove(id) }

    suspend fun undo(style: SavedStyle, before: List<SavedStyle>): ApiResult<Unit> = edit { book ->
        if (book.styles.any { it.id == style.id }) book else book.add(style).orderedLike(before)
    }.map { }

    private fun number(text: String): Int {
        val n = text.substringAfterLast(' ').toIntOrNull() ?: return 0

        return if (n in 1 until Int.MAX_VALUE && name(n) == text) n else 0
    }

    private suspend fun change(id: String?, transform: (StyleBook) -> StyleBook) = edit { book ->
        if (id != null && book.styles.none { it.id == id }) null else transform(book)
    }.map { }

    private suspend fun edit(transform: (StyleBook) -> StyleBook?): ApiResult<StyleBook> {
        val result = disk.access {
            val before = styles()
            val next = transform(before)

            when {
                next == null -> ApiResult.Error(HTTP_NOT_FOUND, "", reason = "CARD_STYLE_NOT_FOUND")
                next.styles.size > LIMIT -> ApiResult.Error(HTTP_CONFLICT, "", reason = "CARD_STYLE_LIMIT")
                else -> {
                    if (next != before) styles.replace(next)

                    ApiResult.Success(next)
                }
            }
        } ?: return ApiResult.Error(null, "Cannot store style")

        if (result is ApiResult.Success) {
            disk.changed(CardDisk.STYLES)
            disk.changed(CardDisk.SETTINGS)
            schedule()
        }

        return result
    }

    companion object {
        const val NAME_LIMIT = 24
        const val LIMIT = 60
    }
}
