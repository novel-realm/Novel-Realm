package com.novelrealm.mobile.core.ui.person

import com.novelrealm.client.model.MemberFaceResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.client.model.NovelFaceResponse
import com.novelrealm.client.model.SuggestionKind
import com.novelrealm.client.model.SuggestionReasonResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.profilecard.FollowRelation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemberRowsTest {
    private fun member(relation: MemberRelationStatus, followsYou: Boolean = false, private: Boolean = false) =
        MemberSummaryResponse(avatarUrl = null, bio = null, followsYou = followsYou, id = 4, privateProfile = private,
            pseudo = "Lea", relation = relation)

    private fun reason(kind: SuggestionKind, count: Long) = SuggestionReasonResponse(faceCount = count,
        faces = listOf(MemberFaceResponse(null, 1, "Marc"), MemberFaceResponse(null, 2, "Ilyas")), kind = kind,
        novelCount = count, novels = listOf(NovelFaceResponse(null, 9, null, "Dune")))

    private fun followedBy(names: UiText) = UiText.Resource(R.string.ui_person_followed_by_label, listOf(names))

    @Test
    fun aFollowerNotFollowedBackGetsFollowBackAndTheViewersOwnRowNoPill() {
        assertEquals(FollowRelation.FollowBack, member(MemberRelationStatus.NONE, followsYou = true).followRelation())
        assertEquals(FollowRelation.Request, member(MemberRelationStatus.NONE, private = true).followRelation())
        assertEquals(FollowRelation.Pending, member(MemberRelationStatus.REQUESTED).followRelation())
        assertEquals(FollowRelation.Following,
            member(MemberRelationStatus.FOLLOWING, followsYou = true).followRelation())
        assertNull(member(MemberRelationStatus.SELF).followRelation())
    }

    @Test
    fun aCompactRowSaysTheRelationInOneWord() {
        assertEquals(UiText.Resource(R.string.ui_follow_following_label),
            relationLabel(MemberRelationStatus.FOLLOWING, followsYou = true))
        assertEquals(UiText.Resource(R.string.ui_follow_pending_label),
            relationLabel(MemberRelationStatus.REQUESTED, followsYou = false))
        assertEquals(UiText.Resource(R.string.ui_person_follows_you_label),
            relationLabel(MemberRelationStatus.NONE, followsYou = true))
        assertNull(relationLabel(MemberRelationStatus.NONE, followsYou = false))
    }

    @Test
    fun eachReasonReadsAsAFrenchSentence() {
        assertEquals(UiText.Resource(R.string.ui_person_also_reads_label, listOf("Dune")),
            reason(SuggestionKind.SHARED_NOVELS, 1).toPersonReason()?.text())
        assertEquals(UiText.Plural(R.plurals.ui_person_shared_count, 3, listOf(3L)),
            reason(SuggestionKind.SHARED_NOVELS, 3).toPersonReason()?.text())
        assertEquals(listOf("Dune"),
            (reason(SuggestionKind.SHARED_NOVELS, 1).toPersonReason()?.text() as UiText.Resource).args)
        assertEquals(followedBy(UiText.Resource(R.string.common_names_pair,
            listOf(UiText.Raw("Marc"), UiText.Raw("Ilyas")))),
            reason(SuggestionKind.FOLLOWED_BY, 2).toPersonReason()?.text())
        assertEquals(followedBy(UiText.Plural(R.plurals.common_name_and_others, 4, listOf(UiText.Raw("Marc"), 4))),
            reason(SuggestionKind.FOLLOWED_BY, 5).toPersonReason()?.text())
        assertNull(reason(SuggestionKind.FOLLOWS_YOU, 0).toPersonReason())
    }

    @Test
    fun theSecondLineSaysTheRelationThenTheReasonOrElseTheBio() {
        val follower = member(MemberRelationStatus.NONE, followsYou = true)
        val reason = reason(SuggestionKind.SHARED_NOVELS, 1).toPersonReason()

        assertEquals(
            listOf(UiText.Resource(R.string.ui_person_follows_you_label),
                UiText.Resource(R.string.ui_person_also_reads_label, listOf("Dune"))),
                    follower.toPersonRow(MemberRowLook(reason = reason)).detail())
        assertEquals(listOf(UiText.Resource(R.string.ui_person_also_reads_label, listOf("Dune"))),
            member(MemberRelationStatus.NONE).toPersonRow(MemberRowLook(reason = reason)).detail())
        assertEquals(listOf(UiText.Resource(R.string.ui_person_follows_you_label)),
            member(MemberRelationStatus.NONE, followsYou = true).toCompactRow().detail())
        assertEquals(listOf(UiText.Resource(R.string.ui_follow_following_label)),
            member(MemberRelationStatus.FOLLOWING).toCompactRow().detail())
        assertNull(member(MemberRelationStatus.NONE).toCompactRow().detail())
    }
}
