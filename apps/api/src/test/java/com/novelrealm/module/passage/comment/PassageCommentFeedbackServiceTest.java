package com.novelrealm.module.passage.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.feedback.CommentFeedbackService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReactionPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.CommentReactorService;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

class PassageCommentFeedbackServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long AUTHOR_ID = 8L;
    private static final long CHAPTER_ID = 4L;
    private static final long COMMENT_ID = 10L;
    private static final String COMMENTED_BLOCK = "The bridge fell.";

    private final PassageAnnotationRepository annotationRepository = mock(PassageAnnotationRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final CommentReactorService reactors = mock(CommentReactorService.class);
    private final CommentVoteService votes = mock(CommentVoteService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PassageCommentFeedbackService service = new PassageCommentFeedbackService(
            annotationRepository, userDirectory, new CommentFeedbackService(reactions, votes, events), reactors);

    @Test
    void togglesTheEmojiOfTheReaderOnAPassageComment() {
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(8L, new Anchor(4L, 0, "hash", null, null), null, "Text");
        ReflectionTestUtils.setField(comment, "id", COMMENT_ID);
        when(annotationRepository.findForInteractionByIdAndKind(COMMENT_ID, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(comment));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        CommentReactionsResponse toggled = new CommentReactionsResponse(COMMENT_ID, List.of(), List.of());
        when(reactions.toggle(SourceKind.PASSAGE_COMMENT, COMMENT_ID, READER_ID, "🔥")).thenReturn(toggled);

        assertThat(service.react(EMAIL, COMMENT_ID, "🔥")).isSameAs(toggled);
    }

    @Test
    void listsWhoReactedToAPassageComment() {
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(8L, new Anchor(4L, 0, "hash", null, null), null, "Text");
        when(annotationRepository.findByIdAndKind(COMMENT_ID, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(comment));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        List<ReactorResponse> listed = List.of(new ReactorResponse("🔥", AUTHOR_ID, "Bob", null, false, false));
        when(reactors.reactors(SourceKind.PASSAGE_COMMENT, COMMENT_ID, READER_ID)).thenReturn(listed);

        assertThat(service.reactors(EMAIL, COMMENT_ID)).isSameAs(listed);
    }

    @Test
    void aDeletedCommentCannotReceiveFeedbackOrListItsReactors() {
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(
                AUTHOR_ID, new Anchor(CHAPTER_ID, 0, "hash", null, null), null, "Removed");
        comment.softDelete();
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(annotationRepository.findForInteractionByIdAndKind(COMMENT_ID, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(comment));
        when(annotationRepository.findByIdAndKind(COMMENT_ID, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(comment));

        assertThatThrownBy(() -> service.react(EMAIL, COMMENT_ID, "🔥"))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
        assertThatThrownBy(() -> service.vote(EMAIL, COMMENT_ID, 1))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
        assertThatThrownBy(() -> service.reactors(EMAIL, COMMENT_ID))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
    }

    @Test
    void refusesAVoteOnAnAnnotationThatIsNotAComment() {
        when(annotationRepository.findForInteractionByIdAndKind(COMMENT_ID, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.vote(EMAIL, COMMENT_ID, 1))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(votes, never()).vote(any(), anyLong(), anyLong(), anyInt());
    }

    @Test
    void tellsTheAuthorOfAnEmojiPutOnTheBlockWhereTheCommentWasWritten() {
        signInOnACommentStoredAtBlock(2);
        when(reactions.toggle(SourceKind.PASSAGE_COMMENT, COMMENT_ID, READER_ID, "🔥"))
                .thenReturn(new CommentReactionsResponse(COMMENT_ID, List.of(), List.of("🔥")));

        service.react(EMAIL, COMMENT_ID, "🔥");

        verify(events).publishEvent(new ReactionPostedEvent(READER_ID,
                new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, COMMENT_ID, AUTHOR_ID, CHAPTER_ID, 2, "Text")));
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT, 2));
    }

    @Test
    void tellsTheAuthorOfAVoteForAtTheStoredBlock() {
        signInOnACommentStoredAtBlock(1);
        when(votes.vote(SourceKind.PASSAGE_COMMENT, COMMENT_ID, READER_ID, 1))
                .thenReturn(new CommentVotesResponse(COMMENT_ID, 1, 0, 1));

        service.vote(EMAIL, COMMENT_ID, 1);

        verify(events).publishEvent(new ReactionPostedEvent(READER_ID,
                new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, COMMENT_ID, AUTHOR_ID, CHAPTER_ID, 1, "Text")));
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT, 1));
    }

    @Test
    void tellsNobodyOfAVoteRemovedOrAgainst() {
        signInOnACommentStoredAtBlock(0);
        when(votes.vote(SourceKind.PASSAGE_COMMENT, COMMENT_ID, READER_ID, 1))
                .thenReturn(CommentVotesResponse.none(COMMENT_ID));
        when(votes.vote(SourceKind.PASSAGE_COMMENT, COMMENT_ID, READER_ID, -1))
                .thenReturn(new CommentVotesResponse(COMMENT_ID, 0, 1, -1));

        service.vote(EMAIL, COMMENT_ID, 1);
        service.vote(EMAIL, COMMENT_ID, -1);

        verify(events, never()).publishEvent(any(ReactionPostedEvent.class));
        verify(events, times(2)).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT, 0));
    }

    private void signInOnACommentStoredAtBlock(int blockIndex) {
        Anchor stored = new Anchor(CHAPTER_ID, blockIndex, BlockHashes.of(COMMENTED_BLOCK), null, null);
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(AUTHOR_ID, stored, null, "Text");
        ReflectionTestUtils.setField(comment, "id", COMMENT_ID);
        when(annotationRepository.findForInteractionByIdAndKind(COMMENT_ID, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(comment));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
    }
}
