package com.novelrealm.mobile.loadorder

import com.novelrealm.mobile.MainActivity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private object Paints {
    val red = Paint("red")
}

private class Paint(val name: String) {
    companion object {
        val all = listOf(Paints.red)
    }
}

private object LazyPaints {
    val red = LazyPaint("red")
}

private class LazyPaint(val name: String) {
    companion object {
        val all by lazy { listOf(LazyPaints.red) }
    }
}

private sealed class Door(val wide: Boolean) {
    data object Open : Door(wide = true)

    companion object {
        val every = listOf(Open)
    }
}

private abstract class Greeting {
    val text: String = words()

    abstract fun words(): String
}

private class NamedGreeting(name: String) : Greeting() {
    private val guest = name.trim()

    override fun words(): String = "Hello $guest"
}

private const val EXAMPLES = "com/novelrealm/mobile/loadorder"

/**
 * The values of the app exist before anything reads them. A top-level value or one of an object is built when its class
 * loads: when two classes need each other to load, the one that starts second reads the values of the first before they
 * are set, and gets nulls that Kotlin never announces. Which one starts depends on the screens opened before. Building
 * one of the two values with `by lazy` breaks the circle.
 */
class LoadOrderGateTest {
    private val app by lazy { CompiledCode.around(MainActivity::class.java) }

    /** The classes above, wrong on purpose. */
    private val examples by lazy { CompiledCode.folder(File(javaClass.getResource(".")!!.toURI())) }

    @Test
    fun theCompiledClassesOfTheAppAreRead() {
        assertTrue(app.holds("com/novelrealm/mobile/MainActivity"))
    }

    @Test
    fun noValueIsReadBeforeItsClassHasSetIt() {
        assertEquals(emptyList<String>(), LoadOrder(app).readsTooEarly())
    }

    @Test
    fun noFieldIsReadBeforeItsConstructorHasSetIt() {
        assertEquals(emptyList<String>(), ConstructionOrder(app).readsTooEarly())
    }

    @Test
    fun twoClassesThatNeedEachOtherToLoadAreFoundUnlessOneIsLazy() {
        assertEquals(setOf("$EXAMPLES/Paints.red", "$EXAMPLES/Door\$Open.INSTANCE"),
            LoadOrder(examples).readsTooEarly().map { it.substringBefore(" is read by ") }.toSet())
    }

    @Test
    fun aMethodThatAParentCallsBeforeTheFieldsAreSetIsFound() {
        val guest = "$EXAMPLES/${NamedGreeting::class.java.simpleName}.guest"

        assertEquals(listOf("$guest is read by Greeting.<init> > NamedGreeting.words"),
            ConstructionOrder(examples).readsTooEarly())
    }
}
