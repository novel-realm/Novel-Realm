package com.novelrealm.mobile.app.notify.display

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.client.model.NotificationType
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.notification.DeviceChannels
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val SERVER_CHANNELS = setOf("direct_messages", "social", "reactions", "dm_request", "dm_reaction",
    "dm_accepted", "post_like", "post_reply", "mention", "new_follower", "follow_request", "follow_request_accepted")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class PushChannelTest {

    // The server skips a phone by the ids of its channels: they must stay the server's.
    @Test
    fun theIdsOfTheChannelsAreTheServers() {
        assertEquals(SERVER_CHANNELS, PushChannel.entries.map { it.id }.toSet())
    }

    @Test
    fun eachKindRingsOnItsChannel() {
        val channels = NotificationType.entries.associateWith { channelOf(it.value) }

        assertEquals(PushChannel.SOCIAL, channels[NotificationType.COMMENT_REPLY])
        assertEquals(PushChannel.MENTION, channels[NotificationType.MENTION])
        assertEquals(PushChannel.REACTIONS, channels[NotificationType.REACTION])
    }

    @Test
    fun onlyMessagesAndRequestsUseThePublicMessageLabel() {
        val messages = PushChannel.entries.filter { it.publicText == R.string.notification_direct_generic_title }

        assertEquals(listOf(PushChannel.DIRECT, PushChannel.DM_REQUEST), messages)
        assertEquals(setOf(R.string.notification_unknown_title),
            (PushChannel.entries - messages.toSet()).map { it.publicText }.toSet())
    }

    @Test
    fun disablingOneKindLeavesIndependentInteractionsEnabled() {
        val device = DeviceChannels(true, true, true, disabledKinds = setOf("POST_LIKE"))

        assertEquals(PushChannel.entries - PushChannel.POST_LIKE, PushChannel.entries.filter(device::allows))
        assertEquals(emptyList<PushChannel>(),
            PushChannel.entries.filter(device.copy(notificationsEnabled = false)::allows))
    }

    @Test
    fun eachDisabledChannelSilencesExactlyOneCategory() {
        PushChannel.entries.forEach { off ->
            val device = DeviceChannels(true, social = off != PushChannel.SOCIAL,
                reactions = off != PushChannel.REACTIONS, direct = off != PushChannel.DIRECT,
                disabledKinds = setOf(off.kind))

            assertEquals(listOf(off), PushChannel.entries.filterNot(device::allows))
        }
    }

    @Test
    fun twoMentionsUseOnlyTwoNotificationSlotsEvenAfterReplay() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = NotificationManagerCompat.from(context)
        val notifier = PushNotifier(context)
        createPushChannels(context)

        val first = pushMessageOf(inboxNotice("bell-1", "MENTION"), 7)
        notifier.show(first)
        notifier.show(pushMessageOf(inboxNotice("bell-2", "MENTION"), 7))
        notifier.show(first)

        assertEquals(listOf("bell-1", "bell-2"), manager.activeNotifications.map { it.tag }.sorted())
    }

    // The new chapters are the library update's to announce: the channel the server pushed them on leaves the settings.
    @Test
    fun theChannelOfTheChaptersTheServerPushedIsRemovedWhenTheChannelsAreCreated() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder("chapters", NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Chapters").build(),
        )

        createPushChannels(context)

        assertNull(manager.getNotificationChannelCompat("chapters"))
        assertEquals(SERVER_CHANNELS, manager.notificationChannelsCompat.map { it.id }.toSet())
    }
}
