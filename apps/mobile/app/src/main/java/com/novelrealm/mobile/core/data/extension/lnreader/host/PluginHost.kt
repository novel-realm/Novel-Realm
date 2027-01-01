package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.novelrealm.mobile.core.data.extension.lnreader.browser.PluginBrowser
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import okhttp3.OkHttpClient

/** What a program reaches outside of its context: the sites through [client], their checks, and a browser. */
internal class PluginHost(val client: OkHttpClient, val checks: SiteChecks, val browser: PluginBrowser)
