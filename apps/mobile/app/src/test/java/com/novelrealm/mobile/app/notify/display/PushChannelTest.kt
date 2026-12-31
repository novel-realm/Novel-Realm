package com.novelrealm.mobile.app.notify.display

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.client.model.NotificationType
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.notification.DeviceChannels
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.ShadeChannelGroup
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.data.shade.turnOff
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private val SERVER_CHANNELS = setOf("direct_messages", "social", "reactions", "dm_request", "dm_reaction",
    "dm_accepted", "post_like", "post_reply", "followed_post", "mention", "new_follower",
    "follow_request", "follow_request_accepted")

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
        val channels = NotificationType.entries.associateWith { channelOf(NoticeKind.of(it.value)) }

        assertEquals(PushChannel.SOCIAL, channels[NotificationType.COMMENT_REPLY])
        assertEquals(PushChannel.MENTION, channels[NotificationType.MENTION])
        assertEquals(PushChannel.REACTIONS, channels[NotificationType.REACTION])
    }

    @Test
    fun thePublicationSwitchLeavesDirectRepliesMentionsAndReactionsIndependent() {
        val phone = DeviceChannels(true, disabled = setOf(NoticeKind.FOLLOWED_POST))

        assertEquals(listOf(NoticeKind.FOLLOWED_POST, NoticeKind.FOLLOWED_REPLY),
            NoticeKind.entries.filterNot { phone.allows(channelOf(it)) })
        assertEquals(PushChannel.SOCIAL, channelOf(NoticeKind.POST_COMMENT_REPLY))
        assertEquals(PushChannel.MENTION, channelOf(NoticeKind.POST_MENTION))
        assertEquals(PushChannel.MENTION, channelOf(NoticeKind.POST_COMMENT_MENTION))
        assertEquals(PushChannel.REACTIONS, channelOf(NoticeKind.POST_COMMENT_REACTION))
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
        val device = DeviceChannels(true, disabled = setOf(NoticeKind.POST_LIKE))

        assertEquals(PushChannel.entries - PushChannel.POST_LIKE, PushChannel.entries.filter(device::allows))
        assertEquals(emptyList<PushChannel>(),
            PushChannel.entries.filter(device.copy(notificationsEnabled = false)::allows))
    }

    @Test
    fun eachDisabledChannelSilencesExactlyOneCategory() {
        PushChannel.entries.forEach { off ->
            val device = DeviceChannels(true, disabled = setOf(off.kind))

            assertEquals(listOf(off), PushChannel.entries.filterNot(device::allows))
        }
    }

    @Test
    fun aGroupTurnedOffCountsAsEachOfItsChannelsOff() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        createPushChannels(context)

        context.turnOff(ShadeChannelGroup.FOLLOWERS)

        assertEquals(DeviceChannels(true, setOf(NoticeKind.NEW_FOLLOWER, NoticeKind.FOLLOW_REQUEST,
            NoticeKind.FOLLOW_REQUEST_ACCEPTED)), deviceChannels(context))
    }

    @Test
    fun twoMentionsUseOnlyTwoNotificationSlotsEvenAfterReplay() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = NotificationManagerCompat.from(context)
        val notifier = PushNotifier(context)
        createPushChannels(context)

        val first = pushMessageOf(inboxNotice("bell-1", "MENTION"), 7)
        notifier.show(first)
        notifier.show(pushMessageOf(inboxNotice("bell-2", "MENTION"), 7))
        notifier.show(first)

        assertEquals(listOf("bell-1", "bell-2", "summary:bell"), manager.activeNotifications.map { it.tag }.sorted())
    }

    @Test
    fun theStackOfTheAlertsLeadsToTheBellAndLeavesWithTheLastOne() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = NotificationManagerCompat.from(context)
        val notifier = PushNotifier(context)
        createPushChannels(context)
        notifier.show(pushMessageOf(inboxNotice("bell-1", "MENTION"), 7))
        notifier.show(pushMessageOf(inboxNotice("social-2", "POST_LIKE"), 7))

        val posted = manager.activeNotifications.associate { it.tag to it.notification }
        val stack = posted.getValue("summary:bell")
        val opened = pushTargetOf(shadowOf(checkNotNull(stack.contentIntent)).savedIntent)

        assertEquals(1, posted.values.map { it.group }.distinct().size)
        assertEquals(PushTarget.of(AlertPlace.Bell), opened)

        notifier.dismissRead(setOf("bell-1"))
        assertEquals(setOf("social-2", "summary:bell"), manager.activeNotifications.map { it.tag }.toSet())

        notifier.dismissRead(setOf("social-2"))
        assertEquals(emptyList<String>(), manager.activeNotifications.map { it.tag })
    }

    @Test
    fun anAlertThatComesLateTellsWhenItsEventHappened() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        createPushChannels(context)
        PushNotifier(context).show(pushMessageOf(inboxNotice("bell-1", "MENTION"), 7))

        val alert = NotificationManagerCompat.from(context).activeNotifications.single { it.tag == "bell-1" }
            .notification

        assertEquals(Instant.parse("2026-12-05T08:00:00Z").toEpochMilli(), alert.`when`)
        assertEquals(NotificationCompat.CATEGORY_SOCIAL, alert.category)
    }

    @Test
    fun aGroupRenewedKeepsItsSlotAndOneTheReaderSwipedStaysAway() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = NotificationManagerCompat.from(context)
        val notifier = PushNotifier(context)
        createPushChannels(context)

        notifier.show(pushMessageOf(inboxNotice("bell-2", "MENTION"), 7))
        assertEquals(listOf(PostedAlert("bell-2")), notifier.posted())
        manager.cancel("bell-2", 0)

        val group = inboxNotice("bell-1", "REACTION").copy(eventCount = 2)
        notifier.show(pushMessageOf(group, 7))
        assertEquals(listOf(PostedAlert("bell-1", mayChange = true)), notifier.posted())

        notifier.renew(pushMessageOf(group.copy(actorPseudo = "Ana", eventCount = 1), 7))

        val renewed = manager.activeNotifications.single { it.tag == "bell-1" }.notification
        assertEquals("Ana reacted to your comment", renewed.extras.getCharSequence(NotificationCompat.EXTRA_TITLE))

        manager.cancel("bell-1", 0)
        notifier.renew(pushMessageOf(group, 7))
        assertTrue(notifier.posted().isEmpty())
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
