package com.novelrealm.mobile.core.sitenetwork.checks

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.chikari.ChikariSource
import com.novelrealm.mobile.core.data.source.chikari.GenresFilter
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val GENRES = "/api/genres"
private const val SERIES = "/api/series"
private const val POLL_MILLIS = 10L

class SiteChecksGenresTest : SiteCheckTestbed(Dispatchers.Unconfined) {
    private val answers = SiteStub { request ->
        when {
            GENRES !in first.allowed -> SiteAnswer("<title>Just a moment...</title>")
            request.url.encodedPath == GENRES -> SiteAnswer("""[{"slug":"fantasy","name":"Fantasy"}]""")
            request.url.encodedPath == SERIES -> SiteAnswer("""{"items":[{"slug":"moon","title":"$TITLE"}]}""")
            else -> null
        }
    }

    private fun source(scope: CoroutineScope): ChikariSource {
        val site = SiteDefinition(1, 1, 1, "example", "Example", "en", first.address)
        val client = app.siteNetwork.sourceClient(app.siteChecks).newBuilder().addInterceptor(answers).build()

        return ChikariSource(site, client, FilterDataCache(folder.root.resolve("genres.json"), scope))
    }

    private suspend fun CoroutineScope.assertGenresAfterVerification(source: ChikariSource) {
        pass(GENRES)
        coroutineContext.job.children.toList().joinAll()

        val filters = app.sourceBrowseRepository.filters(source)
        val genres = filters.filterIsInstance<GenresFilter>().single().state

        assertEquals(listOf("fantasy"), genres.map { it.slug })
        assertEquals(listOf(GENRES), prompts)
    }

    @Test
    fun oneCheckOnTheFirstVisitUnlocksBothTheGenresAndTheNovels() = journey {
        val source = source(this)

        first.holdBrowser()
        app.sourceBrowseRepository.filters(source)

        while (first.browserVisits.isEmpty()) delay(POLL_MILLIS)

        val novels = async { source.getPopularNovel(1) }

        while (answers.requests.none { it.url.encodedPath == SERIES }) delay(POLL_MILLIS)
        first.releaseBrowser()

        assertGenresAfterVerification(source)
        assertEquals(TITLE, novels.await().novels.single().title)
    }

    @Test
    fun aVisitCanVerifyGenresAfterThreeSilentRefusals() = journey {
        val source = source(this)

        repeat(3) {
            withContext(Unattended) { source.getFilterList() }
            coroutineContext.job.children.toList().joinAll()
        }

        assertEquals(List(3) { GENRES }, first.browserVisits.map { it.substringBefore('?') })
        assertTrue(prompts.isEmpty())

        app.sourceBrowseRepository.filters(source)
        assertGenresAfterVerification(source)
    }

    @Test
    fun openingOneSiteWhileTheHiddenCheckRunsLetsTheMemberVerifyItsGenres() = journey {
        val source = source(this)

        first.holdBrowser()
        withContext(Unattended) { source.getFilterList() }

        while (first.browserVisits.isEmpty()) delay(POLL_MILLIS)

        assertTrue(prompts.isEmpty())
        app.sourceBrowseRepository.filters(source)
        first.releaseBrowser()

        assertGenresAfterVerification(source)
    }
}
