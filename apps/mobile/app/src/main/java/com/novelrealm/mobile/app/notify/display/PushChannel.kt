package com.novelrealm.mobile.app.notify.display

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.notification.DeviceChannels
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.createShadeChannels
import com.novelrealm.mobile.core.data.shade.groupsOff
import com.novelrealm.mobile.core.data.shade.isOn

/**
 * The channels the server pushes on, one for each [kind] of notice the user turns off: the server skips a phone whose
 * channel is off. [publicText] is what a secure lock screen shows, without the names the notification carries.
 */
enum class PushChannel(val channel: ShadeChannel, val kind: NoticeKind,
    @StringRes val publicText: Int = R.string.notification_unknown_title) {
    DIRECT(ShadeChannel.DIRECT_MESSAGE, NoticeKind.DIRECT_MESSAGE, R.string.notification_direct_generic_title),
    SOCIAL(ShadeChannel.COMMENT_REPLY, NoticeKind.COMMENT_REPLY),
    REACTIONS(ShadeChannel.REACTION, NoticeKind.REACTION),
    DM_REQUEST(ShadeChannel.DM_REQUEST, NoticeKind.DM_REQUEST, R.string.notification_direct_generic_title),
    DM_ACCEPTED(ShadeChannel.DM_ACCEPTED, NoticeKind.DM_ACCEPTED),
    DM_REACTION(ShadeChannel.DM_REACTION, NoticeKind.DM_REACTION),
    MENTION(ShadeChannel.MENTION, NoticeKind.MENTION),
    NEW_FOLLOWER(ShadeChannel.NEW_FOLLOWER, NoticeKind.NEW_FOLLOWER),
    FOLLOW_REQUEST(ShadeChannel.FOLLOW_REQUEST, NoticeKind.FOLLOW_REQUEST),
    FOLLOW_REQUEST_ACCEPTED(ShadeChannel.FOLLOW_REQUEST_ACCEPTED, NoticeKind.FOLLOW_REQUEST_ACCEPTED),
    FOLLOWED_POST(ShadeChannel.FOLLOWED_POST, NoticeKind.FOLLOWED_POST),
    POST_LIKE(ShadeChannel.POST_LIKE, NoticeKind.POST_LIKE),
    POST_REPLY(ShadeChannel.POST_REPLY, NoticeKind.POST_REPLY);

    val id: String get() = channel.id
}

/** A notice of a kind this app does not know rings as a reply does. */
internal fun channelOf(kind: NoticeKind): PushChannel = PushChannel.entries.firstOrNull { it.kind == kind.preference }
    ?: PushChannel.SOCIAL

/** The channel of the new chapters the server used to push, which the library update's own channel replaced. */
private const val RETIRED_CHAPTERS_CHANNEL = "chapters"

fun createPushChannels(context: Context) {
    createShadeChannels(context, PushChannel.entries.map { it.channel })
    NotificationManagerCompat.from(context).deleteNotificationChannel(RETIRED_CHAPTERS_CHANNEL)
}

/** What the user lets through, as the server is told; a channel not created yet counts as on. */
fun deviceChannels(context: Context): DeviceChannels {
    val manager = NotificationManagerCompat.from(context)
    val groupsOff = manager.groupsOff()
    val disabled = manager.notificationChannelsCompat.filterNot { it.isOn(groupsOff) }.map { it.id }.toSet()

    return DeviceChannels(
        notificationsEnabled = manager.areNotificationsEnabled(),
        disabled = PushChannel.entries.filter { it.id in disabled }.mapTo(mutableSetOf()) { it.kind },
    )
}

internal fun DeviceChannels.allows(channel: PushChannel): Boolean = notificationsEnabled && channel.kind !in disabled
