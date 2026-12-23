package com.novelrealm.mobile.core.database

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val SQL_FOLDER = File("src/main/sqldelight/com/novelrealm/mobile/core/database")
private val MAIN_FOLDER = File("src/main/java")

/** The tables that hold nothing but the member's state: any write to them is one. */
private val MEMBER_TABLES = setOf(
    "chapter_position", "chapter_finish", "history", "history_clear", "category", "novel_category", "synced_preference",
)

/** The funnels, which stamp and mark what they write, and the sync, which applies what it pulls without marking it. */
private val FUNNELS = setOf(
    "NovelRepository.kt", "ChapterRepository.kt", "ChapterListRepository.kt", "PositionRepository.kt",
    "HistoryRepository.kt", "CategoryRepository.kt", "NovelCategoryRepository.kt", "SyncRepository.kt",
    "SyncedPreferenceRepository.kt", "PulledApply.kt", "EchoApply.kt", "SyncAcknowledge.kt", "SyncRowResolver.kt",
    "ProfileMerge.kt",
)

private val LABEL = Regex("""^(\w+)\s*(:|\{)\s*$""")
private val WRITE = Regex("""^\s*(UPDATE|INSERT|DELETE)\b""", RegexOption.IGNORE_CASE)

/** A labelled statement of a .sq file: its queries object, as the generated code names it, and its label. */
private data class Statement(val queries: String, val label: String, val sql: String)

private fun statementsOf(file: File): List<Statement> {
    val queries = "${file.nameWithoutExtension}Queries"
    val statements = mutableListOf<Statement>()
    var label: String? = null
    val body = StringBuilder()

    fun close() {
        label?.let { statements += Statement(queries, it, body.toString()) }
        body.clear()
    }

    file.readLines().filterNot { it.trimStart().startsWith("--") }.forEach { line ->
        val match = LABEL.find(line)

        if (match != null) {
            close()
            label = match.groupValues[1]
        } else if (label != null) {
            body.appendLine(line)
        }
    }

    close()

    return statements
}

// A write of the member's state sets a user_ column, or touches a table that holds only the member's state.
private fun Statement.writesMemberState(): Boolean {
    val text = sql.trim()

    if (!WRITE.containsMatchIn(text)) return false

    val table = Regex("""^\s*(?:UPDATE|INSERT INTO|DELETE FROM)\s+(\w+)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)
    val assigned = text.substringBefore("WHERE").substringBefore("VALUES").substringBefore("SELECT")

    return table in MEMBER_TABLES || "user_" in assigned
}

private val memberWrites: List<Statement> by lazy {
    SQL_FOLDER.listFiles { file -> file.extension == "sq" }.orEmpty().flatMap(::statementsOf)
        .filter { it.writesMemberState() }
}

class WriteFunnelGateTest {

    @Test
    fun theWritesOfTheMembersStateAreFound() {
        val names = memberWrites.map { "${it.queries}.${it.label}" }.toSet()

        assertTrue(names.containsAll(setOf(
            "novelQueries.update", "chapterQueries.setRead", "chapterQueries.carryOver", "chapter_positionQueries.set",
            "historyQueries.upsert", "novel_categoryQueries.setMember", "chapterQueries.readFromSync",
        )))

        assertTrue(names.none { it.endsWith(".updateRemote") || it.endsWith(".updateState") })
    }

    @Test
    fun noWriteOfTheMembersStateEscapesTheFunnels() {
        val escapes = MAIN_FOLDER.walkTopDown().filter { it.extension == "kt" && it.name !in FUNNELS }.flatMap { file ->
            val text = file.readText()

            memberWrites.filter { it.queries in text && ".${it.label}(" in text }
                .map { "${file.name} may call ${it.queries}.${it.label}" }
        }.toList()

        assertEquals(emptyList<String>(), escapes)
    }
}
