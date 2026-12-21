package com.novelrealm.mobile.app.notify.display

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.novelrealm.mobile.core.data.notification.DeviceChannels
import com.novelrealm.mobile.R

/**
 * The channels of the app in the settings of Android, where the user turns each kind of notification off. Their ids
 * are the server's: it skips a phone whose channel is off. [publicText] is what a secure lock screen shows, without
 * the names the notification carries.
 */
enum class PushChannel(val id: String, @StringRes val title: Int, val importance: Int,
    @StringRes val publicText: Int) {
    DIRECT("direct_messages", R.string.notification_channel_direct_title, NotificationManagerCompat.IMPORTANCE_HIGH,
        R.string.notification_direct_generic_title),
    SOCIAL("social", R.string.notification_channel_social_title, NotificationManagerCompat.IMPORTANCE_HIGH,
        R.string.notification_unknown_title),
    REACTIONS("reactions", R.string.notification_channel_reactions_title, NotificationManagerCompat.IMPORTANCE_DEFAULT,
        R.string.notification_unknown_title),
    DM_REQUEST("dm_request", R.string.notification_channel_dm_request_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_direct_generic_title),
    DM_ACCEPTED("dm_accepted", R.string.notification_channel_dm_accepted_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    DM_REACTION("dm_reaction", R.string.notification_channel_dm_reaction_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    MENTION("mention", R.string.notification_channel_mention_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_unknown_title),
    NEW_FOLLOWER("new_follower", R.string.notification_channel_new_follower_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    FOLLOW_REQUEST("follow_request", R.string.notification_channel_follow_request_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    FOLLOW_REQUEST_ACCEPTED("follow_request_accepted", R.string.notification_channel_follow_request_accepted_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    POST_LIKE("post_like", R.string.notification_channel_post_like_title,
        NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_unknown_title),
    POST_REPLY("post_reply", R.string.notification_channel_post_reply_title,
        NotificationManagerCompat.IMPORTANCE_HIGH, R.string.notification_unknown_title),
    ;

    val kind: String get() = when (this) {
        DIRECT -> "DIRECT_MESSAGE"
        SOCIAL -> "COMMENT_REPLY"
        REACTIONS -> "REACTION"
        else -> name
    }
}

internal fun channelOf(kind: String): PushChannel = PushChannel.entries.firstOrNull { it.kind == kind }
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
        social = PushChannel.SOCIAL.id !in disabled,
        reactions = PushChannel.REACTIONS.id !in disabled,
        direct = PushChannel.DIRECT.id !in disabled,
        disabledKinds = PushChannel.entries.filter { it.id in disabled }.map { it.kind }.toSet(),
    )
}

internal fun DeviceChannels.allows(channel: PushChannel): Boolean {
    val enabled = when (channel) {
        PushChannel.DIRECT -> direct
        PushChannel.REACTIONS -> reactions
        PushChannel.SOCIAL -> social
        else -> true
    }

    return notificationsEnabled && enabled && channel.kind !in disabledKinds
}
