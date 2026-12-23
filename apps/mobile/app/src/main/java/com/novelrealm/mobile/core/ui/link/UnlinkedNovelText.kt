package com.novelrealm.mobile.core.ui.link

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

/** What every community surface says of a novel the server did not name: [refused], or not known yet. */
internal fun unlinkedNovelText(refused: Boolean): UiText = UiText.Resource(
    if (refused) R.string.ui_community_link_refused else R.string.ui_community_link_pending)
