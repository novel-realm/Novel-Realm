package com.novelrealm.mobile.core.data.extension.identity

import okhttp3.HttpUrl

/** The repositories the app names itself, by the name their address would give them. */
private val SHORT_NAMES = mapOf("lnreader.lnreader-plugins" to "lnreader")

private const val PAGES = ".github.io"
private const val PROJECTS = "https://github.com/"
private val GITHUB = setOf("github.com", "www.github.com", "raw.githubusercontent.com")
private val UNSAFE = Regex("[^a-z0-9._~-]+")

/**
 * The name of the repository that publishes the list at [link], the first half of the name of each of its sources. It
 * holds the account and the project alone: a list that moves to another branch, as LNReader's does at each of its
 * versions, stays the same repository, and every phone gives it the same name without asking the server. A list outside
 * of GitHub is named after its host and its folder, with a `~` that no project of GitHub can hold.
 */
fun repositoryKeyOf(link: HttpUrl): String {
    val name = (projectOf(link) ?: folderOf(link)).lowercase().replace(UNSAFE, "-")

    return SHORT_NAMES[name] ?: name
}

/** The page a person reads of the repository that lists at [link]: its project on GitHub, or the folder of the list. */
fun repositoryPageOf(link: HttpUrl): String =
    projectOf(link)?.let { PROJECTS + it.replaceFirst('.', '/') } ?: (link.resolve(".") ?: link).toString()

/** What the screens call the repository that lists at [link]: its project on GitHub, or the address of its page. */
fun repositoryTitleOf(link: HttpUrl): String =
    repositoryPageOf(link).removePrefix(PROJECTS).substringAfter("://").trimEnd('/')

private fun projectOf(link: HttpUrl): String? {
    val path = link.pathSegments.filter(String::isNotEmpty)
    val account = link.host.removeSuffix(PAGES)

    return when {
        link.host in GITHUB && path.size > 2 -> "${path[0]}.${path[1]}"
        link.host == "cdn.jsdelivr.net" && path.size > 2 && path[0] == "gh" ->
            "${path[1]}.${path[2].substringBefore('@')}"
        account == link.host -> null
        path.size > 1 -> "$account.${path[0]}"
        else -> "$account.${link.host}"
    }
}

private fun folderOf(link: HttpUrl): String =
    "${link.host}~" + link.pathSegments.dropLast(1).filter(String::isNotEmpty).joinToString("~")
