package com.novelrealm.mobile.feature.socialfeed.composer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.keyboard.FocusWhenResumed
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.socialfeed.composertools.BookCardEvents
import com.novelrealm.mobile.feature.socialfeed.composertools.ComposerAudience
import com.novelrealm.mobile.feature.socialfeed.composertools.ComposerBookCard
import com.novelrealm.mobile.feature.socialfeed.composertools.ComposerToolbar
import com.novelrealm.mobile.feature.socialfeed.composertools.ComposerTools
import com.novelrealm.mobile.feature.socialfeed.composertools.GalleryPictures

/**
 * The composer of the Fil, full screen: the cross, « Nouvelle publication » and « Publier », the member's face beside
 * their name and the field, as Threads lays them, what the post carries, its novel and who will see it, then the tools
 * above the keyboard. The draft is kept as it is written, silently; « Publier » closes at once and the post goes on in
 * the background.
 */
@Composable
internal fun ComposerScreen(navigation: ComposerNavigation, modifier: Modifier = Modifier,
    viewModel: ComposerViewModel = viewModel(factory = ComposerViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val send = viewModel::onAction
    val picker = rememberLauncherForActivityResult(GalleryPictures) {
        send(ComposerAction.AddImages(it))
    }

    val tools = ComposerTools(state.canAddImages || !state.imagesAllowed, state.canAddCard, state.canAnchor,
        state.draft.spoiler, {
            if (state.imagesAllowed) picker.launch(PostDraft.MAX_IMAGES - state.draft.images.size)
            else send(ComposerAction.AddImages(emptyList()))
        }, { send(ComposerAction.Open(ComposerSheet.Cards)) }, { send(ComposerAction.Open(ComposerSheet.Book)) },
        { send(ComposerAction.ToggleSpoiler) })

    MoveWhenResumed(state.closed) { navigation.published() }

    // The tools are the frame's bottom bar, so that a notice rises above them instead of covering them.
    val toolbar = @Composable { ComposerToolbar(tools, state.draft.text.length, PostDraft.MAX_TEXT) }

    NrScreen(NrFrame.Detail(composerBar(state, navigation, send), toolbar),
        NrScreenFeedback(notices = notices(state, send)), modifier) { padding ->
        ComposerBody(state, navigation, send, Modifier.fillMaxSize().padding(padding))
    }

    ComposerSheets(state, navigation, send)
}

/** The cross at the start, the title, « Publier » as a compact pill at the end, dimmed until the post has something. */
@Composable
private fun composerBar(state: ComposerUiState, navigation: ComposerNavigation, send: (ComposerAction) -> Unit) =
    NrTopBarSpec(stringResource(com.novelrealm.mobile.R.string.feed_new_post_title), navigation.back, closing = true) {
        NrPillButton(NrPillSpec(stringResource(com.novelrealm.mobile.R.string.common_publish),
            NrPillStyle.Accent, enabled = state.canPublish),
            { send(ComposerAction.Publish) }, Modifier.padding(end = NrSpace.lg))
    }

private fun notices(state: ComposerUiState, send: (ComposerAction) -> Unit): NrNoticeQueue? =
    state.message?.let { message ->
        NrNoticeQueue(listOf(NrNotice("composer-$message", message))) { _, _ -> send(ComposerAction.ClearMessage) }
    }

@Composable
private fun ComposerBody(state: ComposerUiState, navigation: ComposerNavigation, send: (ComposerAction) -> Unit,
    modifier: Modifier = Modifier) {
    val me = state.me
    val colors = materialAppearance().colors
    val gap = Modifier.padding(top = NrSpace.md)
    val alone = state.draft.run { card == null && images.isEmpty() && reviewId == null } && state.bookCard == null

    Row(modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(start = NrSpace.lg, end = NrSpace.lg, top = NrSpace.sm, bottom = NrSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        UserAvatar(AvatarIdentity(me?.id, me?.pseudo, me?.avatarUrl), AVATAR)
        Column(Modifier.weight(1f)) {
            me?.let { NrText(NrTextRole.PostName, it.pseudo, options = NrTextOptions(color = colors.ink)) }

            if (state.opened) ComposerField(state.draft.text, state.loaded && state.sheet == null,
                { send(ComposerAction.Write(it)) },
                Modifier.heightIn(min = if (alone) FIELD_HEIGHT else NrSpace.none))

            ComposerAttachment(state, navigation, send, gap)
            state.bookCard?.let { card ->
                ComposerBookCard(card, BookCardEvents({ send(ComposerAction.Open(ComposerSheet.Chapter)) },
                    { send(ComposerAction.RemoveBook) }), gap)
            }

            state.audience?.let { ComposerAudience(it, Modifier.padding(top = NrSpace.sm)) }
        }
    }
}

/**
 * The words of the post in the larger size of a post's page. It takes the keyboard once [ready], when no sheet is
 * open, so the rules come first and a novel picked gives the keyboard back. Alone, it keeps a tall target; with
 * something under it, it ends with its words so that the card follows them.
 */
@Composable
private fun ComposerField(text: String, ready: Boolean, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }

    val focus = remember { FocusRequester() }

    FocusWhenResumed(focus, asked = ready)

    val hint = stringResource(com.novelrealm.mobile.R.string.feed_composer_hint)

    NrInlineField(field, {
        field = it
        onChange(it.text)
    }, NrInlineFieldSpec(hint, NrInlineKind.Post), modifier.fillMaxWidth().padding(top = NrSpace.hair)
        .focusRequester(focus))
}

private val AVATAR = NrSocialGeometry.avatar
private val FIELD_HEIGHT = NrSocialGeometry.composerHeight
