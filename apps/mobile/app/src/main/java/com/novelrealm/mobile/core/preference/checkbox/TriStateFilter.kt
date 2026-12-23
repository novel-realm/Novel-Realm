// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, core/common/src/main/kotlin/tachiyomi/core/common/preference/TriState.kt.
// Modified for Novel Realm: the package, and TriState named TriStateFilter, as a class named State here is a
// remembered state holder of a screen.
package com.novelrealm.mobile.core.preference.checkbox

/** A filter of three states: off, keep what matches, keep what does not. */
enum class TriStateFilter {
    DISABLED,
    ENABLED_IS,
    ENABLED_NOT,
    ;

    fun next(): TriStateFilter = when (this) {
        DISABLED -> ENABLED_IS
        ENABLED_IS -> ENABLED_NOT
        ENABLED_NOT -> DISABLED
    }

    /** What the filter asks of a row, null when it asks nothing. */
    fun toBooleanOrNull(): Boolean? = when (this) {
        DISABLED -> null
        ENABLED_IS -> true
        ENABLED_NOT -> false
    }
}
