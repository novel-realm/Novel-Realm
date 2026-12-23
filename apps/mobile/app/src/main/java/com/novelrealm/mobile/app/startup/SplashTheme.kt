package com.novelrealm.mobile.app.startup

import android.app.Activity
import android.content.res.Resources
import android.os.Build
import androidx.annotation.StyleRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.preferences.ThemeMode

/** The theme of the window Android shows before the app draws; none leaves it to the mode of the phone. */
@StyleRes
internal fun splashThemeOf(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> Resources.ID_NULL
    ThemeMode.LIGHT -> R.style.Theme_NovelRealm_Light
    ThemeMode.DARK -> R.style.Theme_NovelRealm_Dark
}

/**
 * Android draws that window by itself, at a start and when a switch of account opens a new task, in the mode of the
 * phone unless told otherwise: a dark account of a light phone would see a white page. Android 11 and earlier have no
 * way to tell it.
 */
internal fun Activity.keepSplashTheme(mode: ThemeMode) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setSplashScreenTheme(splashThemeOf(mode))
}
