package com.novelrealm.module.discussion.thread;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.discussion.feedback.CommentSummaryService.Feedback;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.SourceKind;

/**
 * Turns the messages under a chapter into their responses, with their authors, mentions, reactions and votes loaded in
 * one batch per kind for a whole page of threads, never one query per message.
 */
@Service
class ChapterCommentResponseService {

    /** The two timestamps are set apart by the clock, not to the nanosecond: an edit is later than this. */
    private static final long EDIT_TOLERANCE_SECONDS = 1;

    private final CommentSummaryService summaries;

    ChapterCommentResponseService(CommentSummaryService summaries) {
        this.summaries = summaries;
    }

    /**
     * The threads opened by these roots, each with its replies of {@code repliesByRoot}.
     *
     * @param readerId the reader whose messages, reactions and votes are marked, or null for an anonymous reader
     * @param hidden the members whose reactions and votes the reader does not see
     */
    List<ChapterCommentResponse> threads(List<ChapterCommentEntity> roots,
            Map<Long, List<ChapterCommentEntity>> repliesByRoot, @Nullable Long readerId,
            HiddenMembersProjection hidden) {
        List<ChapterCommentEntity> messages = Stream.concat(
                roots.stream(), repliesByRoot.values().stream().flatMap(List::stream)).toList();
        Feedback feedback = summaries.load(SourceKind.CHAPTER_COMMENT, messages, readerId, hidden);

        return roots.stream()
                .filter(root -> !root.isDeleted() || repliesByRoot.containsKey(root.getId()))
                .map(root -> toResponse(root, repliesByRoot.getOrDefault(root.getId(), List.of()), feedback))
                .toList();
    }

    /** A message just posted by {@code author}, which carries no reply, reaction nor vote yet. */
    static ChapterCommentResponse posted(
            ChapterCommentEntity comment, UserCardProjection author, List<MentionResponse> kept) {
        return toResponse(comment, List.of(), Feedback.posted(comment.getId(), author, kept));
    }

    private static ChapterCommentResponse toResponse(
            ChapterCommentEntity comment, List<ChapterCommentEntity> replies, Feedback feedback) {
        List<ChapterCommentResponse> replyResponses = replies.stream()
                .map(reply -> toResponse(reply, List.of(), feedback))
                .toList();
        return comment.isDeleted()
                ? tombstone(comment, replyResponses)
                : liveResponse(comment, replyResponses, feedback);
    }

    private static ChapterCommentResponse liveResponse(
            ChapterCommentEntity comment, List<ChapterCommentResponse> replies, Feedback feedback) {
        Long id = comment.getId();
        boolean edited = comment.getUpdatedAt().isAfter(comment.getCreatedAt().plusSeconds(EDIT_TOLERANCE_SECONDS));
        var summary = feedback.of(comment);

        return new ChapterCommentResponse(
                id,
                comment.getUserId(),
                summary.pseudo(),
                summary.avatarUrl(),
                comment.getBody(),
                false,
                summary.mine(),
                edited,
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                summary.mentions(),
                comment.getGifUrl(),
                comment.getGifPreviewUrl(),
                comment.getGifFavoriteKey(),
                comment.getGifWidth(),
                comment.getGifHeight(),
                summary.reactions().reactions(),
                summary.reactions().myReactions(),
                summary.votes().likes(),
                summary.votes().dislikes(),
                summary.votes().myVote(),
                replies,
                summary.deletedAuthor());
    }

    private static ChapterCommentResponse tombstone(
            ChapterCommentEntity comment, List<ChapterCommentResponse> replies) {
        return new ChapterCommentResponse(
                comment.getId(), null, null, null, null, true, false, false,
                comment.getCreatedAt(), comment.getUpdatedAt(),
                List.of(), null, null, null, null, null, List.of(), List.of(), 0L, 0L, 0, replies, false);
    }
}
