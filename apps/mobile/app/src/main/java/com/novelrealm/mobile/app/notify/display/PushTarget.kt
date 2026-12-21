package com.novelrealm.mobile.app.notify.display

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.novelrealm.client.model.SocialNoticeResponse

private const val EXTRA_PREFIX = "com.novelrealm.mobile.push."
private const val EXTRA_NOTIFICATION_ID = "${EXTRA_PREFIX}notificationId"
private const val EXTRA_NOVEL_ID = "${EXTRA_PREFIX}novelId"
private const val EXTRA_CHAPTER_ID = "${EXTRA_PREFIX}chapterId"
private const val NONE = -1L
private const val OPEN_FLAGS =
    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP

/** The id of a notification the app posts by itself, which the server does not know: opening it marks nothing read. */
const val LOCAL_NOTIFICATION_ID = 0L

/** A server notice carries an opaque key. Only an on-device library alert carries local book ids. */
data class PushTarget(
    val notificationId: Long,
    val novelId: Long? = null,
    val chapterId: Long? = null,
    val conversationId: Long? = null,
    val recipientId: Long? = null,
    val local: Boolean = false,
    val noticeKey: String? = null,
    val grouped: Set<String> = emptySet(),
    val notice: SocialNoticeResponse? = null,
    val offline: Boolean = false,
)

internal fun noticeTarget(key: String, account: Long?, grouped: Set<String> = emptySet()) =
    PushTarget(key.substringAfter('-').toLongOrNull() ?: NONE, noticeKey = key,
        recipientId = account, grouped = grouped)

fun PushTarget.writeTo(intent: Intent): Intent = intent.apply {
    putExtra("${EXTRA_PREFIX}grouped", grouped.toTypedArray())
    putExtra("${EXTRA_PREFIX}noticeKey", noticeKey)
    putExtra("${EXTRA_PREFIX}local", local)
    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
    putExtra(EXTRA_NOVEL_ID, novelId ?: NONE)
    putExtra(EXTRA_CHAPTER_ID, chapterId ?: NONE)
    putExtra("${EXTRA_PREFIX}conversationId", conversationId ?: NONE)
    putExtra("${EXTRA_PREFIX}recipientId", recipientId ?: NONE)
}

/** The target an intent of a notification carries; null for any other intent, such as the launcher's. */
fun pushTargetOf(intent: Intent): PushTarget? {
    val notificationId = intent.getLongExtra(EXTRA_NOTIFICATION_ID, NONE).takeIf { it != NONE } ?: return null

    return PushTarget(
        notificationId = notificationId,
        local = intent.getBooleanExtra("${EXTRA_PREFIX}local", false),
        grouped = intent.getStringArrayExtra("${EXTRA_PREFIX}grouped")?.toSet().orEmpty(),
        noticeKey = intent.getStringExtra("${EXTRA_PREFIX}noticeKey"),
        conversationId = intent.getLongExtra("${EXTRA_PREFIX}conversationId", NONE).takeIf { it > 0 },
        recipientId = intent.getLongExtra("${EXTRA_PREFIX}recipientId", NONE).takeIf { it > 0 },
        novelId = intent.getLongExtra(EXTRA_NOVEL_ID, NONE).takeIf { it != NONE },
        chapterId = intent.getLongExtra(EXTRA_CHAPTER_ID, NONE).takeIf { it != NONE },
    )
}

/**
 * Opens the activity of the app at [target], or simply the app when it is null, as a tap on a notification does: the
 * manifest launches it singleTop, so a running app receives the target in `onNewIntent`. The intent names no launcher
 * action, which Android would match to the running task and only bring forward, dropping the target. [request] keeps
 * the intents of notifications apart, their extras not counting.
 */
fun openAppIntent(context: Context, target: PushTarget?, request: Int): PendingIntent? {
    val component = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component ?: return null
    val intent = Intent().setComponent(component).addFlags(OPEN_FLAGS)

    target?.writeTo(intent)

    return PendingIntent.getActivity(context, request, intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
