package com.novelrealm.mobile.core.ui.novel

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** A number at the start of a title, or after one word. Three digits after its mark are thousands: « 10,000 Years ». */
private val LeadingNumber = Regex("""^\s*(?:\p{L}+\.?\s*)?(\d+(?:[.,]\d{1,2})?)(?!\d|[.,]\d)""")

/**
 * The title of a chapter as the site names it, or its number where the site gives it no name. [chapterNumber] is the
 * number the phone recognized, -1 when it read none.
 */
fun chapterDisplayTitle(title: String, chapterNumber: Double): UiText =
    if (title.isNotBlank()) UiText.Raw(title) else chapterLine("", chapterNumber)

/** Mihon's form of a chapter number: up to three decimals, none when it is whole. */
fun formatChapterNumber(number: Number): String {
    val value = number.toDouble()

    // Nearly every number is whole, and a formatter for each would hold the screen on a novel of thousands of chapters
    return if (value % 1.0 == 0.0) value.toLong().toString()
        else DecimalFormat("#.###", DecimalFormatSymbols(Locale.ROOT)).format(value)
}

/**
 * A chapter on one line: its number, long or [short], then its title, or the title alone when it opens on that number.
 * A chapter whose site gives no number, null or negative here, shows its title alone, never a number made up for it.
 */
fun chapterLine(title: String, chapterNumber: Number?, short: Boolean = false): UiText {
    val shown = title.trim()
    val number = chapterNumber?.takeIf { it.toDouble() >= 0 }

    return when {
        number == null && shown.isEmpty() -> UiText.Resource(R.string.common_chapter_label)
        number == null || titleNamesNumber(shown, number) -> UiText.Raw(shown)
        shown.isEmpty() -> numberLabel(number, short)
        else -> UiText.Resource(R.string.ui_chapter_title_label, listOf(numberLabel(number, short), shown))
    }
}

/**
 * [chapterLine] behind a spoiler veil: a chapter its site does not number cannot be named without its title, which may
 * give away what happens there.
 */
fun veiledChapterLine(chapterNumber: Number?, short: Boolean = false): UiText =
    if (chapterNumber == null || chapterNumber.toDouble() < 0) UiText.Resource(R.string.ui_chapter_unread_label)
    else numberLabel(chapterNumber, short)

/**
 * How a notice names a chapter its site does not number, null for any other: by its title, which the server keeps back
 * behind the veil until the member has read the chapter.
 */
internal fun unnumberedChapterLine(chapter: ChapterRefResponse?, veiled: Boolean): UiText? =
    chapter?.takeIf { it.number == null }?.let {
        if (veiled && it.title.isBlank()) veiledChapterLine(null) else chapterLine(it.title, null)
    }

/** A chapter where its line has no room: « Ch. 12.5 », or its title when its site gives it no number. */
fun chapterReference(title: String, chapterNumber: Number?): UiText =
    if (chapterNumber == null || chapterNumber.toDouble() < 0) chapterLine(title, null)
    else numberLabel(chapterNumber, short = true)

private fun numberLabel(number: Number, short: Boolean): UiText {
    val resource = if (short) R.string.common_chapter_number_short else R.string.common_chapter_number

    return UiText.Resource(resource, listOf(formatChapterNumber(number)))
}

/**
 * Whether [title] opens on the chapter's own number, alone or after one word in any language: « Chapitre 12 »,
 * « Chapter 12.5 - Nightmare », « Ch. 12 », « 12. L'éveil ». « Chapter 120 » and « Chapter 12.5 » do not name 12.
 */
fun titleNamesNumber(title: String, chapterNumber: Number): Boolean =
    LeadingNumber.find(title)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        ?.let(::formatChapterNumber) == formatChapterNumber(chapterNumber)

internal fun chapterCountLabel(total: Int, visible: Int? = null): UiText =
    if (visible == null) UiText.Plural(R.plurals.ui_chapter_total_count, total)
    else UiText.Plural(R.plurals.ui_chapter_visible_count, visible, listOf(visible, total))
