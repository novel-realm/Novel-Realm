package com.novelrealm.mobile.app.startup

import com.novelrealm.mobile.core.preference.settings.BasePreferences

internal fun BasePreferences.preparePrivateReading(restored: Boolean) {
    if (!restored && incognitoMode.get()) incognitoMode.set(false)
}
