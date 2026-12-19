package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.vote.CommentVoteService;

class ChapterCommentResponseServiceTest {

    private static final long READER_ID = 3L;
    private static final long GONE_AUTHOR_ID = 8L;
    private static final Instant WRITTEN_AT = Instant.parse("2026-12-01T00:00:00Z");

    private final ChapterCommentResponseService service = new ChapterCommentResponseService(
            new CommentSummaryService(mock(UserDirectoryService.class), mock(MentionService.class),
                    mock(CommentReactionService.class), mock(CommentVoteService.class)));

    @Test
    void showsTheMessageOfAnAuthorDeletedMeanwhileWithoutPseudo() {
        ChapterCommentEntity root = comment(10L, WRITTEN_AT);

        ChapterCommentResponse response =
                service.threads(List.of(root), Map.of(), READER_ID, HiddenMembersProjection.none()).getFirst();

        assertThat(response.userId()).isEqualTo(GONE_AUTHOR_ID);
        assertThat(response.pseudo()).isNull();
        assertThat(response.mine()).isFalse();
        assertThat(response.likes()).isZero();
    }

    @Test
    void marksAMessageEditedOnlyPastTheToleranceOfTheClock() {
        ChapterCommentEntity sameSecond = comment(10L, WRITTEN_AT.plusMillis(500));
        ChapterCommentEntity later = comment(11L, WRITTEN_AT.plusSeconds(2));

        List<ChapterCommentResponse> threads =
                service.threads(List.of(sameSecond, later), Map.of(), null, HiddenMembersProjection.none());

        assertThat(threads).extracting(ChapterCommentResponse::edited).containsExactly(false, true);
    }

    private static ChapterCommentEntity comment(long id, Instant updatedAt) {
        ChapterCommentEntity comment = new ChapterCommentEntity(4L, GONE_AUTHOR_ID, null, "Text");
        ReflectionTestUtils.setField(comment, "id", id);
        ReflectionTestUtils.setField(comment, "createdAt", WRITTEN_AT);
        ReflectionTestUtils.setField(comment, "updatedAt", updatedAt);

        return comment;
    }
}
