package com.novelrealm.mobile.app.navigation.explore

import androidx.compose.runtime.mutableStateListOf
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.explore.catalog.ExploreRoute
import com.novelrealm.mobile.feature.explore.repositories.RepositoriesRoute
import org.junit.Assert.assertEquals
import org.junit.Test

private const val LINK = "https://example.org/list.json"
private const val OTHER = "https://example.org/other.json"

class ExploreDestinationsTest {

    private val stack = RouteStack(mutableStateListOf<NavKey>(ExploreRoute), EntryHandles())

    private fun asked(depth: Int): String? = stack.handleOf(depth)[OFFERED_REPOSITORY]

    @Test
    fun aRepositoryOfferedWhileItsPageShowsIsAskedAboutThere() {
        stack.offerRepository(LINK, covered = false)
        stack.offerRepository(OTHER, covered = false)

        assertEquals(listOf(ExploreRoute, RepositoriesRoute), stack.routes)
        assertEquals(OTHER, asked(1))
    }

    @Test
    fun aRepositoryOfferedOverAWindowThatCoversThePageOpensAPageOverIt() {
        stack.offerRepository(LINK, covered = false)
        stack.offerRepository(OTHER, covered = true)

        assertEquals(listOf(ExploreRoute, RepositoriesRoute, RepositoriesRoute), stack.routes)
        assertEquals(OTHER, asked(2))
    }
}
