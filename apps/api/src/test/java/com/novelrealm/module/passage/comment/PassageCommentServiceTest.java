package com.novelrealm.module.passage.comment;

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
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.feedback.CommentAccessService;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.MessageDeletedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.passage.annotation.PassageAnchorService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

class PassageCommentServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final UserCardProjection AUTHOR = new UserCardProjection(3L, "reader", "https://avatars/reader.png");
    private static final long THREAD_AUTHOR_ID = 8L;
    private static final long MENTIONED_ID = 9L;
    private static final long CHAPTER_ID = 4L;
    private static final long SAVED_ID = 20L;
    private static final String FIRST_HASH = BlockHashes.of("First");
    private static final String SECOND_HASH = BlockHashes.of("Second");
    private static final Anchor ROOT_ANCHOR = new Anchor(CHAPTER_ID, 0, FIRST_HASH, null, null);

    private final PassageAnnotationRepository annotationRepository = mock(PassageAnnotationRepository.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentAccessService access = mock(CommentAccessService.class);
    private final CommentDiscussionService discussion = mock(CommentDiscussionService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CommunityPolicyService policy = org.mockito.Mockito.mock(CommunityPolicyService.class);
    private final PassageCommentService service = new PassageCommentService(policy, annotationRepository,
            new PassageAnchorService(chapterCatalog), userDirectory, access, discussion,
            new CreationReceiptService(mock(JdbcClient.class)), events);

    @BeforeEach
    void signIn() {
        when(userDirectory.requireCardByEmail(EMAIL)).thenReturn(AUTHOR);
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(AUTHOR.id());
        when(access.canVisit(eq(AUTHOR.id()), eq(SourceKind.PASSAGE_COMMENT), anyLong())).thenReturn(true);
        when(chapterCatalog.exists(CHAPTER_ID)).thenReturn(true);
        when(annotationRepository.save(any())).thenAnswer(call -> withId(call.getArgument(0), SAVED_ID));
    }

    @Test
    void joinsAReplyToTheRootOfItsThreadOnTheAnchorOfTheThread() {
        PassageAnnotationEntity root = withId(comment(THREAD_AUTHOR_ID, null, "Root"), 10L);
        PassageAnnotationEntity reply = withId(comment(MENTIONED_ID, root, "Reply"), 11L);
        when(annotationRepository.findForInteractionByIdAndKind(11L, PassageAnnotationKind.COMMENT)).thenReturn(Optional.of(reply));

        PassageCommentResponse response = service.comment(EMAIL, CHAPTER_ID, null, request(" Hello @someone ", 11L));

        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);
        verify(annotationRepository).save(saved.capture());
        assertThat(saved.getValue().getParent()).isSameAs(root);
        assertThat(saved.getValue().anchor()).isEqualTo(ROOT_ANCHOR);
        assertThat(response.body()).isEqualTo("Hello @someone");
        assertThat(response.mine()).isTrue();
    }

    @Test
    void announcesTheCommentFromTheBlockTheReaderDisplayedWithTheMentionsKept() {
        MentionResponse kept = new MentionResponse(MENTIONED_ID, "friend", "friend");
        var message = new MessagePostedEvent(
                SourceKind.PASSAGE_COMMENT, SAVED_ID, AUTHOR.id(), CHAPTER_ID, 1, "Hi @friend");
        when(discussion.announce(eq(message), any(), eq(List.of(THREAD_AUTHOR_ID, MENTIONED_ID))))
                .thenReturn(List.of(kept));

        PassageCommentResponse response = service.comment(EMAIL, CHAPTER_ID, null, request("Hi @friend", null));

        assertThat(response.id()).isEqualTo(SAVED_ID);
        assertThat(response.mentions()).containsExactly(kept);
        assertThat(response.replies()).isEmpty();
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT));
    }

    @Test
    void keepsTheAnchorAndTheExcerptTheAppWroteOnTheTextItShows() {
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);

        service.comment(EMAIL, CHAPTER_ID, null, hashed(SECOND_HASH, FIRST_HASH, " Second, as the app cut it "));

        verify(annotationRepository).save(saved.capture());
        assertThat(saved.getValue().anchor()).isEqualTo(new Anchor(CHAPTER_ID, 1, SECOND_HASH, FIRST_HASH, null));
        assertThat(saved.getValue().getExcerpt()).isEqualTo("Second, as the app cut it");
    }

    @Test
    void refusesACommentWithoutTheHashOfItsBlockSinceTheServerHoldsNoTextToFindIt() {
        CreatePassageCommentRequest unhashed = new CreatePassageCommentRequest(
                1, "Hi", null, null, List.of(), null, null, null, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.comment(EMAIL, CHAPTER_ID, null, unhashed))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.PASSAGE_NOT_IN_CHAPTER));
        verify(annotationRepository, never()).save(any());
    }

    @Test
    void aReplyKeepsTheExcerptOfItsThread() {
        PassageAnnotationEntity root = withId(comment(THREAD_AUTHOR_ID, null, "Root"), 10L);
        root.keepExcerpt("The block of the thread");
        when(annotationRepository.findForInteractionByIdAndKind(10L, PassageAnnotationKind.COMMENT)).thenReturn(Optional.of(root));
        ArgumentCaptor<PassageAnnotationEntity> saved = ArgumentCaptor.forClass(PassageAnnotationEntity.class);

        service.comment(EMAIL, CHAPTER_ID, null, request("Reply", 10L));

        verify(annotationRepository).save(saved.capture());
        assertThat(saved.getValue().getExcerpt()).isEqualTo("The block of the thread");
    }

    @Test
    void refusesAMessageWithNeitherTextNorGif() {
        assertThatThrownBy(() -> service.comment(EMAIL, CHAPTER_ID, null, request("   ", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(DiscussionErrorKind.MESSAGE_EMPTY);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(annotationRepository, never()).save(any());
    }

    @Test
    void refusesAReplyToACommentOfAnotherChapter() {
        PassageAnnotationEntity elsewhere = withId(
                PassageAnnotationEntity.comment(THREAD_AUTHOR_ID, new Anchor(99L, 0, "hash", null, null), null, "Root"), 10L);
        when(annotationRepository.findForInteractionByIdAndKind(10L, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(elsewhere));

        assertThatThrownBy(() -> service.comment(EMAIL, CHAPTER_ID, null, request("Hi", 10L)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void refusesACommentPostedTooSoonAfterThePrevious() {
        org.mockito.Mockito.doThrow(new ApiException(ErrorKind.Platform.TOO_MANY_REQUESTS))
                .when(policy).record(AUTHOR.id(), CommunityPolicyService.Action.COMMENT);

        assertThatThrownBy(() -> service.comment(EMAIL, CHAPTER_ID, null, request("Hi", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(ErrorKind.Platform.TOO_MANY_REQUESTS);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
    }

    @Test
    void erasesOnlyTheCommentAndItsOwnFeedback() {
        PassageAnnotationEntity root = withId(comment(AUTHOR.id(), null, "Root"), 10L);
        when(annotationRepository.findByIdAndUserId(10L, AUTHOR.id())).thenReturn(Optional.of(root));

        service.delete(EMAIL, 10L);

        assertThat(root.isDeleted()).isTrue();
        assertThat(root.getBody()).isEmpty();
        verify(discussion).forget(SourceKind.PASSAGE_COMMENT, List.of(10L));
        verify(annotationRepository, never()).delete(root);
        verify(events).publishEvent(new MessageDeletedEvent(SourceKind.PASSAGE_COMMENT, 10L));
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT));
    }

    @Test
    void refusesToAnswerOrDeleteAnErasedRootAgain() {
        PassageAnnotationEntity root = withId(comment(AUTHOR.id(), null, "Root"), 10L);
        root.softDelete();
        when(annotationRepository.findByIdAndUserId(10L, AUTHOR.id())).thenReturn(Optional.of(root));
        when(annotationRepository.findForInteractionByIdAndKind(10L, PassageAnnotationKind.COMMENT))
                .thenReturn(Optional.of(root));
        when(access.canVisit(AUTHOR.id(), SourceKind.PASSAGE_COMMENT, 10L)).thenReturn(false);

        assertThatThrownBy(() -> service.delete(EMAIL, 10L))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
        assertThatThrownBy(() -> service.comment(EMAIL, CHAPTER_ID, null, request("Reply", 10L)))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
    }

    @Test
    void aBlockReactionDeletedTellsTheReadersOfTheChapter() {
        PassageAnnotationEntity reaction = withId(PassageAnnotationEntity.reaction(AUTHOR.id(), ROOT_ANCHOR, "🔥"), 10L);
        when(annotationRepository.findByIdAndUserId(10L, AUTHOR.id())).thenReturn(Optional.of(reaction));

        service.delete(EMAIL, 10L);

        verify(annotationRepository).delete(reaction);
        verify(events).publishEvent(new DiscussionChangedEvent(CHAPTER_ID, SourceKind.PASSAGE_COMMENT));
    }

    @Test
    void refusesToDeleteAQuoteAsAPassageAnnotation() {
        PassageAnnotationEntity quote = withId(
                PassageAnnotationEntity.quote(AUTHOR.id(), ROOT_ANCHOR, new Quotation(0, 5, "First", null)), 10L);
        when(annotationRepository.findByIdAndUserId(anyLong(), anyLong())).thenReturn(Optional.of(quote));

        assertThatThrownBy(() -> service.delete(EMAIL, 10L))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND);
                    assertThat(error.args()).isEqualTo(Map.of());
                });
        verify(annotationRepository, never()).delete(any());
    }

    private static CreatePassageCommentRequest request(String body, @Nullable Long parentId) {
        return new CreatePassageCommentRequest(1, body, null, parentId, List.of(THREAD_AUTHOR_ID, MENTIONED_ID), null,
                null, null, null, null, SECOND_HASH, FIRST_HASH, null, null);
    }

    private static CreatePassageCommentRequest hashed(String textHash, @Nullable String prevHash, String excerpt) {
        return new CreatePassageCommentRequest(
                1, "Hi", null, null, List.of(), null, null, null, null, null, textHash, prevHash, null, excerpt);
    }

    private static PassageAnnotationEntity comment(long userId, @Nullable PassageAnnotationEntity parent, String body) {
        return PassageAnnotationEntity.comment(userId, ROOT_ANCHOR, parent, body);
    }

    private static PassageAnnotationEntity withId(PassageAnnotationEntity annotation, long id) {
        ReflectionTestUtils.setField(annotation, "id", id);

        return annotation;
    }
}
