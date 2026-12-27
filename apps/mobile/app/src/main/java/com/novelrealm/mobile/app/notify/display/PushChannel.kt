package com.novelrealm.mobile.app.notify.display

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.notification.DeviceChannels

/**
 * The channels of the app in the settings of Android, where the user turns each [kind] of notification off. Their ids
 * are the server's: it skips a phone whose channel is off. [publicText] is what a secure lock screen shows, without
 * the names the notification carries.
 */
enum class PushChannel(val id: String, val kind: NoticeKind, @StringRes val title: Int, val importance: Int,
    @StringRes val publicText: Int) {
    DIRECT("direct_messages", NoticeKind.DIRECT_MESSAGE, R.string.notification_channel_direct_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_direct_generic_title),
    SOCIAL("social", NoticeKind.COMMENT_REPLY, R.string.notification_channel_social_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_unknown_title),
    REACTIONS("reactions", NoticeKind.REACTION, R.string.notification_channel_reactions_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    DM_REQUEST("dm_request", NoticeKind.DM_REQUEST, R.string.notification_channel_dm_request_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_direct_generic_title),
    DM_ACCEPTED("dm_accepted", NoticeKind.DM_ACCEPTED, R.string.notification_channel_dm_accepted_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    DM_REACTION("dm_reaction", NoticeKind.DM_REACTION, R.string.notification_channel_dm_reaction_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    MENTION("mention", NoticeKind.MENTION, R.string.notification_channel_mention_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_unknown_title),
    NEW_FOLLOWER("new_follower", NoticeKind.NEW_FOLLOWER, R.string.notification_channel_new_follower_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    FOLLOW_REQUEST("follow_request", NoticeKind.FOLLOW_REQUEST, R.string.notification_channel_follow_request_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    FOLLOW_REQUEST_ACCEPTED("follow_request_accepted", NoticeKind.FOLLOW_REQUEST_ACCEPTED,
        R.string.notification_channel_follow_request_accepted_title, NotificationManagerCompat.IMPORTANCE_DEFAULT,
        R.string.notification_unknown_title),
    FOLLOWED_POST("followed_post", NoticeKind.FOLLOWED_POST, R.string.notification_channel_followed_post_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    POST_LIKE("post_like", NoticeKind.POST_LIKE, R.string.notification_channel_post_like_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    POST_REPLY("post_reply", NoticeKind.POST_REPLY, R.string.notification_channel_post_reply_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_unknown_title),
}

/** A notice of a kind this app does not know rings as a reply does. */
internal fun channelOf(kind: NoticeKind): PushChannel = PushChannel.entries.firstOrNull { it.kind == kind.preference }
    ?: PushChannel.SOCIAL

/** The channel of the new chapters the server used to push, which the library update's own channel replaced. */
private const val RETIRED_CHAPTERS_CHANNEL = "chapters"

/** Creating a channel again changes nothing the user set: Android keeps their importance. */
fun createPushChannels(context: Context) {
    val channels = PushChannel.entries.map { channel ->
        NotificationChannelCompat.Builder(channel.id, channel.importance)
            .setName(context.getString(channel.title))
            .build()
    }

    val manager = NotificationManagerCompat.from(context)

    manager.createNotificationChannelsCompat(channels)
    manager.deleteNotificationChannel(RETIRED_CHAPTERS_CHANNEL)
}

/** What the user lets through, as the server is told; a channel not created yet counts as on. */
fun deviceChannels(context: Context): DeviceChannels {
    val manager = NotificationManagerCompat.from(context)

    val disabled = manager.notificationChannelsCompat
        .filter { it.importance == NotificationManagerCompat.IMPORTANCE_NONE }
        .map { it.id }.toSet()

    return DeviceChannels(
        notificationsEnabled = manager.areNotificationsEnabled(),
        disabled = PushChannel.entries.filter { it.id in disabled }.mapTo(mutableSetOf()) { it.kind },
    )
}

internal fun DeviceChannels.allows(channel: PushChannel): Boolean = notificationsEnabled && channel.kind !in disabled
