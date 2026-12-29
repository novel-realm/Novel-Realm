package com.novelrealm.mobile.feature.socialfeed.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.library.toggle.BookLibrary
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.activity.ArticleEvents
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.favorite.FavoriteDialog
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation

internal data class PostCommands(
    val reveal: () -> Unit,
    val react: () -> Unit,
    val showLikes: (postId: Long, count: Long) -> Unit,
    val reply: () -> Unit,
    val menu: () -> Unit,
    val open: (() -> Unit)? = null,
)

internal class PostLinks(
    val navigation: FeedNavigation,
    val sharing: PostSharing,
    private val haptics: NrHaptics,
    private val library: (CommunityNovel) -> BookLibraryAction?,
) {
    fun events(post: SocialPostResponse, commands: PostCommands): ArticleEvents {
        val novel = post.book?.let { CommunityNovel(it.novelId, it.novelRef) }

        return ArticleEvents(
            author = { navigation.member(post.author.id) },
            member = navigation.member,
            book = { novel?.let(navigation.novel) },
            library = novel?.let(library),
            media = { index -> navigation.media(post, index) },
            reveal = commands.reveal,
            react = commands.react,
            onShowLikes = commands.showLikes,
            open = commands.open,
            menu = {
                haptics.longPress()
                commands.menu()
            },
            card = { width -> navigation.printCard(post, width) },
            reply = commands.reply,
            share = { sharing.share(post) },
            send = { navigation.send(post) },
        )
    }
}

@Composable
internal fun rememberPostLinks(navigation: FeedNavigation, books: BookLibrary?, say: (UiText) -> Unit): PostLinks {
    val haptics = rememberNrHaptics()
    val sharing = rememberPostSharing(navigation, say)
    val works = books?.favoriteWorks?.collectAsStateWithLifecycle(null)?.value

    return remember(navigation, sharing, haptics, works, books) {
        PostLinks(navigation, sharing, haptics) { books?.action(it, works) }
    }
}

@Composable
internal fun PostLibraryDialog(books: BookLibrary?, navigation: FeedNavigation) {
    if (books == null) return

    val prompt by books.prompt.collectAsStateWithLifecycle()
    val events = remember(books, navigation) {
        books.events(navigation.localNovel, navigation.migrate, navigation.editCategories)
    }

    FavoriteDialog(prompt.question, events)
}
