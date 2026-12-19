package com.novelrealm.module.discussion.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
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

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.feedback.CommentFeedbackService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReactionPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.CommentReactorService;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.platform.web.ApiException;

class ChapterCommentFeedbackServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long AUTHOR_ID = 8L;
    private static final long CHAPTER_ID = 4L;
    private static final long COMMENT_ID = 10L;
    private static final MessagePostedEvent REACTED_TO =
            new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, COMMENT_ID, AUTHOR_ID, CHAPTER_ID, null, "Text");

    private final ChapterCommentRepository commentRepository = mock(ChapterCommentRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final CommentReactorService reactors = mock(CommentReactorService.class);
    private final CommentVoteService votes = mock(CommentVoteService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ChapterCommentFeedbackService service =
            new ChapterCommentFeedbackService(commentRepository, userDirectory,
                    new CommentFeedbackService(reactions, votes, events), reactors);

    @Test
    void votesOnALiveMessage() {
        ChapterCommentEntity comment = new ChapterCommentEntity(4L, 8L, null, "Text");
        ReflectionTestUtils.setField(comment, "id", 10L);
        when(commentRepository.findForInteractionById(10L)).thenReturn(Optional.of(comment));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        CommentVotesResponse voted = new CommentVotesResponse(10L, 1, 0, 1);
        when(votes.vote(SourceKind.CHAPTER_COMMENT, 10L, READER_ID, 1)).thenReturn(voted);

        assertThat(service.vote(EMAIL, 10L, 1)).isSameAs(voted);
    }

    @Test
    void listsWhoReactedToALiveMessageForTheReader() {
        when(commentRepository.findById(10L)).thenReturn(Optional.of(new ChapterCommentEntity(4L, 8L, null, "Text")));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        List<ReactorResponse> listed = List.of(new ReactorResponse("🔥", READER_ID, "Alice", null, true, false));
        when(reactors.reactors(SourceKind.CHAPTER_COMMENT, 10L, READER_ID)).thenReturn(listed);

        assertThat(service.reactors(EMAIL, 10L)).isSameAs(listed);
    }

    @Test
    void refusesTheReactorsOfADeletedMessage() {
        ChapterCommentEntity deleted = new ChapterCommentEntity(4L, 8L, null, "Text");
        deleted.softDelete();
        when(commentRepository.findById(10L)).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.reactors(EMAIL, 10L))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.COMMENT_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(reactors, never()).reactors(any(), anyLong(), anyLong());
    }

    @Test
    void refusesAReactionOnADeletedMessage() {
        ChapterCommentEntity deleted = new ChapterCommentEntity(4L, 8L, null, "Text");
        deleted.softDelete();
        when(commentRepository.findForInteractionById(10L)).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.react(EMAIL, 10L, "🔥"))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.COMMENT_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(reactions, never()).toggle(any(), anyLong(), anyLong(), anyString());
        verify(events, never()).publishEvent(any(DiscussionChangedEvent.class));
    }

    @Test
    void tellsTheAuthorOfAnEmojiPutOnTheirMessage() {
        signInOnTheMessageOf(AUTHOR_ID);
        when(reactions.toggle(SourceKind.CHAPTER_COMMENT, COMMENT_ID, READER_ID, "🔥"))
                .thenReturn(new CommentReactionsResponse(COMMENT_ID, List.of(), List.of("🔥")));

        service.react(EMAIL, COMMENT_ID, "🔥");

        verify(events).publishEvent(new ReactionPostedEvent(READER_ID, REACTED_TO));
    }

    @Test
    void tellsNobodyOfAnEmojiRemoved() {
        signInOnTheMessageOf(AUTHOR_ID);
        when(reactions.toggle(SourceKind.CHAPTER_COMMENT, COMMENT_ID, READER_ID, "🔥"))
                .thenReturn(CommentReactionsResponse.none(COMMENT_ID));

        service.react(EMAIL, COMMENT_ID, "🔥");

        verify(events, never()).publishEvent(any(ReactionPostedEvent.class));
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.CHAPTER_COMMENT, null));
    }

    @Test
    void tellsTheAuthorOfAVoteForButNeverOfAVoteAgainst() {
        signInOnTheMessageOf(AUTHOR_ID);
        when(votes.vote(SourceKind.CHAPTER_COMMENT, COMMENT_ID, READER_ID, 1))
                .thenReturn(new CommentVotesResponse(COMMENT_ID, 1, 0, 1));
        when(votes.vote(SourceKind.CHAPTER_COMMENT, COMMENT_ID, READER_ID, -1))
                .thenReturn(new CommentVotesResponse(COMMENT_ID, 0, 1, -1));

        service.vote(EMAIL, COMMENT_ID, -1);
        verify(events, never()).publishEvent(any(ReactionPostedEvent.class));
        service.vote(EMAIL, COMMENT_ID, 1);

        verify(events).publishEvent(new ReactionPostedEvent(READER_ID, REACTED_TO));
        verify(events, times(2)).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.CHAPTER_COMMENT, null));
    }

    @Test
    void tellsNobodyOfAReactionOnTheirOwnMessage() {
        signInOnTheMessageOf(READER_ID);
        when(votes.vote(SourceKind.CHAPTER_COMMENT, COMMENT_ID, READER_ID, 1))
                .thenReturn(new CommentVotesResponse(COMMENT_ID, 1, 0, 1));

        service.vote(EMAIL, COMMENT_ID, 1);

        verify(events, never()).publishEvent(any(ReactionPostedEvent.class));
    }

    private void signInOnTheMessageOf(long authorId) {
        ChapterCommentEntity comment = new ChapterCommentEntity(CHAPTER_ID, authorId, null, "Text");
        ReflectionTestUtils.setField(comment, "id", COMMENT_ID);
        when(commentRepository.findForInteractionById(COMMENT_ID)).thenReturn(Optional.of(comment));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
    }
}
