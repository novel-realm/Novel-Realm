package com.novelrealm.mobile.core.data.tabbadge

import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRepository
import kotlinx.coroutines.flow.Flow

/** What the badges of the tabs count, as Mihon's: the new chapters not seen yet and the extensions to update. */
class TabBadgeRepository(libraryUpdates: LibraryUpdateRepository, val extensionUpdates: Flow<Int>) {
    val newChapters: Flow<Long> = libraryUpdates.unseen
}
