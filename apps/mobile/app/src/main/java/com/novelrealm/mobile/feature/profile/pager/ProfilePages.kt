package com.novelrealm.mobile.feature.profile.pager

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.SharedShelfResponse
import com.novelrealm.mobile.feature.profile.activity.ProfileActivityPanel
import com.novelrealm.mobile.feature.profile.comments.ProfileCommentsPanel
import com.novelrealm.mobile.feature.profile.ownshelf.OwnShelvesPanel
import com.novelrealm.mobile.feature.profile.quotes.panel.ProfileQuotesPanel
import com.novelrealm.mobile.feature.profile.shelf.ProfileLibraryPanel
import com.novelrealm.mobile.feature.profile.stats.ProfileStatsPanel

/** A page of the pager: the panel of its [tab]. */
@Composable
fun ProfilePageContent(tab: ProfileTab, args: ProfileTabArgs, shelves: List<SharedShelfResponse>,
    modifier: Modifier = Modifier) {
    when (tab) {
        ProfileTab.Quotes -> ProfileQuotesPanel(args, modifier)
        ProfileTab.Comments -> ProfileCommentsPanel(args, modifier)
        ProfileTab.Activity -> ProfileActivityPanel(args, modifier)
        ProfileTab.Library -> if (args.member.owner && !args.member.preview) {
            OwnShelvesPanel(args, modifier)
        } else {
            ProfileLibraryPanel(args, shelves, modifier)
        }
        ProfileTab.Stats -> ProfileStatsPanel(args, modifier)
    }
}
