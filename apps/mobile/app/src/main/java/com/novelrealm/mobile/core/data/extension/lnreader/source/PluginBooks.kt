package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.extension.lnreader.engine.pluginJson
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginCall
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginProgram
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginRunner
import com.novelrealm.mobile.core.data.source.catalogue.NoChaptersException
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How long an answer waits for its other half to be asked for. */
private val WAIT_FOR_OTHER_HALF = 15.seconds

/** What the app asks of a novel. */
internal enum class BookPart { DETAILS, CHAPTERS, BOTH }

/**
 * The novels of [program]. It gives the details and the chapters of a novel in one answer, and the app asks for them
 * one after the other: the answer to the first serves the second.
 */
internal class PluginBooks(
    private val program: PluginProgram,
    private val runner: PluginRunner,
    private val hasPages: Boolean,
) {
    private class Half(val book: PluginNovel, val part: BookPart, val at: Long = System.nanoTime()) {
        val isFresh get() = System.nanoTime() - at < WAIT_FOR_OTHER_HALF.inWholeNanoseconds
    }

    private val lock = Mutex()
    private var half: Half? = null

    suspend fun open(novel: SNovel, part: BookPart): PluginNovel = lock.withLock {
        val kept = half?.takeIf { it.book.path == novel.url && it.part != part && it.isFresh }

        if (kept != null && part != BookPart.BOTH) return@withLock kept.book.also { half = null }

        pluginJson.decodeFromString<PluginNovel>(runner.run(program, PluginCall("novel", novel.url)).data)
            .also { book -> half = Half(book, part).takeIf { part != BookPart.BOTH } }
    }

    /**
     * The chapters of [book], the newest page first. The first page came with the book, unless the program leaves it
     * to be asked for like the others.
     */
    fun pages(book: PluginNovel): Flow<List<SChapter>> = flow {
        val given = book.chapters.map(PluginChapter::row)
        val asked = pagesToAsk(book)

        if (given.isEmpty() && asked.isEmpty()) throw NoChaptersException(book.path)

        asked.reversed().forEach { emit(page(book, it)) }

        if (given.isNotEmpty()) emit(given)
    }

    private fun pagesToAsk(book: PluginNovel): IntRange {
        val first = if (book.chapters.isEmpty()) 1 else 2

        return if (hasPages) first..book.totalPages else IntRange.EMPTY
    }

    private suspend fun page(book: PluginNovel, page: Int): List<SChapter> {
        val answer = runner.run(program, PluginCall("page", book.path, page)).data

        return pluginJson.decodeFromString<PluginNovel>(answer).chapters.map(PluginChapter::row)
    }
}
