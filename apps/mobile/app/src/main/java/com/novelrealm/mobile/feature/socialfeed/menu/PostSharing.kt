package com.novelrealm.mobile.feature.socialfeed.menu

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.activity.photos
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.viewer.rememberDownload
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class PostSharing(val share: (SocialPostResponse) -> Unit, val save: (SocialPostResponse) -> Unit)

/** Words go to Android as text, photos at full size, and a card to the same sheet as in the viewer. */
private class PostSender(
    private val context: Context,
    private val scope: CoroutineScope,
    private val navigation: FeedNavigation,
    private val say: (UiText) -> Unit,
) {
    fun share(post: SocialPostResponse) {
        ShownCard.of(post)?.let { return navigation.shareCard(it) }

        if (!post.downloadable) return open(textIntent(post))

        scope.launch {
            navigation.share(post)?.let(::open) ?: say(UiText.Resource(R.string.ui_post_share_failed_message))
        }
    }

    private fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            say(UiText.Resource(R.string.feed_no_share_target_message))
        }
    }

    private fun textIntent(post: SocialPostResponse): Intent {
        val content = post.content
        val words = listOfNotNull(content?.text ?: content?.reviewText, content?.gif?.url).joinToString("\n")
        val text = post.author.identity.pseudo?.let { signature ->
            UiText.Resource(R.string.feed_share_post_text, listOf(words, signature)).resolve(context)
        } ?: words

        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

        return Intent.createChooser(send, null)
    }
}

@Composable
internal fun rememberPostSharing(navigation: FeedNavigation, say: (UiText) -> Unit): PostSharing {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = rememberUpdatedState(say)
    val save = rememberPostDownload(navigation, say)

    return remember(context, scope, navigation, save) {
        val sender = PostSender(context, scope, navigation) { current.value(it) }

        PostSharing(sender::share, save)
    }
}

private val pendingPost = Saver<SocialPostResponse?, String>(
    save = { post -> post?.let { bookRefJson.encodeToString(it) } },
    restore = { bookRefJson.decodeFromString<SocialPostResponse>(it) },
)

@Composable
private fun rememberPostDownload(navigation: FeedNavigation, say: (UiText) -> Unit): (SocialPostResponse) -> Unit {
    val scope = rememberCoroutineScope()
    val haptics = rememberNrHaptics()
    var pending by rememberSaveable(stateSaver = pendingPost) { mutableStateOf(null) }
    val download = rememberDownload(filename = {
        pending?.takeIf { it.content?.photos.orEmpty().size <= 1 }
            ?.let { CardMediaRepository.filename(it.book?.chapterNumber) }
    }, cancel = { pending = null }) { document ->
        val post = pending ?: return@rememberDownload
        pending = null

        scope.launch {
            navigation.save(post, document)?.let(say) ?: haptics.confirm()
        }
    }

    return remember(download) {
        { post ->
            pending = post
            download()
        }
    }
}
