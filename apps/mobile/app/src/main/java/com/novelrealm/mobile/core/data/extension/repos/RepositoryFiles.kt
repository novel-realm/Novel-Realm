package com.novelrealm.mobile.core.data.extension.repos

import com.novelrealm.mobile.core.data.extension.manager.JsonFiles
import java.io.File
import java.io.IOException
import kotlinx.serialization.builtins.ListSerializer

private const val REPOSITORIES = "repositories.json"

/** The repositories the member added and the last list of each, as files under [root], whatever account is open. */
class RepositoryFiles(root: File) {
    private val files = JsonFiles(root)

    fun repositories(): List<ExtensionRepository> =
        files.read(REPOSITORIES, ListSerializer(ExtensionRepository.serializer())).orEmpty()

    // The repositories come before the list: a list cut short is asked for again, a repository forgotten is not.
    fun change(
        before: List<ExtensionRepository>,
        key: String,
        found: RepositoryLink.Found?,
    ): List<ExtensionRepository> {
        val next = found?.repository
        val changed = when {
            next == null -> before.filter { it.key != key }
            before.none { it.key == key } -> before + next
            else -> before.map { if (it.key == key) next else it }
        }

        files.write(REPOSITORIES, ListSerializer(ExtensionRepository.serializer()), changed)

        if (found == null) files.store.delete(listPath(key)) else keepList(key, found.list)

        return changed
    }

    /** The last list the repository [key] answered, null before the first one. */
    fun list(key: String): String? = files.store.read(listPath(key))?.decodeToString()

    fun refreshList(key: String, list: String): Boolean = isWritten { keepList(key, list) }

    private fun keepList(key: String, list: String) = files.store.write(listPath(key), list.encodeToByteArray())

    private fun isWritten(write: () -> Unit): Boolean = try {
        write()
        true
    } catch (_: IOException) {
        false
    }

    private fun listPath(key: String) = "lists/$key"
}
