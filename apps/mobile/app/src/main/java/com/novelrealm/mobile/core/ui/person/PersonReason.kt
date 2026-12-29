package com.novelrealm.mobile.core.ui.person

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.avatar.NrOverlapSpec
import com.novelrealm.mobile.core.designsystem.avatar.NrOverlapStack
import com.novelrealm.mobile.core.designsystem.count.namesAndOthers
import com.novelrealm.mobile.core.designsystem.count.pairOrFirst
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.text.styledStringResource
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover

data class NovelFace(val id: Long, val title: String, val coverUrl: String?)

/** Why a reader is suggested; [SharedNovels] and [FollowedBy] show up to three of [count]. */
sealed interface PersonReason {
    data class SharedNovels(val novels: List<NovelFace>, val count: Long) : PersonReason
    data class FollowedBy(val faces: List<PersonIdentity>, val count: Long) : PersonReason
    data object Active : PersonReason
}

private const val SHOWN = 3
private val CoverSize = DpSize(NrSpace.md, NrSocialGeometry.coverHeight)
private val CoverOverlap = NrSpace.xs
private val CoverCorner = NrShape.fine
private val MiniFace = NrSpace.lg
private val MiniFaceOverlap = NrSocialGeometry.lineGap
private val FaceOverlap = NrSpace.sm

internal fun PersonReason.text(): UiText = when (this) {
    is PersonReason.SharedNovels -> {
        val title = novels.firstOrNull()?.title

        if (count == 1L && title != null) UiText.Resource(R.string.ui_person_also_reads_label, listOf(title))
        else UiText.Plural(R.plurals.ui_person_shared_count, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            listOf(count))
    }
    is PersonReason.FollowedBy -> followedBy(this)
    PersonReason.Active -> UiText.Resource(R.string.ui_person_active_label)
}

private fun followedBy(reason: PersonReason.FollowedBy): UiText {
    val total = reason.count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val named = reason.faces.pairOrFirst(total).map { UiText.Raw(it.pseudo) }

    return UiText.Resource(R.string.ui_person_followed_by_label, listOf(namesAndOthers(named, total)))
}

@Composable
internal fun UiText.personDetail(lowercase: Boolean = false): AnnotatedString {
    val styled = if (this is UiText.Resource && id == R.string.ui_person_also_reads_label) {
        styledStringResource(id, args.single()) { SpanStyle(fontStyle = FontStyle.Italic) }
    } else AnnotatedString(resolve())

    if (!lowercase || styled.isEmpty()) return styled

    val locale = LocalConfiguration.current.locales[0]

    return buildAnnotatedString {
        append(styled.subSequence(0, 1).text.lowercase(locale))
        append(styled.subSequence(1, styled.length))
    }
}

/** The covers or the faces a reason shows before its sentence, small enough to sit in a line of text. */
@Composable
internal fun ReasonFaces(reason: PersonReason, modifier: Modifier = Modifier) {
    when (reason) {
        is PersonReason.SharedNovels -> reason.novels.take(SHOWN).takeIf { it.isNotEmpty() }?.let { novels ->
            NrOverlapStack(NrOverlapSpec(novels.size, CoverSize, CoverOverlap, CoverCorner), modifier) { index ->
                NovelCover(novels[index].coverUrl, null, Modifier.fillMaxSize(),
                    CoverFrame(shape = CoverCorner, fallbackTitle = novels[index].title))
            }
        }
        is PersonReason.FollowedBy -> reason.faces.take(SHOWN).takeIf { it.isNotEmpty() }?.let { faces ->
            val size = DpSize(MiniFace, MiniFace)

            NrOverlapStack(NrOverlapSpec(faces.size, size, MiniFaceOverlap, NrShape.circle), modifier) { index ->
                val face = faces[index]
                UserAvatar(AvatarIdentity(face.id, face.pseudo, face.avatarUrl), MiniFace)
            }
        }
        PersonReason.Active -> Unit
    }
}

/** Up to three overlapping faces, as « Suivi par … » shows them. */
@Composable
fun FaceStack(faces: List<PersonIdentity>, modifier: Modifier = Modifier) {
    val size = DpSize(NrAvatarSize.face, NrAvatarSize.face)

    NrOverlapStack(NrOverlapSpec(faces.size, size, FaceOverlap, NrShape.circle), modifier) { index ->
        val face = faces[index]
        UserAvatar(AvatarIdentity(face.id, face.pseudo, face.avatarUrl), NrAvatarSize.face)
    }
}
