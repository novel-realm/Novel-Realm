package com.novelrealm.module.passage.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;

class PassageCommentResponseServiceTest {

    private static final long READER_ID = 3L;
    private static final long WRITER_ID = 8L;
    private static final long GONE_ID = 9L;
    private static final Anchor ANCHOR = new Anchor(4L, 0, "hash", null, null);
    private static final HiddenMembersProjection NOBODY = HiddenMembersProjection.none();

    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentReactionService reactions = mock(CommentReactionService.class);
    private final CommentVoteService votes = mock(CommentVoteService.class);
    private final PassageCommentResponseService service = new PassageCommentResponseService(
            new CommentSummaryService(userDirectory, mock(MentionService.class), reactions, votes));

    @Test
    void nestsTheRepliesUnderTheirRootTheOldestFirstWithTheirFeedback() {
        PassageAnnotationEntity root = comment(10L, READER_ID, null);
        PassageAnnotationEntity laterReply = comment(12L, WRITER_ID, root);
        PassageAnnotationEntity reply = comment(11L, WRITER_ID, root);
        when(userDirectory.cardsByIds(anyCollection())).thenReturn(Map.of(
                READER_ID, new UserCardProjection(READER_ID, "reader", "https://avatars/reader.png"),
                WRITER_ID, new UserCardProjection(WRITER_ID, "writer", "https://avatars/writer.png")));
        when(reactions.summarize(eq(SourceKind.PASSAGE_COMMENT), anyCollection(), eq(READER_ID), eq(NOBODY)))
                .thenReturn(Map.of(11L,
                        new CommentReactionsResponse(11L, List.of(new EmojiTallyResponse("🔥", 2)), List.of("🔥"))));
        when(votes.summarize(eq(SourceKind.PASSAGE_COMMENT), anyCollection(), eq(READER_ID), eq(NOBODY)))
                .thenReturn(Map.of(10L, new CommentVotesResponse(10L, 3, 1, 1)));

        List<PassageCommentResponse> threads = service.threads(List.of(root, laterReply, reply), READER_ID, NOBODY);

        assertThat(threads).singleElement().satisfies(thread -> {
            assertThat(thread.mine()).isTrue();
            assertThat(thread.likes()).isEqualTo(3);
            assertThat(thread.dislikes()).isEqualTo(1);
            assertThat(thread.myVote()).isEqualTo(1);
            assertThat(thread.replies()).extracting(PassageCommentResponse::id).containsExactly(11L, 12L);
        });

        PassageCommentResponse firstReply = threads.getFirst().replies().getFirst();
        assertThat(firstReply.pseudo()).isEqualTo("writer");
        assertThat(firstReply.mine()).isFalse();
        assertThat(firstReply.reactions()).containsExactly(new EmojiTallyResponse("🔥", 2));
        assertThat(firstReply.myReactions()).containsExactly("🔥");
    }

    @Test
    void aRemovedSpoilerKeepsTheThreadMarkedWithoutChangingTheReply() {
        PassageAnnotationEntity root = comment(10L, READER_ID, null);
        root.markSpoiler(true);
        root.attachGif(new GifAttachment("animated", "preview", "provider", 24, 32));
        PassageAnnotationEntity reply = comment(11L, WRITER_ID, root);
        when(userDirectory.cardsByIds(anyCollection())).thenReturn(Map.of(
                READER_ID, new UserCardProjection(READER_ID, "reader", "reader.png"),
                WRITER_ID, new UserCardProjection(WRITER_ID, "writer", "writer.png")));
        root.softDelete();

        PassageCommentResponse thread = service.threads(List.of(root, reply), READER_ID, NOBODY).getFirst();

        assertThat(root.getGifUrl()).isNull();
        assertThat(root.getGifPreviewUrl()).isNull();
        assertThat(thread.deleted()).isTrue();
        assertThat(thread.authorDeleted()).isFalse();
        assertThat(thread.userId()).isZero();
        assertThat(thread.mine()).isFalse();
        assertThat(thread.pseudo()).isNull();
        assertThat(thread.avatarUrl()).isNull();
        assertThat(thread.body()).isEmpty();
        assertThat(thread.spoiler()).isTrue();
        assertThat(thread.replies()).singleElement().satisfies(kept -> {
            assertThat(kept.deleted()).isFalse();
            assertThat(kept.spoiler()).isFalse();
            assertThat(kept.pseudo()).isEqualTo("writer");
            assertThat(kept.body()).isEqualTo("Text");
        });
    }

    @Test
    void anUnmarkedRootStaysUnmarkedWhenItsOnlyReplyIsASpoiler() {
        PassageAnnotationEntity root = comment(10L, READER_ID, null);
        PassageAnnotationEntity reply = comment(11L, WRITER_ID, root);
        reply.markSpoiler(true);
        root.softDelete();

        PassageCommentResponse thread = service.threads(List.of(root, reply), WRITER_ID, NOBODY).getFirst();

        assertThat(thread.deleted()).isTrue();
        assertThat(thread.spoiler()).isFalse();
        assertThat(thread.replies().getFirst().spoiler()).isTrue();
    }

    @Test
    void showsABlankAuthorForAUserDeletedBetweenTheTwoReads() {
        when(userDirectory.cardsByIds(anyCollection())).thenReturn(Map.of());

        List<PassageCommentResponse> threads =
                service.threads(List.of(comment(10L, GONE_ID, null)), READER_ID, NOBODY);

        assertThat(threads).singleElement().satisfies(thread -> {
            assertThat(thread.userId()).isEqualTo(GONE_ID);
            assertThat(thread.pseudo()).isNull();
            assertThat(thread.reactions()).isEmpty();
            assertThat(thread.likes()).isZero();
        });
    }

    @Test
    void answersACommentJustPostedWithItsMentionsAndNoFeedback() {
        UserCardProjection author = new UserCardProjection(READER_ID, "reader", "https://avatars/reader.png");
        MentionResponse mention = new MentionResponse(WRITER_ID, "writer", "writer");

        PassageCommentResponse posted =
                PassageCommentResponseService.posted(comment(10L, READER_ID, null), author, List.of(mention));

        assertThat(posted.mine()).isTrue();
        assertThat(posted.avatarUrl()).isEqualTo("https://avatars/reader.png");
        assertThat(posted.mentions()).containsExactly(mention);
        assertThat(posted.myVote()).isZero();
    }

    private static PassageAnnotationEntity comment(long id, long userId, @Nullable PassageAnnotationEntity parent) {
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(userId, ANCHOR, parent, "Text");
        ReflectionTestUtils.setField(comment, "id", id);
        ReflectionTestUtils.setField(comment, "createdAt", Instant.ofEpochSecond(id));

        return comment;
    }
}
