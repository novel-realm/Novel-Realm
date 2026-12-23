// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, core/common/src/main/kotlin/eu/kanade/tachiyomi/network/HttpException.kt.
// Modified for Novel Realm: a SiteException, so an IOException that OkHttp hands to the caller, carrying the address
// and the code the screens name.
package com.novelrealm.mobile.core.data.source.http

import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND

/** A site answered [code], outside 2xx, for [url]. */
class HttpException(val code: Int, url: String) : SiteException(url, "HTTP error $code for $url") {
    override val httpCode: Int get() = code

    override val failure: SiteFailure
        get() = if (code == HTTP_NOT_FOUND || code == HTTP_GONE) SiteFailure.NOT_FOUND else SiteFailure.DOWN
}
