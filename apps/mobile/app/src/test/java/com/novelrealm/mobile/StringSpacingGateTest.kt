package com.novelrealm.mobile

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

private val VALUES = listOf("values", "values-fr").map { File("src/main/res/$it/strings.xml") }
private val TEXT = Regex("<(?:string|item)[^>]*>(.*?)</(?:string|item)>")

/**
 * Android trims a text and turns its line breaks into spaces as it builds the resources: a space at an edge, such as
 * the one before a separator, is kept between double quotes only, and a line break written `\n` only.
 */
class StringSpacingGateTest {

    private fun textsLosing(space: (String) -> Boolean): List<String> = VALUES.flatMap { file ->
        TEXT.findAll(file.readText()).map { it.groupValues[1] }.filter(space).toList()
    }

    @Test
    fun aSpaceAtTheEdgeOfATextIsQuoted() {
        assertEquals(emptyList<String>(), textsLosing { it != it.trim() })
    }

    @Test
    fun aLineBreakIsWrittenAsAndroidKeepsIt() {
        assertEquals(emptyList<String>(), textsLosing { "&#10;" in it })
    }
}
