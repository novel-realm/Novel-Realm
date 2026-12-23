package com.novelrealm.mobile.core.designsystem.scroll

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class StayAtTopEffectTest {
    @get:Rule val screen = ScreenshotRule()

    private val list = LazyListState()
    private var order by mutableStateOf((1L..30L).toList())

    @Test
    fun aRowThatRisesToTheTopShowsWhenTheListIsAtItsTop() {
        show()

        rise(30)

        assertEquals(30L, firstShown())
    }

    @Test
    fun aListScrolledFurtherDownKeepsTheRowItShows() {
        show()
        screen.compose.runOnIdle { runBlocking { list.scrollToItem(5) } }

        rise(30)

        assertEquals(6L, firstShown())
    }

    private fun show() = screen.show {
        val rows = order
        StayAtTopEffect(list, rows)

        LazyColumn(state = list) {
            items(rows, key = { it }) { Spacer(Modifier.fillMaxWidth().height(80.dp)) }
        }
    }

    private fun rise(id: Long) {
        screen.compose.runOnIdle { order = listOf(id) + (order - id) }
        screen.compose.waitForIdle()
    }

    private fun firstShown() = screen.compose.runOnIdle { list.layoutInfo.visibleItemsInfo.first().key }
}
