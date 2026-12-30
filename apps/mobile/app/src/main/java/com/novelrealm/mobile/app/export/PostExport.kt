package com.novelrealm.mobile.app.export

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.export.CardExport
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.gallery.viewer.GalleryNavigation
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation

/** What leaves a post without opening it: its card, by [cards], or all its [images]. */
class PostExport(internal val cards: CardExport, internal val images: GalleryNavigation.PostExport) {
    /** Saves what [post] shows; says why when it could not. */
    internal suspend fun save(post: SocialPostResponse, document: Uri?): UiText? {
        val card = CardSource.of(post)

        return when {
            card != null -> cards.download(card, document)
            images.save(post, document) -> null
            else -> UiText.Resource(R.string.ui_image_download_failed_message)
        }
    }
}

/** The activity, which has the repositories of the app. */
interface PostExportOwner {
    val postExport: PostExport
}

@Composable
internal fun postExport(): PostExport {
    val owner = checkNotNull(LocalActivity.current as? PostExportOwner)

    return remember(owner) { owner.postExport }
}

/** The Fil, able to share and save what its posts show. */
@Composable
internal fun FeedNavigation.exporting(): FeedNavigation {
    val export = postExport()

    return remember(this, export) { copy(share = export.images::share, save = export::save) }
}
