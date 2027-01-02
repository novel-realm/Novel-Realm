package com.novelrealm.mobile.di

import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionsGraphTest {

    @Test
    fun theUserAgentFollowsTheChromeFloorOfTheNewestIndex() = runTest {
        val catalog = MutableStateFlow(ExtensionCatalog.EMPTY.copy(userAgentChromeFloor = 160))
        val userAgent = SiteUserAgent({ 120 })

        backgroundScope.followChromeFloor(catalog, userAgent)
        runCurrent()

        val first = userAgent.default()

        catalog.value = catalog.value.copy(userAgentChromeFloor = 171)
        runCurrent()

        assertTrue("Chrome/160.0.0.0" in first)
        assertTrue("Chrome/171.0.0.0" in userAgent.default())
    }
}
