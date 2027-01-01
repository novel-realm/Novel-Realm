package com.novelrealm.mobile.core.data.extension

import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

const val LNREADER_LIST = "https://raw.githubusercontent.com/lnreader/lnreader-plugins/v3/list"

/** The extensions a repository lists, one per line as [TestEngine] reads them, and the [names] some had. */
class ListedExtensions(var list: String, private val names: FormerNames = FormerNames()) {

    private val site = SiteStub { request ->
        SiteAnswer(if (request.url.host == "files.test") "code of ${request.url.encodedPath}" else list)
    }

    /** A phone under [folder] with no repository yet. */
    fun phone(folder: File, scope: CoroutineScope, dispatcher: CoroutineDispatcher) =
        PhoneOfExtensions(folder, scope, dispatcher, site, names)
}

/** Adds the repository `lnreader`, whose extensions [PhoneOfExtensions.install] then finds. */
suspend fun PhoneOfExtensions.addLnReader() {
    store.add(store.find(LNREADER_LIST) as RepositoryLink.Found)
}
