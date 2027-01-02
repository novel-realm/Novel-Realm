package com.novelrealm.mobile.app.startup

import android.app.Activity
import androidx.activity.ComponentActivity
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class TaskRestartTest {

    private val left = mutableListOf<Activity>()
    private val restart = TaskRestart({ it.run() }) { left += it }

    @Test
    fun aSwitchWithAnActivityOnTheScreenStartsANewTaskAtOnce() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).get()

        restart.onActivityCreated(activity, null)
        restart.onActivityStarted(activity)
        restart.request()

        assertEquals(listOf(activity) to false, left to activity.isFinishing)
    }

    @Test
    fun aSwitchInTheBackgroundFinishesTheActivitiesLeftBehindRatherThanShowingThemAgain() {
        val shown = Robolectric.buildActivity(ComponentActivity::class.java).get()
        val below = Robolectric.buildActivity(ComponentActivity::class.java).get()

        listOf(below, shown).forEach {
            restart.onActivityCreated(it, null)
            restart.onActivityStarted(it)
        }

        listOf(below, shown).forEach(restart::onActivityStopped)
        restart.request()

        assertEquals(Triple(0, true, true), Triple(left.size, shown.isFinishing, below.isFinishing))
    }

    @Test
    fun anActivityOnItsWayToTheScreenIsStartedAgainNotFinished() {
        val starting = Robolectric.buildActivity(ComponentActivity::class.java).get()

        restart.onActivityCreated(starting, null)
        restart.request()

        assertEquals(listOf(starting) to false, left to starting.isFinishing)
    }

    @Test
    fun anActivityGoneIsForgotten() {
        val gone = Robolectric.buildActivity(ComponentActivity::class.java).get()

        restart.onActivityCreated(gone, null)
        restart.onActivityStopped(gone)
        restart.onActivityDestroyed(gone)
        restart.request()

        assertEquals(0 to false, left.size to gone.isFinishing)
    }
}
