package com.novelrealm.mobile.app.notify.direct

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.novelrealm.client.model.DirectAlertResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.app.notify.display.PushChannel
import com.novelrealm.mobile.app.notify.display.allows
import com.novelrealm.mobile.app.notify.display.deviceChannels
import com.novelrealm.mobile.app.notify.display.PushTarget
import com.novelrealm.mobile.app.notify.display.writeTo
import com.novelrealm.mobile.app.notify.display.publicVersion
import com.novelrealm.mobile.core.designsystem.text.resolve

private const val MESSAGE_ID = "direct-message-id"
private const val HISTORY_START = "direct-history-after"
private const val SENDER_ID = "direct-sender-id"
private const val CHILD_ID = 0
private const val OPEN_FLAGS =
    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

internal class DirectMessageNotifier(
    private val context: Context,
    private val delivered: (DirectPush) -> Unit = {},
) {
    private val manager = NotificationManagerCompat.from(context)

    private var visible: Long? = null
    @Volatile
    var blockRevision = 0L
        private set

    @Synchronized
    fun enter(id: Long) {
        visible = id
        dismiss(id)
    }

    @Synchronized
    fun leave(id: Long) {
        if (visible == id) visible = null
    }

    @Synchronized
    fun blocked(sender: Long) {
        blockRevision++
        posted().filterValues { it.extras.getLong(SENDER_ID) == sender }.keys.forEach(::dismiss)
    }

    @Synchronized
    fun replace(account: Long, alerts: List<DirectAlertResponse>, store: PushStore) {
        val current = posted().toMutableMap()
        store.startDirect(account, alerts.maxOfOrNull { it.messages.last().messageId } ?: 0L)

        for (alert in alerts) {
            val id = alert.conversationId
            val previous = current.remove(id)

            if (id == visible) {
                dismiss(id)
            } else {
                update(alert, previous, store)
            }
        }

        current.keys.forEach(::dismiss)
    }

    private fun update(alert: DirectAlertResponse, previous: Notification?, store: PushStore) {
        val account = alert.recipientId
        val id = alert.conversationId
        val last = maxOf(store.lastDirect(account, id), previous?.extras?.getLong(MESSAGE_ID) ?: 0L)
        val latest = alert.messages.last().messageId
        val start = previous?.extras?.getLong(HISTORY_START) ?: last

        when {
            !deviceChannels(context).allows(alert.channel()) -> {
                if (previous != null) dismiss(id)

                store.recordDirect(account, id, latest)
            }

            latest <= start -> if (previous != null) dismiss(id)
            previous != null && previous.matches(alert, start) -> Unit
            latest > last || previous != null -> {
                if (show(alert, start, latest <= last)) store.recordDirect(account, id, maxOf(latest, last))
            }
        }
    }

    /** The notification is the only copy of the displayed words. Rebuild when any preview changed. */
    private fun Notification.matches(alert: DirectAlertResponse, start: Long): Boolean {
        val latest = alert.messages.last()

        val same = extras.getLong(MESSAGE_ID) == latest.messageId && extras.getLong(SENDER_ID) == alert.senderId

        if (!same || `when` != latest.sentAt) return false

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(this)
        val current = style?.messages.orEmpty()
        val expected = alert.messages.filter { it.messageId > start }

        return current.isNotEmpty() && current.size == expected.size && current.zip(expected).all { (posted, message) ->
            val text = directPreview(message.previewKind, message.preview)?.resolve(context)
            posted.timestamp == message.sentAt && posted.text.toString() == text &&
                posted.person?.name.toString() == alert.senderName
        }
    }

    private fun show(alert: DirectAlertResponse, start: Long, silent: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false

        val last = alert.messages.last()
        val channel = alert.channel().id
        val group = "dm:${alert.conversationId}"
        val generic = context.getString(R.string.notification_direct_generic_title)
        val preview = directPreview(last.previewKind, last.preview)
        val push = DirectPush(alert.conversationId, last.messageId, alert.recipientId, alert.senderId,
            alert.senderName, preview)
        val safe = alert.channel().publicVersion(context)
        val notification = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notification)
            .setStyle(preview?.let { history(alert, start) }).setContentTitle(alert.senderName)
            .setContentText(preview?.resolve(context) ?: generic).setGroup(group)
            .setContentIntent(intent(push)).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(last.sentAt).setSilent(silent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(safe).build()
        notification.extras.putLong(MESSAGE_ID, last.messageId)
        notification.extras.putLong(HISTORY_START, start)
        notification.extras.putLong(SENDER_ID, alert.senderId)
        manager.notify(group, CHILD_ID, notification)

        if (!silent) delivered(push)

        return true
    }

    private fun history(alert: DirectAlertResponse, start: Long): NotificationCompat.MessagingStyle {
        val you = context.getString(R.string.notification_direct_you_label)
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(you).build())
        val sender = Person.Builder().setKey(alert.senderId.toString()).setName(alert.senderName).build()

        for (message in alert.messages.filter { it.messageId > start }) {
            val text = directPreview(message.previewKind, message.preview)?.resolve(context) ?: continue
            style.addMessage(text, message.sentAt, sender)
        }

        return style
    }

    private fun dismiss(conversationId: Long) { manager.cancel("dm:$conversationId", CHILD_ID) }

    private fun posted() = manager.activeNotifications.mapNotNull { item ->
        val id = item.tag?.takeIf { it.startsWith("dm:") }?.removePrefix("dm:")?.toLongOrNull()

        id?.let { it to item.notification }
    }.toMap()

    private fun intent(push: DirectPush): PendingIntent? {
        val component = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component ?: return null
        val data = Uri.Builder().scheme("novelrealm").authority("messages").appendPath(push.recipientId.toString())
            .appendPath(push.conversationId.toString()).build()
        val intent = Intent().setComponent(component).setData(data).addFlags(OPEN_FLAGS)
        PushTarget(push.messageId, conversationId = push.conversationId, recipientId = push.recipientId).writeTo(intent)

        return PendingIntent.getActivity(context, CHILD_ID, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

private fun DirectAlertResponse.channel() =
    if (messages.last().previewKind == "REQUEST") PushChannel.DM_REQUEST else PushChannel.DIRECT
