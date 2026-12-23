package com.novelrealm.mobile.app.notify.direct

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import com.novelrealm.client.model.DirectAlertResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.app.notify.display.AlertGroup
import com.novelrealm.mobile.app.notify.display.PushChannel
import com.novelrealm.mobile.app.notify.display.allows
import com.novelrealm.mobile.app.notify.display.deviceChannels
import com.novelrealm.mobile.app.notify.display.dismissAlerts
import com.novelrealm.mobile.app.notify.display.postSummary
import com.novelrealm.mobile.app.notify.display.publicVersion
import com.novelrealm.mobile.app.notify.display.stackedIn
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post
import com.novelrealm.mobile.core.designsystem.text.resolve

private const val TAG_PREFIX = "dm:"
private const val MESSAGE_ID = "direct-message-id"
private const val HISTORY_START = "direct-history-after"
private const val SENDER_ID = "direct-sender-id"
private const val CHILD_ID = 0

internal class DirectMessageNotifier(
    private val context: Context,
    private val delivered: (DirectPush) -> Unit = {},
) {
    private val manager = NotificationManagerCompat.from(context)

    /** The conversation on screen, whose messages show there rather than in the shade. */
    @Volatile
    var visible: Long? = null
        private set

    @Volatile
    var blockRevision = 0L
        private set

    @Synchronized
    fun enter(id: Long) {
        visible = id
        dismiss(setOf(id))
    }

    @Synchronized
    fun leave(id: Long) {
        if (visible == id) visible = null
    }

    @Synchronized
    fun blocked(sender: Long) {
        blockRevision++
        dismiss(posted().filterValues { it.extras.getLong(SENDER_ID) == sender }.keys)
    }

    @Synchronized
    fun replace(account: Long, alerts: List<DirectAlertResponse>, store: PushStore) {
        val current = posted().toMutableMap()
        store.startDirect(account, alerts.maxOfOrNull { it.messages.last().messageId } ?: 0L)

        val gone = mutableSetOf<Long>()
        var shown: PushChannel? = null

        for (alert in alerts) {
            val previous = current.remove(alert.conversationId)

            when (if (alert.conversationId == visible) Update.Gone else update(alert, previous, store)) {
                Update.Gone -> gone += alert.conversationId
                Update.Shown -> shown = alert.channel()
                Update.Kept -> Unit
            }
        }

        // After the alerts that leave, which take the summary with them when no other stood in the shade before.
        dismiss(gone + current.keys)
        shown?.let { manager.postSummary(context, AlertGroup.MESSAGES, it) }
    }

    /** What became of the alert of a conversation: posted again, left as it stands, or to take away. */
    private enum class Update { Shown, Kept, Gone }

    private fun update(alert: DirectAlertResponse, previous: Notification?, store: PushStore): Update {
        val account = alert.recipientId
        val id = alert.conversationId
        val last = maxOf(store.lastDirect(account, id), previous?.extras?.getLong(MESSAGE_ID) ?: 0L)
        val latest = alert.messages.last().messageId
        val start = previous?.extras?.getLong(HISTORY_START) ?: last

        return when {
            !deviceChannels(context).allows(alert.channel()) -> {
                store.recordDirect(account, id, latest)

                Update.Gone
            }

            latest <= start -> Update.Gone
            previous != null && previous.matches(alert, start) || previous == null && latest <= last -> Update.Kept
            show(alert, start, latest <= last) -> {
                store.recordDirect(account, id, maxOf(latest, last))

                Update.Shown
            }

            else -> Update.Kept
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
        val last = alert.messages.last()
        val channel = alert.channel()
        val tag = tagOf(alert.conversationId)
        val generic = context.getString(R.string.notification_direct_generic_title)
        val preview = directPreview(last.previewKind, last.preview)
        val push = DirectPush(alert.conversationId, last.messageId, alert.recipientId, alert.senderId,
            alert.senderName, preview)
        val target = PushTarget(last.messageId, conversationId = alert.conversationId, recipientId = alert.recipientId)
        val notification = NotificationCompat.Builder(context, channel.id).setSmallIcon(R.drawable.ic_notification)
            .setStyle(preview?.let { history(alert, start) }).setContentTitle(alert.senderName)
            .setContentText(preview?.resolve(context) ?: generic).stackedIn(AlertGroup.MESSAGES)
            .setContentIntent(openAppIntent(context, target, "$tag:${alert.recipientId}")).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setWhen(last.sentAt).setSilent(silent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(channel.publicVersion(context))
            .build()
        notification.extras.putLong(MESSAGE_ID, last.messageId)
        notification.extras.putLong(HISTORY_START, start)
        notification.extras.putLong(SENDER_ID, alert.senderId)

        if (!manager.post(context, CHILD_ID, notification, tag)) return false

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

    private fun dismiss(conversations: Set<Long>) {
        val tags = conversations.map(::tagOf)

        manager.dismissAlerts { it.tag in tags }
    }

    private fun tagOf(conversationId: Long) = "$TAG_PREFIX$conversationId"

    private fun posted() = manager.activeNotifications.mapNotNull { item ->
        val id = item.tag?.takeIf { it.startsWith(TAG_PREFIX) }?.removePrefix(TAG_PREFIX)?.toLongOrNull()

        id?.let { it to item.notification }
    }.toMap()
}

private fun DirectAlertResponse.channel() =
    if (messages.last().previewKind == "REQUEST") PushChannel.DM_REQUEST else PushChannel.DIRECT
