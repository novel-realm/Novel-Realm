package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentAccessService;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.MentionPostedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

class ChapterCommentServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final UserCardProjection AUTHOR = new UserCardProjection(3L, "reader", "/avatars/reader.png");
    private static final long THREAD_AUTHOR_ID = 8L;
    private static final long MENTIONED_ID = 9L;
    private static final long CHAPTER_ID = 4L;
    private static final long SAVED_ID = 20L;
    private static final String GIF = "https://media.klipy.com/cat.gif";

    private final ChapterCommentRepository commentRepository = mock(ChapterCommentRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentAccessService access = mock(CommentAccessService.class);
    private final MentionService mentions = mock(MentionService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CommunityPolicyService policy = org.mockito.Mockito.mock(CommunityPolicyService.class);
    private final ChapterCommentService service = new ChapterCommentService(policy, commentRepository, mock(ChapterLookupService.class), userDirectory,
            access, new CommentDiscussionService(
                    mentions, mock(CommentReactionService.class), mock(CommentVoteService.class), events),
            new CreationReceiptService(mock(JdbcClient.class)), events);

    @BeforeEach
    void signIn() {
        when(userDirectory.requireCardByEmail(EMAIL)).thenReturn(AUTHOR);
        when(access.canVisit(eq(AUTHOR.id()), eq(SourceKind.CHAPTER_COMMENT), anyLong())).thenReturn(true);
        when(commentRepository.save(any())).thenAnswer(call -> persisted(call.getArgument(0)));
    }

    @Test
    void joinsAReplyToAReplyToTheRootOfTheThread() {
        ChapterCommentEntity root = withId(new ChapterCommentEntity(CHAPTER_ID, THREAD_AUTHOR_ID, null, "Root"), 10L);
        ChapterCommentEntity reply = withId(new ChapterCommentEntity(CHAPTER_ID, MENTIONED_ID, root, "Reply"), 11L);
        when(commentRepository.findForInteractionById(11L)).thenReturn(Optional.of(reply));

        service.create(EMAIL, CHAPTER_ID, null, request("Hi", 11L));

        ArgumentCaptor<ChapterCommentEntity> saved = ArgumentCaptor.forClass(ChapterCommentEntity.class);
        verify(commentRepository).save(saved.capture());
        assertThat(saved.getValue().getParent()).isSameAs(root);
    }

    @Test
    void tellsTheThreadAuthorOfTheReplyAndTheOtherMentionedUsersOfTheirMention() {
        ChapterCommentEntity root = withId(new ChapterCommentEntity(CHAPTER_ID, THREAD_AUTHOR_ID, null, "Root"), 10L);
        when(commentRepository.findForInteractionById(10L)).thenReturn(Optional.of(root));
        when(mentions.attach(any(), eq(List.of(THREAD_AUTHOR_ID, MENTIONED_ID)))).thenReturn(List.of(
                new MentionResponse(THREAD_AUTHOR_ID, "author", "author"),
                new MentionResponse(MENTIONED_ID, "friend", "friend")));

        ChapterCommentResponse response = service.create(EMAIL, CHAPTER_ID, null, request(" Hi ", 10L));

        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, SAVED_ID, AUTHOR.id(), CHAPTER_ID, null, "Hi");
        verify(events).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
        verify(events).publishEvent(new MentionPostedEvent(MENTIONED_ID, message));
        verify(events, never()).publishEvent(new MentionPostedEvent(THREAD_AUTHOR_ID, message));
        assertThat(response.mentions()).hasSize(2);
        assertThat(response.pseudo()).isEqualTo(AUTHOR.pseudo());
    }

    @Test
    void tellsOnlyTheAuthorOfTheReplyAnsweredInTheThreadOfADeletedRoot() {
        ChapterCommentEntity tombstone =
                withId(new ChapterCommentEntity(CHAPTER_ID, THREAD_AUTHOR_ID, null, "Root"), 10L);
        tombstone.softDelete();
        ChapterCommentEntity reply =
                withId(new ChapterCommentEntity(CHAPTER_ID, MENTIONED_ID, tombstone, "Reply"), 11L);
        when(commentRepository.findForInteractionById(11L)).thenReturn(Optional.of(reply));

        service.create(EMAIL, CHAPTER_ID, null, request("Hi", 11L));

        MessagePostedEvent message =
                new MessagePostedEvent(SourceKind.CHAPTER_COMMENT, SAVED_ID, AUTHOR.id(), CHAPTER_ID, null, "Hi");
        verify(events).publishEvent(new ReplyPostedEvent(MENTIONED_ID, message));
        verify(events, never()).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
    }

    @Test
    void tellsTheThreadAuthorAndTheAuthorOfTheReplyAnsweredOfAReplyToAReply() {
        ChapterCommentEntity root = withId(new ChapterCommentEntity(CHAPTER_ID, THREAD_AUTHOR_ID, null, "Root"), 10L);
        ChapterCommentEntity reply = withId(new ChapterCommentEntity(CHAPTER_ID, MENTIONED_ID, root, "Reply"), 11L);
        when(commentRepository.findForInteractionById(11L)).thenReturn(Optional.of(reply));
        when(mentions.attach(any(), eq(List.of(THREAD_AUTHOR_ID, MENTIONED_ID))))
                .thenReturn(List.of(new MentionResponse(MENTIONED_ID, "friend", "friend")));

        service.create(EMAIL, CHAPTER_ID, null, request("Hi @friend", 11L));

        MessagePostedEvent message = new MessagePostedEvent(
                SourceKind.CHAPTER_COMMENT, SAVED_ID, AUTHOR.id(), CHAPTER_ID, null, "Hi @friend");
        verify(events).publishEvent(new ReplyPostedEvent(THREAD_AUTHOR_ID, message));
        verify(events).publishEvent(new ReplyPostedEvent(MENTIONED_ID, message));
        verify(events, never()).publishEvent(new MentionPostedEvent(MENTIONED_ID, message));
    }

    @Test
    void tellsTheReadersOfTheChapterThatItsDiscussionChanged() {
        service.create(EMAIL, CHAPTER_ID, null, request("Hi", null));

        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.CHAPTER_COMMENT));
    }

    @Test
    void refusesAReplyToAMessageOfAnotherChapter() {
        ChapterCommentEntity elsewhere = withId(new ChapterCommentEntity(99L, THREAD_AUTHOR_ID, null, "Root"), 10L);
        when(commentRepository.findForInteractionById(10L)).thenReturn(Optional.of(elsewhere));

        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null, request("Hi", 10L)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.COMMENT_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void acceptsAGifAloneShowingItsStillImageAsTheAnimatedOneWhenMissing() {
        CreateChapterCommentRequest gifOnly = new CreateChapterCommentRequest("", null, null, GIF, null, null, null, null, null);

        ChapterCommentResponse response = service.create(EMAIL, CHAPTER_ID, null, gifOnly);

        assertThat(response.gifUrl()).isEqualTo(GIF);
        assertThat(response.gifPreviewUrl()).isEqualTo(GIF);
    }

    @Test
    void keepsTheIdAndSizeTheGifCameWithSoThatOthersCanSaveIt() {
        CreateChapterCommentRequest gif = new CreateChapterCommentRequest("", null, null, GIF, null, " cat ", 220, 165, null);

        ChapterCommentResponse response = service.create(EMAIL, CHAPTER_ID, null, gif);

        assertThat(response.gifId()).isEqualTo("cat");
        assertThat(response.gifWidth()).isEqualTo(220);
        assertThat(response.gifHeight()).isEqualTo(165);
    }

    @Test
    void refusesAMessageWithNeitherTextNorGif() {
        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null, request("  ", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.MESSAGE_EMPTY);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void refusesAMessagePostedTooSoonAfterThePrevious() {
        org.mockito.Mockito.doThrow(new ApiException(ErrorKind.Platform.TOO_MANY_REQUESTS))
                .when(policy).record(AUTHOR.id(), CommunityPolicyService.Action.COMMENT);

        assertThatThrownBy(() -> service.create(EMAIL, CHAPTER_ID, null, request("Hi", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(ErrorKind.Platform.TOO_MANY_REQUESTS);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(commentRepository, never()).save(any());
        verify(events, never()).publishEvent(any(DiscussionChangedEvent.class));
    }

    private static CreateChapterCommentRequest request(String body, @Nullable Long parentId) {
        return new CreateChapterCommentRequest(body, parentId, List.of(THREAD_AUTHOR_ID, MENTIONED_ID), null, null, null, null, null, null);
    }

    private static ChapterCommentEntity persisted(ChapterCommentEntity comment) {
        ReflectionTestUtils.invokeMethod(comment, "onCreate");

        return withId(comment, SAVED_ID);
    }

    private static ChapterCommentEntity withId(ChapterCommentEntity comment, long id) {
        ReflectionTestUtils.setField(comment, "id", id);

        return comment;
    }
}
