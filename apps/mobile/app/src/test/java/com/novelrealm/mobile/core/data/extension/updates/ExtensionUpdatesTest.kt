package com.novelrealm.mobile.core.data.extension.updates

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.pushTargetOf
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.IOException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ExtensionUpdatesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val shade = shadowOf(manager)
    private var list = "alpha Alpha en 1.0.0\nbeta Beta fr 1.0.0\ngamma Gamma en 1.0.0"
    private var offline = false

    private val site = SiteStub { request ->
        if (offline) throw IOException("Offline")

        SiteAnswer(if (request.url.host == "files.test") "code" else list)
    }

    @Before
    fun allowNotifications() = shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun TestScope.phone() = PhoneOfExtensions(folder.root, backgroundScope,
        StandardTestDispatcher(testScheduler), site)

    /** The app opened again on the same phone, its first frame drawn. */
    private suspend fun TestScope.open(restored: Boolean = false): PhoneOfExtensions {
        val phone = phone()
        val updates = ExtensionUpdates(phone.store, phone.manager, ExtensionUpdateNotifier(context), backgroundScope)

        updates.start()
        updates.onOpen(restored)?.join()
        runCurrent()

        return phone
    }

    /** A phone with Alpha and Beta, whose repository lists a new version of each since the app was last open. */
    private suspend fun TestScope.leaveUpdatesBehind() {
        val phone = phone()

        phone.addLnReader()
        phone.install("lnreader:alpha", "lnreader:beta")
        list = list.replace("1.0.0", "1.1.0")
    }

    private fun told() = shade.allNotifications.map { it.text(NotificationCompat.EXTRA_TITLE) to it.names() }

    private fun Notification.text(key: String) = extras.getCharSequence(key).toString()

    private fun Notification.names() = text(NotificationCompat.EXTRA_TEXT)

    @Test
    fun theUpdatesFoundAsTheAppOpensAreToldByTheirNamesAndLeadToTheExtensions() = runTest {
        leaveUpdatesBehind()

        val phone = open()
        val notice = shade.allNotifications.single()

        assertEquals(listOf("2 extension updates available" to "Alpha, Beta"), told())
        assertEquals(ShadeChannel.EXTENSION_UPDATES.id, notice.channelId)
        assertEquals(PushTarget.of(AlertPlace.Extensions),
            pushTargetOf(shadowOf(notice.contentIntent).savedIntent))
        assertEquals(setOf("1.0.0"), phone.manager.installed().map { it.extension.offer.version }.toSet())
    }

    @Test
    fun anOpeningWithNothingNewSaysNothing() = runTest {
        phone().run {
            addLnReader()
            install("lnreader:alpha", "lnreader:beta")
        }

        open()

        assertEquals(emptyList<Pair<String, String>>(), told())
    }

    @Test
    fun anOpeningWithoutANetworkSaysNothingAndTheNextOneTellsTheUpdates() = runTest {
        leaveUpdatesBehind()
        offline = true
        open()

        assertEquals(emptyList<Pair<String, String>>(), told())

        offline = false
        open()

        assertEquals(listOf("2 extension updates available" to "Alpha, Beta"), told())
    }

    @Test
    fun aRestartClearsTheOldNotificationIfTheLastInstallFinishedBeforeTheAppStopped() = runTest {
        leaveUpdatesBehind()
        open()

        val installer = phone()

        installer.manager.installed()
        installer.install("lnreader:alpha", "lnreader:beta")
        assertEquals(listOf("2 extension updates available" to "Alpha, Beta"), told())

        val restarted = open()

        assertEquals(setOf("1.1.0"), restarted.manager.installed().map { it.extension.offer.version }.toSet())
        assertEquals(emptyList<Pair<String, String>>(), told())
    }

    @Test
    fun theNotificationLeavesWithTheLastUpdateOnly() = runTest {
        leaveUpdatesBehind()

        val phone = open()

        phone.install("lnreader:alpha")
        runCurrent()
        assertEquals(1, told().size)

        phone.install("lnreader:beta")
        runCurrent()
        assertEquals(emptyList<Pair<String, String>>(), told())
    }

    @Test
    fun eachOpeningTellsAgainAnUpdateLeftWaiting() = runTest {
        leaveUpdatesBehind()

        listOf(false, false, true).forEach { restored ->
            open(restored)
            assertEquals(listOf("2 extension updates available" to "Alpha, Beta"), told())
            manager.cancelAll()
        }
    }

    @Test
    fun theScreenDrawnAgainInTheSameProcessAsksNothing() = runTest {
        leaveUpdatesBehind()

        val phone = phone()
        val updates = ExtensionUpdates(phone.store, phone.manager, ExtensionUpdateNotifier(context), backgroundScope)

        updates.start()
        updates.onOpen(restored = false)?.join()
        manager.cancelAll()

        assertNull(updates.onOpen(restored = true))
        assertEquals(emptyList<Pair<String, String>>(), told())
    }
}
