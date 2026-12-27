package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.bookcard.BookHeading
import com.novelrealm.mobile.core.ui.bookcard.BookPlacement
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction

/** The [post] in small, inside a message: its author, three lines of its words, its book and what it carries. */
@Composable
internal fun CompactPost(post: SocialPostResponse, media: PostMediaActions, library: BookLibraryAction?,
    veil: NrVeilReason?) {
    val author = post.author.identity
    val colors = materialAppearance().colors

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(author, NrSpace.xxl)
            NrText(NrTextRole.Item, author.displayName(), Modifier.weight(1f, fill = false),
                NrTextOptions(color = colors.ink, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
            PostTime(post, null)
        }

        if (veil == null) PostWords(post, media, PostFormat.Message, Modifier.padding(top = NrSpace.sm))

        post.rememberArticleHeading(veil)?.let { heading ->
            BookHeading(heading, BookPlacement.Message(library, embedded = true),
                Modifier.padding(top = NrLayout.resultPadding))
        }

        if (veil == null) PostAttachment(post, media, PostFormat.Message)
    }
}
