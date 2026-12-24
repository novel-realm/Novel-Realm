package com.novelrealm.baselineprofile.journey

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

private const val PROMPT_TIMEOUT_MS = 3_000L
private const val SEED_ACTION = "com.novelrealm.mobile.seed.GENERATE"

/**
 * The library the seed makes up: 300 novels of 1,000 chapters by default, the library of plan 6.1, or the sizes of the
 * arguments benchmarkSeedNovels and benchmarkSeedChapters, for an emulator whose data partition is small.
 */
private val SEED_NOVELS: Int = argument("benchmarkSeedNovels")?.toIntOrNull() ?: 300
private val SEED_CHAPTERS: Int = argument("benchmarkSeedChapters")?.toIntOrNull() ?: 1_000

/**
 * Opens the app once and signs in when it has no session, a fresh install of the benchmark build, then fills its
 * database with the library of the seed: the measurements then start from a library of [SEED_NOVELS] novels. Grants
 * the notification permission first, so that its dialog never covers a screen being measured. Leaves the app on its
 * tabs: each measurement starts it again.
 */
fun signInOnce() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    device.executeShellCommand("pm grant $TARGET_PACKAGE android.permission.POST_NOTIFICATIONS")
    device.executeShellCommand("am start -W -n $TARGET_PACKAGE/com.novelrealm.mobile.MainActivity")
    device.wait(Until.hasObject(By.pkg(TARGET_PACKAGE).depth(0)), CONTENT_TIMEOUT_MS)

    val opening = device.wait(Until.findObject(SIGN_IN_BUTTON), PROMPT_TIMEOUT_MS)

    if (opening != null) {
        opening.click()
        device.await(TEXT_FIELD, "the sign-in form")

        val (email, password) = credentials()
        val fields = device.findObjects(TEXT_FIELD)

        check(fields.size >= 2) { "The sign-in form shows ${fields.size} text fields, not the email and the password" }
        fields[0].text = email
        fields[1].text = password
        // The title of the form reads as its button, which comes last.
        device.findObjects(SIGN_IN_BUTTON).last().click()
    }

    device.wait(Until.findObject(NOTIFICATION_ALLOW), PROMPT_TIMEOUT_MS)?.click()
    device.await(PROFILE_TAB, "the tabs after signing in")
    device.seedLibrary()
}

/**
 * Makes up the library of the journeys in the profile just signed in, through the seed the benchmark build listens for
 * while it runs, which only the shell may call: novels of a stub source in five shelves, part of each read, with the
 * texts the reader opens downloaded. The broadcast returns once the library is written; a library made up before is
 * left as it is.
 */
private fun UiDevice.seedLibrary() {
    val answer = executeShellCommand("am broadcast -a $SEED_ACTION -p $TARGET_PACKAGE " +
        "--ei novels $SEED_NOVELS --ei chapters $SEED_CHAPTERS")

    check("Broadcast completed" in answer && "data=" in answer) { "The seed of the library failed: $answer" }
}
