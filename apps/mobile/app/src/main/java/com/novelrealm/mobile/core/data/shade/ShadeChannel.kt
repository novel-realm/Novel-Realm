package com.novelrealm.mobile.core.data.shade

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationChannelGroupCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.NotificationManagerCompat.IMPORTANCE_DEFAULT
import androidx.core.app.NotificationManagerCompat.IMPORTANCE_HIGH
import androidx.core.app.NotificationManagerCompat.IMPORTANCE_LOW
import androidx.core.app.NotificationManagerCompat.IMPORTANCE_NONE
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.language.localized
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup.FOLLOWERS
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup.LIBRARY
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup.MESSAGES
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup.PUBLICATIONS

/**
 * The groups of the channels, in the order of the settings. Android sorts them by [id] in its own settings, and never
 * moves a channel out of the group it was given: an id stays as it is.
 */
enum class ShadeChannelGroup(val id: String, @StringRes val title: Int) {
    LIBRARY("1_library", R.string.settings_library_title),
    PUBLICATIONS("2_publications", R.string.notification_group_publications_title),
    FOLLOWERS("3_followers", R.string.member_followers_tab_label),
    MESSAGES("4_messages", R.string.messages_mailbox_title),
}

/** Every channel of the app under its [group], in the order of the settings, which is not that of the names. */
enum class ShadeChannel(val id: String, val group: ShadeChannelGroup, @StringRes val title: Int, val importance: Int) {
    NEW_CHAPTERS("library_new_chapters", LIBRARY, R.string.notification_channel_chapters_title, IMPORTANCE_DEFAULT),
    LIBRARY_PROGRESS("library_update_progress", LIBRARY, R.string.notification_library_progress_channel_title,
        IMPORTANCE_LOW),
    LIBRARY_ERRORS("library_update_errors", LIBRARY, R.string.notification_library_errors_channel_title,
        IMPORTANCE_LOW),
    DOWNLOAD_PROGRESS("downloader_progress", LIBRARY, R.string.notification_downloads_channel_title, IMPORTANCE_LOW),
    DOWNLOAD_ERRORS("downloader_error", LIBRARY, R.string.notification_download_errors_channel_title, IMPORTANCE_LOW),
    LINK_LANE("link_lane", LIBRARY, R.string.notification_link_lane_channel_title, IMPORTANCE_LOW),
    EXTENSION_UPDATES("extension_updates", LIBRARY, R.string.notification_extension_updates_channel_title,
        IMPORTANCE_DEFAULT),

    MENTION("mention", PUBLICATIONS, R.string.notification_channel_mention_title, IMPORTANCE_HIGH),
    COMMENT_REPLY("social", PUBLICATIONS, R.string.notification_channel_social_title, IMPORTANCE_HIGH),
    REACTION("reactions", PUBLICATIONS, R.string.notification_channel_reactions_title, IMPORTANCE_DEFAULT),
    FOLLOWED_POST("followed_post", PUBLICATIONS, R.string.notification_channel_followed_post_title,
        IMPORTANCE_DEFAULT),
    POST_REPLY("post_reply", PUBLICATIONS, R.string.notification_channel_post_reply_title, IMPORTANCE_HIGH),
    POST_LIKE("post_like", PUBLICATIONS, R.string.notification_channel_post_like_title, IMPORTANCE_DEFAULT),

    NEW_FOLLOWER("new_follower", FOLLOWERS, R.string.notification_channel_new_follower_title, IMPORTANCE_DEFAULT),
    FOLLOW_REQUEST("follow_request", FOLLOWERS, R.string.notification_channel_follow_request_title,
        IMPORTANCE_DEFAULT),
    FOLLOW_REQUEST_ACCEPTED("follow_request_accepted", FOLLOWERS,
        R.string.notification_channel_follow_request_accepted_title, IMPORTANCE_DEFAULT),

    DIRECT_MESSAGE("direct_messages", MESSAGES, R.string.notification_channel_direct_title, IMPORTANCE_HIGH),
    DM_REACTION("dm_reaction", MESSAGES, R.string.notification_channel_dm_reaction_title, IMPORTANCE_DEFAULT),
    DM_REQUEST("dm_request", MESSAGES, R.string.notification_channel_dm_request_title, IMPORTANCE_HIGH),
    DM_ACCEPTED("dm_accepted", MESSAGES, R.string.notification_channel_dm_accepted_title, IMPORTANCE_DEFAULT),
}

/**
 * Creates [channels] with their groups, or names them again in the app's language, Android keeping the names they were
 * created with. What the member set stays, and a channel an earlier version left without a group joins its own.
 */
internal fun createShadeChannels(context: Context, channels: Collection<ShadeChannel>) {
    val manager = NotificationManagerCompat.from(context)
    val localized = context.localized()

    manager.createNotificationChannelGroupsCompat(channels.map { it.group }.distinct().map { group ->
        NotificationChannelGroupCompat.Builder(group.id).setName(localized.getString(group.title)).build()
    })

    manager.createNotificationChannelsCompat(channels.map { channel ->
        NotificationChannelCompat.Builder(channel.id, channel.importance)
            .setName(localized.getString(channel.title))
            .setGroup(channel.group.id)
            .build()
    })
}

/** The ids of the groups the member turned off, which leaves the importance of their channels as it was. */
internal fun NotificationManagerCompat.groupsOff(): Set<String> =
    notificationChannelGroupsCompat.filter { it.isBlocked }.mapTo(mutableSetOf()) { it.id }

/** Whether the channel shows what is posted on it, [groupsOff] being the groups turned off. */
internal fun NotificationChannelCompat.isOn(groupsOff: Set<String>): Boolean =
    importance != IMPORTANCE_NONE && group !in groupsOff
