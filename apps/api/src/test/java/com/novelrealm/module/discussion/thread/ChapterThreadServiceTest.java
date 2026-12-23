package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentPageResponse;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository.ChapterCommentCount;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.vote.CommentVoteService;

class ChapterThreadServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long WRITER_ID = 8L;
    private static final long CHAPTER_ID = 4L;
    private static final Instant WRITTEN_AT = Instant.parse("2026-12-01T00:00:00Z");
    private static final HiddenMembersProjection NOBODY = HiddenMembersProjection.none();

    private final ChapterCommentRepository commentRepository = mock(ChapterCommentRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final ChapterThreadService service = new ChapterThreadService(
            commentRepository, mock(ChapterLookupService.class), userDirectory, mock(CommunityReportService.class),
            new ChapterCommentResponseService(new CommentSummaryService(
                    userDirectory, mock(MentionService.class), reactions, mock(CommentVoteService.class))));

    @BeforeEach
    void hideNobody() {
        when(userDirectory.hiddenFrom(any())).thenReturn(NOBODY);
    }

    @Test
    void showsADeletedRootAsATombstoneWhoseRepliesStayReadable() {
        ChapterCommentEntity tombstone = comment(10L, WRITER_ID, null);
        tombstone.softDelete();
        ChapterCommentEntity reply = comment(11L, READER_ID, tombstone);
        ReflectionTestUtils.setField(reply, "updatedAt", WRITTEN_AT.plusSeconds(60));
        when(commentRepository.findRootsDiscussed(CHAPTER_ID, NOBODY.asParameter(), List.of(), PageRequest.of(0, 10)))
                .thenReturn(page(tombstone));
        when(commentRepository.findVisibleRepliesOf(List.of(10L), NOBODY.asParameter(), List.of())).thenReturn(List.of(reply));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(userDirectory.cardsByIds(anyCollection()))
                .thenReturn(Map.of(
                        READER_ID, new UserCardProjection(READER_ID, "reader", "https://avatars/reader.png")));
        when(reactions.summarize(any(), anyCollection(), any(), any()))
                .thenReturn(Map.of(10L, new CommentReactionsResponse(10L, List.of(), List.of("🔥"))));

        ChapterCommentPageResponse threads =
                service.listThreads(EMAIL, CHAPTER_ID, new ThreadPageRequest("discussed", 0, 10));

        ChapterCommentResponse root = threads.content().getFirst();
        assertThat(root.deleted()).isTrue();
        assertThat(root.pseudo()).isNull();
        assertThat(root.body()).isNull();
        assertThat(root.myReactions()).isEmpty();
        assertThat(root.replies()).singleElement().satisfies(replyResponse -> {
            assertThat(replyResponse.mine()).isTrue();
            assertThat(replyResponse.edited()).isTrue();
            assertThat(replyResponse.pseudo()).isEqualTo("reader");
        });
    }

    @Test
    void marksNoMessageAsMineForAnAnonymousReader() {
        when(commentRepository.findRootsRecent(CHAPTER_ID, NOBODY.asParameter(), List.of(), PageRequest.of(0, 50)))
                .thenReturn(page(comment(10L, READER_ID, null)));

        ChapterCommentPageResponse threads =
                service.listThreads(null, CHAPTER_ID, new ThreadPageRequest(null, -1, 500));

        assertThat(threads.content()).singleElement().satisfies(root -> {
            assertThat(root.mine()).isFalse();
            assertThat(root.edited()).isFalse();
        });

        verify(userDirectory, never()).requireIdByEmail(any());
    }

    @Test
    void theFirstPageCountsEveryMessageOfTheChapterAndTheNextOnesDoNot() {
        ChapterCommentEntity root = comment(10L, READER_ID, null);
        when(commentRepository.findRootsRecent(CHAPTER_ID, NOBODY.asParameter(), List.of(), PageRequest.of(0, 10)))
                .thenReturn(page(root));
        when(commentRepository.findRootsRecent(CHAPTER_ID, NOBODY.asParameter(), List.of(), PageRequest.of(1, 10)))
                .thenReturn(page(root));
        when(commentRepository.countByChapters(List.of(CHAPTER_ID), NOBODY.asParameter(), List.of()))
                .thenReturn(List.of(count(7L)));

        ChapterCommentPageResponse first = service.listThreads(null, CHAPTER_ID, new ThreadPageRequest(null, 0, 10));
        ChapterCommentPageResponse next = service.listThreads(null, CHAPTER_ID, new ThreadPageRequest(null, 1, 10));

        assertThat(first.total()).isEqualTo(7L);
        assertThat(next.total()).isNull();
        verify(commentRepository).countByChapters(List.of(CHAPTER_ID), NOBODY.asParameter(), List.of());
    }

    private static ChapterCommentCount count(long messages) {
        return new ChapterCommentCount() {
            @Override
            public Long getChapterId() {
                return CHAPTER_ID;
            }

            @Override
            public long getCount() {
                return messages;
            }
        };
    }

    private static Page<ChapterCommentEntity> page(ChapterCommentEntity root) {
        return new PageImpl<>(List.of(root));
    }

    private static ChapterCommentEntity comment(long id, long userId, @Nullable ChapterCommentEntity parent) {
        ChapterCommentEntity comment = new ChapterCommentEntity(CHAPTER_ID, userId, parent, "Text");
        ReflectionTestUtils.setField(comment, "id", id);
        ReflectionTestUtils.setField(comment, "createdAt", WRITTEN_AT);
        ReflectionTestUtils.setField(comment, "updatedAt", WRITTEN_AT);

        return comment;
    }
}
