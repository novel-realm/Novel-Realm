// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, source-api/src/main/kotlin/eu/kanade/tachiyomi/source/ConfigurableSource.kt.
// Modified for Novel Realm: a source lists its settings and the screen of the app draws them, rather than a source
// filling the preference screen of Android itself.
package com.novelrealm.mobile.core.data.source.setting

import com.novelrealm.mobile.core.data.source.catalogue.Source

/** A source with settings of its own, which the page of its extension opens. */
interface ConfigurableSource : Source {

    /** The settings with what the member chose, in the order the source gives them. */
    suspend fun settings(): List<SourceSetting>

    /** Keeps [setting] as the member left it; the next call to the site reads it. */
    suspend fun keep(setting: SourceSetting)
}

/** A setting a source declares: its [key] for the source, and the [title] its author wrote, in the author's words. */
sealed interface SourceSetting {
    val key: String
    val title: String

    data class Toggle(override val key: String, override val title: String, val on: Boolean) : SourceSetting

    data class Text(override val key: String, override val title: String, val value: String) : SourceSetting

    data class Choice(
        override val key: String,
        override val title: String,
        val value: String,
        val options: List<Option>,
    ) : SourceSetting

    data class Choices(
        override val key: String,
        override val title: String,
        val values: Set<String>,
        val options: List<Option>,
    ) : SourceSetting

    data class Option(val value: String, val label: String)
}
