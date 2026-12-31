package com.novelrealm.module.discussion.thread;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
import com.novelrealm.module.discussion.message.CommentProjection.Mark;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.stream.InboxClient;

/** Load authors, mentions, reactions and votes once per page, then assemble the visible threads. */
@Service
public class ChapterCommentResponseService {

    private final CommentSummaryService summaries;

    ChapterCommentResponseService(CommentSummaryService summaries) {
        this.summaries = summaries;
    }

    List<ChapterCommentResponse> threads(List<ChapterCommentEntity> roots,
            Map<Long, List<ChapterCommentEntity>> repliesByRoot, @Nullable Long readerId,
            HiddenMembersProjection hidden) {
        var replies = repliesByRoot.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                entry -> entry.getValue().stream().map(ThreadMessageProjection::chapter).toList()));

        return render(roots.stream().map(ThreadMessageProjection::chapter).toList(), replies,
                new Reader(SourceKind.CHAPTER_COMMENT, readerId, hidden, false));
    }

    public record Reader(SourceKind kind, @Nullable Long id, HiddenMembersProjection hidden, boolean removesOthers) {}

    public List<ChapterCommentResponse> render(List<ThreadMessageProjection> roots, Map<Long, List<ThreadMessageProjection>> repliesByRoot,
            Reader reader) {
        var messages = Stream.concat(roots.stream(), repliesByRoot.values().stream().flatMap(List::stream)).toList();
        Feedback feedback = summaries.load(reader.kind(), messages, reader.id(), reader.hidden());

        return roots.stream()
                .filter(root -> !root.deleted() || repliesByRoot.containsKey(root.id()))
                .map(root -> toResponse(root, repliesByRoot.getOrDefault(root.id(), List.of()), feedback, reader.removesOthers(), false))
                .toList();
    }

    static ChapterCommentResponse posted(ChapterCommentEntity comment, UserCardProjection author, List<MentionResponse> kept) {
        return toResponse(ThreadMessageProjection.chapter(comment), List.of(), Feedback.posted(comment.getId(), author, kept), false, false);
    }

    private static ChapterCommentResponse toResponse(
            ThreadMessageProjection comment, List<ThreadMessageProjection> replies, Feedback feedback,
            boolean removesOthers, boolean underSpoiler) {
        var mark = new Mark(comment.spoiler(), underSpoiler);
        var children = replies.stream().map(reply -> toResponse(reply, List.of(), feedback, removesOthers,
                !comment.deleted() && mark.effective())).toList();

        if (comment.deleted()) {
            return new ChapterCommentResponse(
                    comment.id(), null, null, null, null, true, false, false, comment.createdAt(), comment.updatedAt(),
                    List.of(), null, null, null, null, null, List.of(), List.of(), 0L, 0L, 0, children, false, false, false, null);
        }

        var summary = feedback.of(comment);
        boolean covered = InboxClient.ignoresMark(mark.effective(), summary.mine());
        var shown = covered ? comment.saying(InboxClient.spoilerLine()) : comment;

        return new ChapterCommentResponse(
                comment.id(), comment.userId(), summary.pseudo(), summary.avatarUrl(), shown.body(), false,
                summary.mine(), comment.edited(), comment.createdAt(), comment.updatedAt(),
                covered ? List.of() : summary.mentions(),
                shown.gifUrl(), shown.gifPreviewUrl(), shown.favoriteKey(), shown.gifWidth(), shown.gifHeight(),
                summary.reactions().reactions(), summary.reactions().myReactions(),
                summary.votes().likes(), summary.votes().dislikes(), summary.votes().myVote(), children,
                summary.deletedAuthor(), mark.effective(), removesOthers || summary.mine(), mark.ownSpoiler());
    }
}
