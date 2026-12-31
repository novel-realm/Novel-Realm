// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateNotifier.kt.
// Modified for Novel Realm: the new chapters part of the notifier, apart; the cover drawn without the hardware
// bitmaps a notification cannot hold; each notification of a novel is tagged with the profile it was posted for, and
// opens a local target of that profile. Private announcements only carry totals and the way to the new chapters.
package com.novelrealm.mobile.core.data.libraryupdate.notify

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import coil3.transform.CircleCropTransformation
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdatedNovel
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.chop
import com.novelrealm.mobile.core.data.shade.openAppIntent
import com.novelrealm.mobile.core.data.shade.post
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.designsystem.text.resolve

internal const val NEW_CHAPTERS_ID = -301
private const val NEW_CHAPTERS_GROUP = "com.novelrealm.mobile.library_update"
private const val NOVEL_TAG_PREFIX = "library-update:"
private const val TITLE_LENGTH = 45
private const val ICON_SIZE = 192

/** Mihon offers to download the new chapters of a notification up to this many. */
internal const val CHAPTERS_TO_DOWNLOAD = 15

/**
 * The new chapters of an update: a summary, then one notification per novel, which opens its first new chapter, with
 * Mark as read, View chapters and Download, its cover as Mihon's. [cover] draws a novel's cover in a circle.
 */
internal class NewChapterNotifications(
    private val context: Context,
    private val manager: NotificationManagerCompat,
    private val hideTitles: () -> Boolean = { false },
    private val cover: suspend (Novel) -> Bitmap? = { coverOf(context, it) },
) {

    /** Hidden titles also exclude covers, individual chapter actions and profile-specific notification tags. */
    suspend fun show(novels: List<UpdatedNovel>, profile: String) {
        if (novels.isEmpty()) return

        if (hideTitles() || !postDetail(summaryOf(novels))) {
            showCounts(novels)
        } else {
            showDetails(novels, profile)
        }
    }

    private suspend fun showDetails(novels: List<UpdatedNovel>, profile: String) {
        for (updated in novels) {
            if (hideTitles()) return showCounts(novels)

            val detail = novelOf(updated, profile)

            if (!postDetail(detail, tagOf(profile, updated.novel.id))) return showCounts(novels)
        }
    }

    /** Serialize the last privacy check after a cover download with removal of already visible details. */
    @Synchronized
    private fun postDetail(notice: Notification, tag: String? = null): Boolean {
        if (hideTitles()) return false

        manager.post(context, NEW_CHAPTERS_ID, notice, tag)

        return true
    }

    @Synchronized
    fun hideDetails() = grouped().forEach { manager.cancel(it.tag, it.id) }

    /** As in Mihon, the last novel dismissed takes the summary with it: left alone, it would break the next group. */
    @Synchronized
    fun dismiss(profile: String, novelId: Long) {
        val tag = tagOf(profile, novelId)
        val left = grouped().filter { it.tag != tag }

        manager.cancel(tag, NEW_CHAPTERS_ID)

        if (left.none { it.tag != null }) left.forEach { manager.cancel(it.tag, it.id) }
    }

    private fun grouped() = manager.activeNotifications
        .filter { it.id == NEW_CHAPTERS_ID && it.notification.group == NEW_CHAPTERS_GROUP }

    /** One standalone summary keeps the way to the new chapters even without child notifications. */
    private fun showCounts(novels: List<UpdatedNovel>) {
        hideDetails()

        val chapters = novels.sumOf { it.chapters.size }
        val resources = context.resources
        val notice = chaptersBuilder()
            .setContentTitle(resources.getQuantityString(R.plurals.notification_library_chapters_generic_message,
                chapters, chapters))
            .setContentText(resources.getQuantityString(R.plurals.notification_library_new_chapters_summary,
                novels.size, novels.size))
            .setContentIntent(openAppIntent(context, AlertPlace.NewChapters))
            .build()

        manager.post(context, NEW_CHAPTERS_ID, notice)
    }

    private fun summaryOf(novels: List<UpdatedNovel>): Notification {
        val single = novels.singleOrNull()

        return groupedBuilder()
            .setContentTitle(context.getString(R.string.notification_library_new_chapters_title))
            .setContentText(single?.novel?.title?.chop(TITLE_LENGTH) ?: context.resources.getQuantityString(
                R.plurals.notification_library_new_chapters_summary, novels.size, novels.size))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(novels.joinToString("\n") { it.novel.title.chop(TITLE_LENGTH) }))
            .setGroupSummary(true)
            .setContentIntent(openAppIntent(context, AlertPlace.NewChapters))
            .build()
    }

    private suspend fun novelOf(updated: UpdatedNovel, profile: String): Notification {
        val novelId = updated.novel.id
        val description = chaptersDescription(updated.chapters).resolve(context)
        val ids = updated.chapters.map { it.id }
        // The site lists the newest first: the first new chapter is the one it lists last
        val first = updated.chapters.maxByOrNull { it.sourceOrder }?.id
        val action = ChapterButton(profile, novelId, ids)
        val builder = groupedBuilder()
            .setContentTitle(updated.novel.title)
            .setLargeIcon(cover(updated.novel))
            .setContentText(description)
            .setStyle(NotificationCompat.BigTextStyle().bigText(description))
            .setContentIntent(
                openAppIntent(context, PushTarget.book(profile, novelId, first), requestOf(action, "open")))
            .addAction(0, context.getString(R.string.notification_library_mark_read_label),
                LibraryUpdateReceiver.markRead(context, action))
            .addAction(0, context.getString(R.string.notification_library_view_chapters_label),
                openAppIntent(context, PushTarget.book(profile, novelId), requestOf(action, "view")))

        if (ids.size <= CHAPTERS_TO_DOWNLOAD) {
            builder.addAction(0, context.getString(R.string.notification_library_download_label),
                LibraryUpdateReceiver.download(context, action))
        }

        return builder.build()
    }

    private fun groupedBuilder() = chaptersBuilder()
        .setGroup(NEW_CHAPTERS_GROUP)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)

    private fun chaptersBuilder() = NotificationCompat.Builder(context, ShadeChannel.NEW_CHAPTERS.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(NotificationCompat.Builder(context, ShadeChannel.NEW_CHAPTERS.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notification_library_new_chapters_title))
            .build())
        .setAutoCancel(true)
}

/** Mihon's getMangaIcon: the cover of [novel], cropped to a circle, or none when it cannot be drawn. */
private suspend fun coverOf(context: Context, novel: Novel): Bitmap? {
    val request = ImageRequest.Builder(context)
        .data(novel)
        .transformations(CircleCropTransformation())
        .size(ICON_SIZE)
        .allowHardware(false)
        .build()

    return context.imageLoader.execute(request).image?.toBitmap()
}

private fun tagOf(profile: String, novelId: Long) = "$NOVEL_TAG_PREFIX$profile:$novelId"

private fun requestOf(action: ChapterButton, button: String): String =
    "${tagOf(action.profile, action.novelId)}:$button"
