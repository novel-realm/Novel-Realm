package com.novelrealm.mobile.core.data.sheetreport

import com.novelrealm.client.model.SheetChapterRequest
import com.novelrealm.client.model.SheetReportRequest
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.novel.Novel
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.jsonPrimitive

/** The limits of `POST /api/sheets`, which a longer sheet or field would break: the report keeps within them. */
internal object SheetLimits {
    const val CHAPTERS_PER_CALL = 2_000
    const val CHAPTERS_PER_EDITION = 20_000
    const val ADDRESS = 512
    const val TITLE = 255
    const val AUTHOR = 255
    const val COVER = 500
    const val CHAPTER_NAME = 1_000
    const val NUMBER_SCALE = 2
    val NUMBER_MAX = BigDecimal("99999999.99")
}

private const val SECURE_SCHEME = "https://"
private const val SCHEME_RELATIVE = "//"
private val WEB_ROOTS = listOf("http://", SECURE_SCHEME, SCHEME_RELATIVE)

/** What ends the host of an address: its path, or its query or fragment when it has none. */
private val PAGE_STARTS = charArrayOf('/', '?', '#')

/**
 * A novel of the phone as the server keeps it: the [novel] at its address on the source of the site file [siteKey], in
 * [language], and the [chapters] to report, rows of the phone in any order. [joinWorkId] is the server's work of the
 * novel a migration moved here from, which a first report joins as another edition (card 311).
 */
data class SourceSheet(
    val siteKey: String,
    val language: String,
    val novel: Novel,
    val chapters: List<Chapter>,
    val joinWorkId: Long? = null,
)

/**
 * The work the server keeps for a reported sheet, the novel its page opens, and the edition of that source, with the
 * server's id and number of each reported chapter by its address as the server keeps it ([addressOf]). [created] says
 * the report created the work, which no member has read yet.
 */
data class ReportedSheet(
    val novelId: Long,
    val editionId: Long,
    val chapterIds: Map<String, Long> = emptyMap(),
    val numbers: Map<String, Int> = emptyMap(),
    val created: Boolean = false,
) {

    /** The server's id of the chapter the source lists at [url], once reported. */
    fun chapterIdOf(url: String): Long? = chapterIds[addressOf(url)]

    /** The number the server gives the chapter the source lists at [url], once reported. */
    fun numberOf(url: String): Int? = numbers[addressOf(url)]
}

/**
 * The address of a page as the server keeps it: a source's address of a page of its site, without the scheme and host
 * the server strips from it, so that a page asked about or found in a report's answer is named as the server names it.
 */
fun addressOf(url: String): String {
    val scheme = WEB_ROOTS.firstOrNull { url.startsWith(it, ignoreCase = true) } ?: return url
    val page = url.indexOfAny(PAGE_STARTS, scheme.length)

    return when {
        page < 0 -> "/"
        url[page] == '/' -> url.substring(page)
        else -> "/" + url.substring(page)
    }
}

/**
 * The reports of [this] sheet: the chapters in reading order, oldest first as the server numbers them, in calls of at
 * most [SheetLimits.CHAPTERS_PER_CALL]; every call carries the fields of the novel, so that any of them can go alone.
 * The site lists the newest first, so the reading order is the site's order read backwards. The addresses go as the
 * source gives them, which the server reduces to the path on the site's host; on another host it refuses the novel, or
 * leaves the chapter out.
 */
internal fun SourceSheet.requests(): List<SheetReportRequest> {
    val chapters = chapters.sortedByDescending { it.sourceOrder }
        .take(SheetLimits.CHAPTERS_PER_EDITION)
        .map(Chapter::request)
    val slices = chapters.chunked(SheetLimits.CHAPTERS_PER_CALL).ifEmpty { listOf(emptyList()) }

    return slices.map { slice -> novel.request(siteKey, language, slice).copy(joinWorkId = joinWorkId) }
}

private fun Novel.request(siteKey: String, language: String, chapters: List<SheetChapterRequest>) =
    SheetReportRequest(
        address = url,
        chapters = chapters,
        language = language,
        source = siteKey,
        title = title.take(SheetLimits.TITLE),
        author = author?.takeIf { it.isNotBlank() }?.take(SheetLimits.AUTHOR),
        coverUrl = thumbnailUrl?.let(::secureCover),
    )

private fun Chapter.request() = SheetChapterRequest(
    address = url,
    name = name.takeIf { it.isNotBlank() }?.take(SheetLimits.CHAPTER_NAME),
    number = chapterNumber.takeIf { isRecognizedNumber }?.let { BigDecimal(it.toString()).setScale(
        SheetLimits.NUMBER_SCALE, RoundingMode.HALF_UP) }?.takeIf { it <= SheetLimits.NUMBER_MAX },
    publishedAt = dateUpload?.toString(),
)

/** The server keeps a cover only at an https address of at most [SheetLimits.COVER] characters. */
private fun secureCover(url: String): String? {
    val secure = if (url.startsWith(SCHEME_RELATIVE)) "https:$url" else url

    return secure.takeIf { it.startsWith(SECURE_SCHEME, ignoreCase = true) && it.length <= SheetLimits.COVER }
        ?.takeIf { it.none(Char::isWhitespace) }
}

/**
 * The work and the edition of the reports of one sheet, with the id and the number of each of its chapters by address;
 * the first call is the one that creates the work.
 */
internal fun List<SheetReportResponse>.reportedSheet(): ReportedSheet {
    val last = last()
    val chapters = flatMap { it.chapters }

    return ReportedSheet(last.novelId, last.editionId, chapters.associate { it.address to it.id },
        chapters.associate { it.address to it.chapterNumber }, first().created)
}

/**
 * A decimal of the API, such as the number of a chapter, as a JSON number written and read digit for digit: the
 * generated client leaves its serializer to the app.
 */
object DecimalNumberSerializer : KSerializer<BigDecimal> {

    override val descriptor = PrimitiveSerialDescriptor("DecimalNumber", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        val plain = value.toPlainString()

        if (encoder is JsonEncoder) encoder.encodeJsonElement(JsonUnquotedLiteral(plain))
        else encoder.encodeString(plain)
    }

    override fun deserialize(decoder: Decoder): BigDecimal =
        if (decoder is JsonDecoder) BigDecimal(decoder.decodeJsonElement().jsonPrimitive.content)
        else BigDecimal(decoder.decodeString())
}
