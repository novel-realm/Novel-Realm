package com.novelrealm.mobile.core.ui.navigation

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import org.junit.Assert.assertEquals
import org.junit.Test

private data object Grid : NavKey

private data class Shown(val id: Long) : NavKey

class EntryNavigatorTest {

    private val stack = RouteStack(mutableListOf(Grid), EntryHandles())
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private val navigator = EntryNavigator(stack, Grid, owner.lifecycle)

    @Test
    fun twoQuickTouchesOpenAScreenOnce() {
        navigator.navigate(Shown(1))
        navigator.navigate(Shown(1))

        assertEquals(listOf(Grid, Shown(1)), stack.routes)
    }

    @Test
    fun aScreenThatIsLeavingOpensNothing() {
        owner.lifecycle.currentState = Lifecycle.State.STARTED

        navigator.navigate(Shown(1))

        assertEquals(listOf<NavKey>(Grid), stack.routes)
    }
}
