package com.novelrealm.mobile.core.data.sheetreport

import com.novelrealm.mobile.core.data.chapter.Chapter

/**
 * The chapters a report sends, from the site's complete list of a novel ([rows], newest first by their order) and the
 * chapters the server already named ([linked]). The first report sends the whole list. Afterwards a delta of the new
 * chapters goes only when each of them comes after the newest linked one: a chapter the site inserted mid-list goes
 * with the whole list again, so that the server sees where it stands and marks it listed late. A chapter whose address
 * is longer than the server keeps is never sent, nor taken as one it has yet to name. An empty answer means the server
 * knows every other chapter.
 */
internal fun chaptersToReport(rows: List<Chapter>, linked: Set<Long>): List<Chapter> {
    val listed = rows.filterNot { it.provisional || it.removedAt != null }
        .filter { addressOf(it.url).length <= SheetLimits.ADDRESS }
    val newestLinked = listed.filter { it.id in linked }.minOfOrNull { it.sourceOrder } ?: return listed
    val fresh = listed.filter { it.id !in linked }

    return if (fresh.all { it.sourceOrder < newestLinked }) fresh else listed
}
