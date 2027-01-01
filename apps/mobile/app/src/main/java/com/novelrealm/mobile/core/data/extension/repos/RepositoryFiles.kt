package com.novelrealm.mobile.core.data.extension.repos

import com.novelrealm.mobile.core.data.extension.manager.JsonFiles
import java.io.File
import kotlinx.serialization.builtins.ListSerializer

private const val REPOSITORIES = "repositories.json"

private const val CHECKED = "checked"

/** The repositories the member added and the last list of each, as files under [root], whatever account is open. */
class RepositoryFiles(root: File) {
    private val files = JsonFiles(root)

    fun repositories(): List<ExtensionRepository> =
        files.read(REPOSITORIES, ListSerializer(ExtensionRepository.serializer())).orEmpty()

    fun keep(repositories: List<ExtensionRepository>) =
        files.write(REPOSITORIES, ListSerializer(ExtensionRepository.serializer()), repositories)

    /** The last list the repository [key] answered, null before the first one. */
    fun list(key: String): String? = files.store.read(listPath(key))?.decodeToString()

    fun keepList(key: String, list: String) = files.store.write(listPath(key), list.encodeToByteArray())

    fun dropList(key: String) = files.store.delete(listPath(key))

    /** When the lists were last asked for, by the clock of the phone. */
    var checkedAt: Long?
        get() = files.store.read(CHECKED)?.decodeToString()?.toLongOrNull()
        set(value) = files.store.write(CHECKED, value.toString().encodeToByteArray())

    private fun listPath(key: String) = "lists/$key"
}
