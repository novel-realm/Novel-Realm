package com.novelrealm.mobile.app.update

import com.novelrealm.mobile.core.data.release.release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateUiStateTest {

    @Test
    fun aNewerReleaseIsOfferedWithItsApkAndNotes() {
        val offer = updateOffer(release("1.10.0"), installedVersion = "1.9.3", dismissedVersion = null)

        assertEquals("1.10.0", offer?.version)
        assertEquals("https://github.com/o/r/releases/download/v1.10.0/novel-realm-1.10.0.apk", offer?.apkUrl)
        assertEquals(false, offer?.required)
    }

    @Test
    fun noOfferWhenTheAppIsUpToDateOrNewer() {
        assertNull(updateOffer(release("1.3.0"), installedVersion = "1.3.0", dismissedVersion = null))
        assertNull(updateOffer(release("1.3.0"), installedVersion = "1.4.0", dismissedVersion = null))
    }

    @Test
    fun noOfferToADevelopmentBuildNorFromAServerWithoutRelease() {
        assertNull(updateOffer(release("1.3.0"), installedVersion = "dev", dismissedVersion = null))
        assertNull(updateOffer(release(null), installedVersion = "1.3.0", dismissedVersion = null))
    }

    @Test
    fun aReleasePutOffIsNotOfferedAgainUnlessItIsRequired() {
        assertNull(updateOffer(release("1.4.0"), installedVersion = "1.3.0", dismissedVersion = "1.4.0"))

        val required = updateOffer(release("1.4.0", minimumVersion = "1.4.0"), "1.3.0", dismissedVersion = "1.4.0")

        assertEquals(true, required?.required)
    }

    @Test
    fun aCheckKeepsTheDownloadOfTheOfferAlreadyShownAndLearnsThatItIsRequired() {
        val offer = updateOffer(release("1.4.0"), installedVersion = "1.3.0", dismissedVersion = null)
        val downloading = AppUpdateUiState(offer = offer, download = UpdateDownload.Running(progress = 0.5f))

        val checked = downloading.afterCheck(offer?.copy(required = true))

        assertEquals(true, checked.offer?.required)
        assertEquals(UpdateDownload.Running(progress = 0.5f), checked.download)
        assertEquals(UpdateCheck.IDLE, checked.check)
    }

    @Test
    fun aCheckWithoutReleaseSaysTheAppIsUpToDate() {
        val checked = AppUpdateUiState(check = UpdateCheck.RUNNING).afterCheck(null)

        assertNull(checked.offer)
        assertEquals(UpdateCheck.UP_TO_DATE, checked.check)
    }
}
