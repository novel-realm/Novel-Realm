package com.novelrealm.mobile.core.data.extension.repos

import com.novelrealm.mobile.core.data.extension.manager.JsonFiles
import java.io.File
import java.io.IOException
import kotlinx.serialization.builtins.ListSerializer

private const val REPOSITORIES = "repositories.json"

private const val CHECKED = "checked"

/** The repositories the member added and the last list of each, as files under [root], whatever account is open. */
class RepositoryFiles(root: File) {
    private val files = JsonFiles(root)

    fun repositories(): List<ExtensionRepository> =
        files.read(REPOSITORIES, ListSerializer(ExtensionRepository.serializer())).orEmpty()

    // A new link writes beside the old list. Only replacing the repositories file switches both at once.
    fun change(
        before: List<ExtensionRepository>,
        key: String,
        found: RepositoryLink.Found?,
    ): List<ExtensionRepository> {
        val previous = before.firstOrNull { it.key == key }
        val next = found?.repository?.copy(alternateList = previous?.alternateList == false)
        val changed = when {
            next == null -> before.filter { it.key != key }
            previous == null -> before + next
            else -> before.map { if (it.key == key) next else it }
        }

        if (next != null) keepList(next, found.list)

        files.write(REPOSITORIES, ListSerializer(ExtensionRepository.serializer()), changed)
        previous?.let { files.store.delete(listPath(it)) }

        return changed
    }

    /** The last list of [repository], null before the first one. */
    fun list(repository: ExtensionRepository): String? =
        files.store.read(listPath(repository))?.decodeToString()

    fun refreshList(repository: ExtensionRepository, list: String): Boolean = try {
        keepList(repository, list)
        true
    } catch (_: IOException) {
        false
    }

    private fun keepList(repository: ExtensionRepository, list: String) =
        files.store.write(listPath(repository), list.encodeToByteArray())

    /** When the lists were last asked for, by the clock of the phone. */
    var checkedAt: Long?
        get() = files.store.read(CHECKED)?.decodeToString()?.toLongOrNull()
        set(value) = files.store.write(CHECKED, value.toString().encodeToByteArray())

    private fun listPath(repository: ExtensionRepository) =
        if (repository.alternateList) "lists/alternate/${repository.key}" else "lists/${repository.key}"
}
