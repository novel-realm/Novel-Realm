package com.novelrealm.mobile.core.data.shade

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class ShadeChannelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = NotificationManagerCompat.from(context)

    @Test
    fun androidSortsTheGroupsByIdAsTheSettingsOrderThem() {
        assertEquals(ShadeChannelGroup.entries, ShadeChannelGroup.entries.sortedBy { it.id })
        assertEquals(ShadeChannel.entries, ShadeChannel.entries.sortedBy { it.group })
    }

    @Test
    fun eachChannelIsCreatedInItsGroupWithItsNameAndImportance() {
        createShadeChannels(context, ShadeChannel.entries)

        val created = manager.notificationChannelsCompat.associateBy { it.id }
        val groups = manager.notificationChannelGroupsCompat.associate { it.id to it.name.toString() }

        assertEquals(ShadeChannelGroup.entries.associate { it.id to context.getString(it.title) }, groups)

        for (channel in ShadeChannel.entries) {
            val shown = created.getValue(channel.id)

            assertEquals(channel.group.id, shown.group)
            assertEquals(context.getString(channel.title), shown.name.toString())
            assertEquals(channel.importance, shown.importance)
        }
    }

    @Test
    fun aChannelTurnedOffBeforeTheGroupsJoinsItsOwnAndStaysOff() {
        val off = NotificationManagerCompat.IMPORTANCE_NONE

        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(ShadeChannel.REACTION.id, off).setName("Reactions").build(),
        )

        createShadeChannels(context, ShadeChannel.entries)

        val channel = manager.getNotificationChannelCompat(ShadeChannel.REACTION.id)

        assertEquals(ShadeChannel.REACTION.group.id, channel?.group)
        assertEquals(off, channel?.importance)
        assertEquals(listOf(ShadeChannel.REACTION.id), channelsOff())
    }

    @Test
    fun aGroupTurnedOffSilencesItsChannelsAndNoOther() {
        createShadeChannels(context, ShadeChannel.entries)

        context.turnOff(ShadeChannelGroup.FOLLOWERS)

        assertEquals(listOf("follow_request", "follow_request_accepted", "new_follower"), channelsOff())
    }

    private fun channelsOff() =
        manager.notificationChannelsCompat.filterNot { it.isOn(manager.groupsOff()) }.map { it.id }.sorted()
}
