package com.novelrealm.mobile.core.data.shade

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityRefs
import com.novelrealm.mobile.core.network.ApiResult

private const val EXTRA_PREFIX = "com.novelrealm.mobile.push."
private const val EXTRA_NOTIFICATION_ID = "${EXTRA_PREFIX}notificationId"
private const val EXTRA_NOVEL_ID = "${EXTRA_PREFIX}novelId"
private const val EXTRA_CHAPTER_ID = "${EXTRA_PREFIX}chapterId"
private const val EXTRA_CONVERSATION_ID = "${EXTRA_PREFIX}conversationId"
private const val EXTRA_RECIPIENT_ID = "${EXTRA_PREFIX}recipientId"
private const val EXTRA_GROUPED = "${EXTRA_PREFIX}grouped"
private const val EXTRA_NOTICE_KEY = "${EXTRA_PREFIX}noticeKey"
private const val EXTRA_PROFILE = "${EXTRA_PREFIX}profile"
private const val EXTRA_PLACE = "${EXTRA_PREFIX}place"
private const val EXTRA_CHAPTER = "${EXTRA_PREFIX}chapter"
private const val NONE = -1L
private const val OPEN_FLAGS =
    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP

/** The id of a notification the app posts by itself, which the server does not know: opening it marks nothing read. */
const val LOCAL_NOTIFICATION_ID = 0L

/** A screen of the app an alert leads to when it is about several things at once, or about none in particular. */
enum class AlertPlace { Bell, Messages, NewChapters, DownloadQueue, Extensions }

/**
 * Where a notification of the app leads, the one kind of target its intents carry. A notice of the server carries an
 * opaque key, and the [chapter] it was about when it came, which opens without a network. Only an alert of the library
 * or of the downloads carries local book ids, which mean nothing outside the database of its [profile], and only an
 * alert about no single thing names a [place]. Once resolved, a tap has its [notice] or the [peerId] of its
 * conversation, or the [failure] that kept the server from answering.
 */
data class PushTarget(
    val notificationId: Long,
    val novelId: Long? = null,
    val chapterId: Long? = null,
    val conversationId: Long? = null,
    val recipientId: Long? = null,
    val profile: String? = null,
    val noticeKey: String? = null,
    val grouped: Set<String> = emptySet(),
    val place: AlertPlace? = null,
    val chapter: CommunityChapter? = null,
    val notice: SocialNoticeResponse? = null,
    val peerId: Long? = null,
    val failure: ApiResult.Error? = null,
) {
    companion object {
        /** The page of the novel [novelId] of the phone, or its chapter [chapterId] in the reader. */
        fun book(profile: String, novelId: Long, chapterId: Long? = null) =
            PushTarget(LOCAL_NOTIFICATION_ID, novelId, chapterId, profile = profile)

        fun of(place: AlertPlace) = PushTarget(LOCAL_NOTIFICATION_ID, place = place)

        /** The notice [key] of the server for [account], and the others [grouped] with it in one row. */
        fun notice(key: String, account: Long?, grouped: Set<String> = emptySet(), chapter: CommunityChapter? = null) =
            PushTarget(key.substringAfter('-').toLongOrNull() ?: NONE, noticeKey = key, recipientId = account,
                grouped = grouped, chapter = chapter)
    }
}

fun PushTarget.writeTo(intent: Intent): Intent = intent.apply {
    putExtra(EXTRA_GROUPED, grouped.toTypedArray())
    putExtra(EXTRA_NOTICE_KEY, noticeKey)
    putExtra(EXTRA_PROFILE, profile)
    putExtra(EXTRA_PLACE, place?.name)
    putExtra(EXTRA_CHAPTER, chapter?.let(CommunityRefs::encode))
    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
    putExtra(EXTRA_NOVEL_ID, novelId ?: NONE)
    putExtra(EXTRA_CHAPTER_ID, chapterId ?: NONE)
    putExtra(EXTRA_CONVERSATION_ID, conversationId ?: NONE)
    putExtra(EXTRA_RECIPIENT_ID, recipientId ?: NONE)
}

/** The target an intent of a notification carries; null for any other intent, such as the launcher's. */
fun pushTargetOf(intent: Intent): PushTarget? {
    val notificationId = intent.getLongExtra(EXTRA_NOTIFICATION_ID, NONE).takeIf { it != NONE } ?: return null
    val place = intent.getStringExtra(EXTRA_PLACE)

    return PushTarget(
        notificationId = notificationId,
        profile = intent.getStringExtra(EXTRA_PROFILE),
        grouped = intent.getStringArrayExtra(EXTRA_GROUPED)?.toSet().orEmpty(),
        noticeKey = intent.getStringExtra(EXTRA_NOTICE_KEY),
        place = AlertPlace.entries.firstOrNull { it.name == place },
        chapter = CommunityRefs.chapter(intent.getStringExtra(EXTRA_CHAPTER)),
        conversationId = intent.getLongExtra(EXTRA_CONVERSATION_ID, NONE).takeIf { it > 0 },
        recipientId = intent.getLongExtra(EXTRA_RECIPIENT_ID, NONE).takeIf { it > 0 },
        novelId = intent.getLongExtra(EXTRA_NOVEL_ID, NONE).takeIf { it != NONE },
        chapterId = intent.getLongExtra(EXTRA_CHAPTER_ID, NONE).takeIf { it != NONE },
    )
}

/**
 * Opens the activity of the app at [target], as a tap on a notification does: the manifest launches it singleTop, so a
 * running app receives the target in `onNewIntent`. The intent names no launcher action, which Android would match to
 * the running task and only bring forward, dropping the target. [request] tells the notification apart, since Android
 * keeps one intent for all those that differ by their extras alone.
 */
fun openAppIntent(context: Context, target: PushTarget, request: String): PendingIntent? {
    val component = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component ?: return null
    val intent = target.writeTo(Intent().setComponent(component).addFlags(OPEN_FLAGS))

    return PendingIntent.getActivity(context, request.hashCode(), intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** Opens the app at [place], the same intent whichever notification asks for it. */
fun openAppIntent(context: Context, place: AlertPlace): PendingIntent? =
    openAppIntent(context, PushTarget.of(place), "place:$place")
