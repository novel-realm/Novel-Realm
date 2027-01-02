package com.novelrealm.mobile.core.data.extension.identity

private const val SEPARATOR = ':'
private val PLAIN = (('a'..'z') + ('A'..'Z') + ('0'..'9') + listOf('.', '_', '~', '-')).map { it.code.toByte() }.toSet()

/**
 * The fixed name of the extension [id] of [repository], such as `lnreader:royalroad`: what the library, the account and
 * the server know its source by, and what its number is computed from. The version, the title and the language of an
 * extension change, and never its name. The other characters an author gives an id are written as in an address.
 */
fun extensionName(repository: String, id: String): String = repository + SEPARATOR +
    id.encodeToByteArray().joinToString("") { if (it in PLAIN) it.toInt().toChar().toString() else "%%%02X".format(it) }

/** Whether [key] names a source of a repository, rather than a site of the app. */
fun isExtensionName(key: String): Boolean = SEPARATOR in key
