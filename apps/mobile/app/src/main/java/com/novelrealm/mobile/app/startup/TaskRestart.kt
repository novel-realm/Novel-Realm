package com.novelrealm.mobile.app.startup

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.Executor

/**
 * Starts the task again after a switch of profile, so that no screen of the other profile's rows comes back. With an
 * activity on the screen, or on its way there, [restart] starts a new task in its place at once. Without one, as when
 * the session ends in the background, the activities left behind are finished now: their screens stop collecting, and
 * the next start opens a new task rather than the old screens, whose ids name rows of the other profile.
 */
class TaskRestart(private val main: Executor, private val restart: (Activity) -> Unit) :
    Application.ActivityLifecycleCallbacks {

    // Read and written on the main thread only, as Android calls back on it.
    private val shown = mutableMapOf<Activity, Boolean>()

    /** Asked from any thread once the switch is done. */
    fun request() = main.execute {
        val front = shown.entries.lastOrNull { it.value }?.key

        if (front == null) shown.keys.toList().forEach(Activity::finish) else restart(front)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        shown[activity] = true
    }

    override fun onActivityStarted(activity: Activity) {
        shown[activity] = true
    }

    override fun onActivityStopped(activity: Activity) {
        shown[activity] = false
    }

    override fun onActivityDestroyed(activity: Activity) {
        shown.remove(activity)
    }

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
