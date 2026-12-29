package com.novelrealm.mobile.feature.messages.sharing

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelrealm.client.model.CardRatio
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.library.toggle.BookLibrary
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.favorite.FavoriteDialog
import com.novelrealm.mobile.core.ui.favorite.FavoriteEvents

@Immutable
data class MessageCardNavigation(
    val printQuote: suspend (MessageShareResponse, Boolean, String?, Int) -> Bitmap?,
    val printPost: suspend (SocialPostResponse, Int) -> Bitmap?,
    val events: (BookLibrary) -> FavoriteEvents,
    val library: (CommunityNovel) -> BookLibraryAction? = { null },
    val previewRatio: CardRatio? = null,
)

@Composable
internal fun MessageCardNavigation.withLibrary(books: BookLibrary?): MessageCardNavigation {
    if (books == null) return this

    val works by books.favoriteWorks.collectAsStateWithLifecycle(null)
    val prompt by books.prompt.collectAsStateWithLifecycle()
    val actions = remember(books, events) { events(books) }

    FavoriteDialog(prompt.question, actions)

    return remember(this, books, works) { copy(library = { book -> books.action(book, works) }) }
}
