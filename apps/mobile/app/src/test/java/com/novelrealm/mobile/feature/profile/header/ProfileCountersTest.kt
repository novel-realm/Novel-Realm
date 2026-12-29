package com.novelrealm.mobile.feature.profile.header

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileCountersTest {
    @Test
    fun theLineNamesTwoFollowersAndCountsTheOthersTheViewerFollows() {
        val lea = UiText.Raw("Lea")
        val marc = UiText.Raw("Marc")

        assertEquals(UiText.Resource(R.string.profile_known_followers_label, listOf(lea)),
            knownLine(listOf("Lea"), 1))
        assertEquals(UiText.Resource(R.string.profile_known_followers_label,
            listOf(UiText.Resource(R.string.common_names_pair, listOf(lea, marc)))),
            knownLine(listOf("Lea", "Marc"), 2))
        assertEquals(UiText.Resource(R.string.profile_known_followers_with_others,
            listOf(UiText.Plural(R.plurals.common_names_pair_and_others, 1, listOf(lea, marc, 1)))),
            knownLine(listOf("Lea", "Marc", "Ilyas"), 3))
        assertEquals(UiText.Resource(R.string.profile_known_followers_with_others,
            listOf(UiText.Plural(R.plurals.common_names_pair_and_others, 5, listOf(lea, marc, 5)))),
            knownLine(listOf("Lea", "Marc", "Ilyas"), 7))
    }
}
