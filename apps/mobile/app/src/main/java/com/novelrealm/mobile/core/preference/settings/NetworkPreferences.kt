// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, core/common/src/main/kotlin/eu/kanade/tachiyomi/network/NetworkPreferences.kt.
// Modified for Novel Realm: an empty user agent stands for the default, which follows the version of the WebView, so
// that building the preference never starts a WebView; no redaction of headers, which the app does not log.
package com.novelrealm.mobile.core.preference.settings

import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore

/** The DNS over HTTPS provider, the user agent and the verbose logging of the client of the sites. */
class NetworkPreferences(preferenceStore: PreferenceStore, isDebugBuild: Boolean) {

    val verboseLogging: Preference<Boolean> = preferenceStore.getBoolean(VERBOSE_KEY, isDebugBuild)

    /** The id of a `DohProvider`, -1 for the resolver of the system. */
    val dohProvider: Preference<Int> = preferenceStore.getInt(DOH_KEY, DOH_DISABLED)

    /** The member's own user agent; empty for the default. */
    val defaultUserAgent: Preference<String> = preferenceStore.getString(USER_AGENT_KEY, "")

    companion object {
        const val DOH_DISABLED = -1

        private const val VERBOSE_KEY = "verbose_logging"
        private const val DOH_KEY = "doh_provider"
        private const val USER_AGENT_KEY = "default_user_agent"

        /** Every key of this class. */
        internal val keys = setOf(VERBOSE_KEY, DOH_KEY, USER_AGENT_KEY)
    }
}
