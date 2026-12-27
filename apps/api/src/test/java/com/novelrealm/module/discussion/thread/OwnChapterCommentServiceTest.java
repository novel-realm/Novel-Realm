package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.discussion.message.MessageDeletedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.platform.web.ApiException;

class OwnChapterCommentServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long AUTHOR_ID = 3L;
    private static final long CHAPTER_ID = 4L;

    private final ChapterCommentRepository commentRepository = mock(ChapterCommentRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final MentionService mentions = mock(MentionService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final CommentVoteService votes = mock(CommentVoteService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final OwnChapterCommentService service = new OwnChapterCommentService(mock(CommunityPolicyService.class),
            commentRepository,
            userDirectory,
            mock(CommunityReportService.class),
            new ChapterCommentResponseService(new CommentSummaryService(userDirectory, mentions, reactions, votes)),
            new CommentDiscussionService(mentions, reactions, votes, events),
            events);

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(AUTHOR_ID);
        when(userDirectory.hiddenFrom(AUTHOR_ID)).thenReturn(HiddenMembersProjection.none());
    }

    @Test
    void replacesTheTextOfTheAuthorsMessageAndShowsItWithItsReplies() {
        ChapterCommentEntity root = comment(10L, AUTHOR_ID, null);
        ChapterCommentEntity reply = comment(11L, 8L, root);
        when(commentRepository.findById(10L)).thenReturn(Optional.of(root));
        when(commentRepository.findVisibleRepliesOf(List.of(10L), HiddenMembersProjection.none().asParameter(), List.of()))
                .thenReturn(List.of(reply));

        ChapterCommentResponse response = service.update(EMAIL, 10L, new UpdateChapterCommentRequest("  New text  ", null, null));

        assertThat(root.getBody()).isEqualTo("New text");
        assertThat(response.body()).isEqualTo("New text");
        assertThat(response.mine()).isTrue();
        assertThat(response.replies()).extracting(ChapterCommentResponse::id).containsExactly(11L);
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.CHAPTER_COMMENT));
    }

    @Test
    void refusesToEraseTheLastWordsOfAMessageWithoutAGif() {
        when(commentRepository.findById(10L)).thenReturn(Optional.of(comment(10L, AUTHOR_ID, null)));

        assertThatThrownBy(() -> service.update(EMAIL, 10L, new UpdateChapterCommentRequest("  ", null, false)))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.code()).isEqualTo(DiscussionErrorKind.MESSAGE_EMPTY));
    }

    @Test
    void forbidsEditingTheMessageOfAnotherUser() {
        when(commentRepository.findById(10L)).thenReturn(Optional.of(comment(10L, 8L, null)));

        assertThatThrownBy(() -> service.update(EMAIL, 10L, new UpdateChapterCommentRequest("Text", null, null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.COMMENT_NOT_OWNED);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(events, never()).publishEvent(any(DiscussionChangedEvent.class));
    }

    @Test
    void answersMissingForADeletedMessage() {
        ChapterCommentEntity deleted = comment(10L, AUTHOR_ID, null);
        deleted.softDelete();
        when(commentRepository.findById(10L)).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.delete(EMAIL, 10L))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.COMMENT_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(commentRepository, never()).delete(any());
    }

    @Test
    void erasesOnlyTheRootAndItsOwnFeedback() {
        ChapterCommentEntity root = comment(10L, AUTHOR_ID, null);
        root.attachGif(new GifAttachment("animated", "preview", "provider", 24, 32));
        when(commentRepository.findById(10L)).thenReturn(Optional.of(root));

        service.delete(EMAIL, 10L);

        assertThat(root.isDeleted()).isTrue();
        assertThat(root.getBody()).isEmpty();
        assertThat(root.getGifUrl()).isNull();
        assertThat(root.getGifPreviewUrl()).isNull();
        assertThat(root.getGifWidth()).isNull();
        assertThat(root.getGifHeight()).isNull();

        List<Long> deletedIds = List.of(10L);
        verify(mentions).deleteFor(SourceKind.CHAPTER_COMMENT, deletedIds);
        verify(reactions).deleteFor(SourceKind.CHAPTER_COMMENT, deletedIds);
        verify(votes).deleteFor(SourceKind.CHAPTER_COMMENT, deletedIds);
        verify(commentRepository, never()).delete(root);
        verify(commentRepository, never()).findVisibleRepliesOf(any(), any(), any());
        verify(events).publishEvent(new MessageDeletedEvent(SourceKind.CHAPTER_COMMENT, 10L));
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.CHAPTER_COMMENT));
    }

    private static ChapterCommentEntity comment(long id, long userId, @Nullable ChapterCommentEntity parent) {
        ChapterCommentEntity comment = new ChapterCommentEntity(CHAPTER_ID, userId, parent, "Text");
        ReflectionTestUtils.setField(comment, "id", id);
        ReflectionTestUtils.setField(comment, "createdAt", Instant.EPOCH);
        ReflectionTestUtils.setField(comment, "updatedAt", Instant.EPOCH);

        return comment;
    }
}
