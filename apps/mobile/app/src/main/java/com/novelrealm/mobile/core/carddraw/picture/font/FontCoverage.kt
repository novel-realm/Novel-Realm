package com.novelrealm.mobile.core.carddraw.picture.font

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.BitSet

private const val CMAP = 0x636D6170
private const val HEADER_BYTES = 12
private const val RECORD_BYTES = 16
private const val SEARCH_FIELDS = 6
private const val SEGMENT_MAPPING = 4
private const val UNICODE = 0
private const val WORD = 2
private const val NOT_DEFINED = 0

/** Paint.hasGlyph includes system fallbacks. Each bundled voice has a Unicode format 4 cmap of its own. */
internal fun fontCoverage(stream: InputStream): BitSet = DataInputStream(stream).use { font ->
    glyphsOf(font.characterMap())
}

private fun glyphsOf(table: ByteBuffer): BitSet {
    val offset = table.unicodeOffset()

    table.position(offset)
    check(table.char.code == SEGMENT_MAPPING)
    table.skip(WORD * 2)

    val segments = table.char.code / WORD
    table.skip(SEARCH_FIELDS)

    val ends = table.codes(segments)
    table.skip(WORD)

    val starts = table.codes(segments)
    val deltas = table.codes(segments)
    val glyphs = BitSet()

    for (index in starts.indices) {
        val first = starts[index]
        val position = table.position()
        val range = table.char.code

        for (code in first..ends[index]) {
            val raw = if (range == 0) code else table.getChar(position + range + WORD * (code - first)).code

            if ((range == 0 || raw != NOT_DEFINED) && (raw + deltas[index]).toChar().code != NOT_DEFINED) {
                glyphs.set(code)
            }
        }
    }

    return glyphs
}

private fun DataInputStream.characterMap(): ByteBuffer {
    skipBytes(Int.SIZE_BYTES)

    val count = readUnsignedShort()
    skipBytes(SEARCH_FIELDS)

    val records = ByteBuffer.wrap(ByteArray(count * RECORD_BYTES).also(::readFully))

    repeat(count) {
        val tag = records.int
        records.skip(Int.SIZE_BYTES)

        val offset = records.int
        val length = records.int

        if (tag == CMAP) {
            val distance = offset - HEADER_BYTES - records.capacity()
            check(skipBytes(distance) == distance)

            return ByteBuffer.wrap(ByteArray(length).also(::readFully))
        }
    }

    error("Missing character map")
}

private fun ByteBuffer.unicodeOffset(): Int {
    skip(WORD)

    repeat(char.code) {
        val platform = char.code
        skip(WORD)

        val offset = int

        if (platform == UNICODE && getChar(offset).code == SEGMENT_MAPPING) return offset
    }

    error("Missing Unicode character map")
}

private fun ByteBuffer.skip(size: Int) {
    position(position() + size)
}

private fun ByteBuffer.codes(size: Int) = IntArray(size) { char.code }
