package com.novelrealm.mobile.core.database.write

/**
 * The lock of each novel, held by every writer of its chapter rows: the site's paged list, the server's list, the sync
 * that creates chapters, the link lane and a migration. Two writers of one novel then never interleave their pages.
 */
typealias NovelWriteLocks = KeyedLocks<Long>
