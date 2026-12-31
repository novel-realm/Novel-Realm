package com.novelrealm.module.passage.comment;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.discussion.feedback.CommentSummaryService.Feedback;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.CommentProjection.Mark;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;

/**
 * Turns passage comments into their responses, with their authors, mentions, reactions and votes loaded in one batch
 * per kind for the whole thread, never one query per message.
 */
@Service
class PassageCommentResponseService {

    private final CommentSummaryService summaries;

    PassageCommentResponseService(CommentSummaryService summaries) {
        this.summaries = summaries;
    }

    /**
     * The root comments among these, each with its replies, oldest first.
     *
     * @param hidden the members whose reactions and votes the reader does not see
     */
    List<PassageCommentResponse> threads(
            List<PassageAnnotationEntity> comments, @Nullable Long readerId, HiddenMembersProjection hidden) {
        Feedback feedback = summaries.load(SourceKind.PASSAGE_COMMENT, comments, readerId, hidden);

        Map<Long, List<PassageAnnotationEntity>> repliesByRoot = comments.stream()
                .filter(comment -> !comment.isRoot())
                .collect(Collectors.groupingBy(reply -> reply.getThreadRoot().getId()));
        return comments.stream()
                .filter(PassageAnnotationEntity::isRoot)
                .filter(root -> !root.isDeleted() || repliesByRoot.containsKey(root.getId()))
                .map(root -> toResponse(root, repliesByRoot.getOrDefault(root.getId(), List.of()), feedback, false))
                .toList();
    }

    PassageCommentResponse edited(PassageAnnotationEntity comment, List<PassageAnnotationEntity> replies,
            HiddenMembersProjection hidden) {
        var thread = Stream.concat(Stream.of(comment), replies.stream()).toList();
        var feedback = summaries.load(SourceKind.PASSAGE_COMMENT, thread, comment.getUserId(), hidden);

        return toResponse(comment, replies, feedback, false);
    }

    /** A comment just posted by {@code author}, which carries no reaction nor vote yet. */
    static PassageCommentResponse posted(
            PassageAnnotationEntity comment, UserCardProjection author, List<MentionResponse> kept) {
        return toResponse(comment, List.of(), Feedback.posted(comment.getId(), author, kept), false);
    }

    private static PassageCommentResponse toResponse(
            PassageAnnotationEntity comment, List<PassageAnnotationEntity> replies, Feedback feedback, boolean underSpoiler) {
        var mark = new Mark(comment.isSpoiler(), underSpoiler);
        Long id = comment.getId();
        List<PassageCommentResponse> replyResponses = replies.stream()
                .sorted(Comparator.comparing(PassageAnnotationEntity::getCreatedAt))
                .map(reply -> toResponse(reply, List.of(), feedback, !comment.isDeleted() && mark.effective()))
                .toList();

        if (comment.isDeleted()) {
            return new PassageCommentResponse(
                    id, 0L, null, null, "", false, false, comment.getCreatedAt(), List.of(),
                    null, null, null, null, null, List.of(), List.of(), 0L, 0L, 0, replyResponses, false, true, false, null);
        }

        var summary = feedback.of(comment);

        return new PassageCommentResponse(
                id,
                comment.getUserId(),
                summary.pseudo(),
                summary.avatarUrl(),
                comment.getBody(),
                mark.effective(),
                summary.mine(),
                comment.getCreatedAt(),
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
                replyResponses,
                summary.deletedAuthor(), false, comment.isEdited(), mark.ownSpoiler());
    }
}
