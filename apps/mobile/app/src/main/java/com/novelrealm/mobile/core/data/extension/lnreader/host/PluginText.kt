package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import java.net.IDN
import java.nio.charset.Charset
import java.text.Collator
import java.util.Base64
import java.util.Locale

private const val BYTE_ORDER_MARK = "\uFEFF"

/** The name `web.js` gives to octets seen as one character each, as `atob` and `btoa` see them. */
private const val BINARY = "binary"

/** The labels of the encoding standard that Java names otherwise, or reads as an older and narrower set. */
private val RENAMED = mapOf(
    "utf8" to "UTF-8",
    "gbk" to "GB18030",
    "gb2312" to "GB18030",
    "x-gbk" to "GB18030",
    "latin1" to "windows-1252",
    "iso-8859-1" to "windows-1252",
    "ascii" to "windows-1252",
    "us-ascii" to "windows-1252",
    "sjis" to "windows-31j",
    "shift_jis" to "windows-31j",
    "shift-jis" to "windows-31j",
    "euc-kr" to "x-windows-949",
)

/** The texts and the octets of a program: what the engine alone lacks, or does slowly in its own language. */
@OptIn(ExperimentalUnsignedTypes::class)
internal fun QuickJs.bindText() {
    val collator = Collator.getInstance(Locale.ROOT)

    function("__decode") { (octets, label) -> octets.octets().decode(label.toString()) }
    function("__encode") { args -> args.first().toString().encodeToByteArray().asUByteArray() }
    function("__percent") { (text, label) ->
        text.toString().toByteArray(charsetOf(label.toString())).joinToString("") { "%%%02X".format(it) }
    }

    function("__btoa") { args ->
        Base64.getEncoder().encodeToString(args.first().toString().toByteArray(Charsets.ISO_8859_1))
    }

    function("__atob") { args ->
        val text = args.first().toString().filterNot { it.isWhitespace() }.trimEnd('=')

        Base64.getDecoder().decode(text).decode(BINARY)
    }

    function("__compare") { (left, right) -> collator.compare(left.toString(), right.toString()) }
    function("__host") { args -> runCatching { IDN.toASCII(args.first().toString()) }.getOrDefault("") }
}

internal fun ByteArray.decode(label: String): String =
    if (label == BINARY) String(this, Charsets.ISO_8859_1)
    else String(this, charsetOf(label)).removePrefix(BYTE_ORDER_MARK)

private fun charsetOf(label: String): Charset {
    val name = label.trim().lowercase()

    return Charset.forName(RENAMED[name] ?: name)
}

/** The octets of an argument, a `Uint8Array` or a text. */
@OptIn(ExperimentalUnsignedTypes::class)
internal fun Any?.octets(): ByteArray = when (this) {
    is UByteArray -> toByteArray()
    is ByteArray -> this
    else -> toString().encodeToByteArray()
}
