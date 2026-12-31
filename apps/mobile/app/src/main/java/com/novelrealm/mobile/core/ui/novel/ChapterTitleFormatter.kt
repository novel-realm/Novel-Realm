package com.novelrealm.mobile.core.ui.novel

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

private val ChapterPrefixes = setOf("", "ch", "chapter", "chapitre")

/** Some sites prefix a heading twice, as in "Chapter 7 - 7: Slave Caravan". Keep the original name in the draft. */
internal fun attachmentChapterLine(title: String, chapterNumber: Number?, short: Boolean = true): UiText {
    if (chapterNumber == null || chapterNumber.toDouble() < 0) return chapterLine(title, null)

    val number = numberLabel(chapterNumber, short)
    val heading = title.chapterHeading(chapterNumber)

    return if (heading.isEmpty()) number
    else UiText.Resource(R.string.ui_attachment_chapter_label, listOf(number, heading))
}

internal fun String.chapterHeading(number: Number): String {
    val expected = formatChapterNumber(number)

    fun strip(text: String, repeated: Boolean): String {
        val match = LeadingNumber.find(text) ?: return text
        val digits = match.groupValues[1]
        val start = match.value.substringBefore(digits).trim().trimEnd('.').lowercase()
        val prefix = digits.replace(',', '.').toDoubleOrNull()?.let(::formatChapterNumber)
        val rest = text.substring(match.range.last + 1).trimStart()

        // A bare number can belong to the title, as in "Chapter 7 - 7 Wonders".
        val bare = repeated && start.isEmpty() && rest.firstOrNull()?.let { it !in ".:-–—" } == true

        return if (start !in ChapterPrefixes || prefix != expected || bare) text
        else rest.trimStart(' ', '.', ':', '-', '–', '—')
    }

    val title = trim()
    val heading = strip(title, repeated = false)

    return if (heading == title) title else strip(heading, repeated = true)
}

/**
 * [chapterLine] behind a spoiler veil: a chapter its site does not number cannot be named without its title, which may
 * give away what happens there.
 */
fun veiledChapterLine(chapterNumber: Number?, short: Boolean = false): UiText =
    if (chapterNumber == null || chapterNumber.toDouble() < 0) UiText.Resource(R.string.ui_chapter_unread_label)
    else numberLabel(chapterNumber, short)

/** A chapter where its line has no room: « Ch. 12.5 », or its title when its site gives it no number. */
fun chapterReference(title: String, chapterNumber: Number?): UiText =
    if (chapterNumber == null || chapterNumber.toDouble() < 0) chapterLine(title, null)
    else numberLabel(chapterNumber, short = true)

private fun numberLabel(number: Number, short: Boolean): UiText {
    val resource = if (short) R.string.common_chapter_number_short else R.string.common_chapter_number

    return UiText.Resource(resource, listOf(chapterNumberArgument(number)))
}

/** A format argument for [UiText.Resource]. Only a fractional number needs a localized decimal mark. */
internal fun chapterNumberArgument(number: Number): Any {
    val digits = formatChapterNumber(number)

    return if ('.' in digits) UiText.Resource(R.string.ui_chapter_decimal_label, digits.split('.')) else digits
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
