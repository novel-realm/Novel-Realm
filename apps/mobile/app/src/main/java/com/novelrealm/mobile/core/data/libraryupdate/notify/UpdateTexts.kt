// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateNotifier.kt
// and LibraryUpdateWorker.kt. Modified for Novel Realm: the chapters' description and the file of the failures as
// functions of values, the words in UiText.
package com.novelrealm.mobile.core.data.libraryupdate.notify

import android.content.Context
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateError
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateFailure
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber
import com.novelrealm.mobile.core.ui.siteerror.siteErrorText
import java.io.File

/** Mihon names at most this many chapters in a notification, then counts the others. */
internal const val NAMED_CHAPTERS = 5

private const val ERROR_FILE = "library_update/errors.txt"

/**
 * Mihon's words for the new chapters of a novel: their numbers, the first [NAMED_CHAPTERS] then a count of the others,
 * or a count alone when none has a number.
 */
internal fun chaptersDescription(chapters: List<Chapter>): UiText {
    val numbers = chapters.filter { it.isRecognizedNumber }.sortedBy { it.chapterNumber }
        .map { formatChapterNumber(it.chapterNumber) }.distinct()
    val others = chapters.size - numbers.size
    val unnamed = numbers.size - NAMED_CHAPTERS

    return when {
        numbers.isEmpty() -> UiText.Plural(R.plurals.notification_library_chapters_generic_message, chapters.size)
        numbers.size == 1 && others == 0 ->
            UiText.Resource(R.string.notification_library_chapter_single_message, numbers)
        numbers.size == 1 ->
            UiText.Resource(R.string.notification_library_chapter_single_and_more_message, numbers + others)
        unnamed > 0 -> UiText.Plural(R.plurals.notification_library_chapters_multiple_and_more_message, unnamed,
            listOf(numbers.take(NAMED_CHAPTERS).joinToString(", "), unnamed))
        else -> UiText.Resource(R.string.notification_library_chapters_multiple_message, listOf(numbers.joinToString()))
    }
}

/** What the file of the failures says of [error]. */
internal fun errorLabel(error: UpdateError): UiText = when (error) {
    UpdateError.SourceNotFound -> UiText.Resource(R.string.notification_library_source_not_found_error)
    UpdateError.NoChapters -> UiText.Resource(R.string.notification_library_no_chapters_error)
    is UpdateError.Site -> siteErrorText(error.cause)
}

/** Mihon's file of the failures: [title], then each error, the sources it happened on, and their novels. */
internal fun errorFileText(title: String, failures: List<UpdateFailure>, label: (UpdateError) -> String): String =
    buildString {
        append(title).append("\n\n")
        failures.groupBy { label(it.error) }.forEach { (error, novels) ->
            append("\n! ").append(error).append('\n')
            novels.groupBy { it.source }.forEach { (source, inSource) ->
                append("  # ").append(source).append('\n')
                inSource.forEach { append("    - ").append(it.novel.title).append('\n') }
            }
        }
    }

/** Writes the file of the failures in the cache, where the notification's file provider shares it from. */
internal fun writeErrorFile(context: Context, failures: List<UpdateFailure>): File {
    val file = File(context.cacheDir, ERROR_FILE).apply { parentFile?.mkdirs() }
    val title = context.getString(R.string.notification_library_errors_file_title)

    file.writeText(errorFileText(title, failures) { errorLabel(it).resolve(context) })

    return file
}
