package com.novelrealm.module.discussion.thread;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.CommentContentRequest;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.MessageDeletedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;

/** What the author of a live message under a chapter does with it, including edits to the people it mentions. */
@Service
class OwnChapterCommentService {

    private final ChapterCommentRepository commentRepository;
    private final UserDirectoryService userDirectory;
    private final CommunityReportService reports;
    private final ChapterCommentResponseService responses;
    private final CommentDiscussionService discussion;
    private final ApplicationEventPublisher events;

    private final CommunityPolicyService policy;

    OwnChapterCommentService(CommunityPolicyService policy,
            ChapterCommentRepository commentRepository,
            UserDirectoryService userDirectory,
            CommunityReportService reports,
            ChapterCommentResponseService responses,
            CommentDiscussionService discussion,
            ApplicationEventPublisher events) {
        this.policy = policy;
        this.commentRepository = commentRepository;
        this.userDirectory = userDirectory;
        this.reports = reports;
        this.responses = responses;
        this.discussion = discussion;
        this.events = events;
    }

    /**
     * @throws ApiException when the message does not exist or is deleted
     * @throws ApiException when another user wrote it
     */
    @Transactional
    ChapterCommentResponse update(String email, Long commentId, UpdateChapterCommentRequest request) {
        Long authorId = userDirectory.requireIdByEmail(email);
        ChapterCommentEntity comment = findOwned(authorId, commentId, candidate -> !candidate.isDeleted());
        policy.requireNotSuspended(authorId);
        String text = CommentContentRequest.text(request.body(), () -> comment.getGifUrl() != null);
        boolean changed = comment.revise(text, request.spoiler());
        var message = MessagePostedEvent.chapter(comment);
        boolean mentioned = discussion.reviseMentions(message, request.mentionedUserIds());

        if (changed || mentioned) {
            policy.record(authorId, CommunityPolicyService.Action.COMMENT);
            discussion.announceChapterEdit(message);
        }

        HiddenMembersProjection hidden = userDirectory.hiddenFrom(authorId);
        List<ChapterCommentEntity> replies = liveRepliesOf(comment, hidden);

        return responses.threads(List.of(comment), Map.of(comment.getId(), replies), authorId, hidden).getFirst();
    }

    /** The root still anchors its replies. Flush first so concurrent feedback finishes before the cleanup. */
    @Transactional
    void delete(String email, Long commentId) {
        ChapterCommentEntity comment = findOwned(userDirectory.requireIdByEmail(email), commentId,
                ChapterCommentEntity::isWithdrawable);
        comment.softDelete();
        commentRepository.flush();
        discussion.forget(SourceKind.CHAPTER_COMMENT, List.of(commentId));

        events.publishEvent(new MessageDeletedEvent(SourceKind.CHAPTER_COMMENT, commentId));
        events.publishEvent(new DiscussionChangedEvent(comment.getChapterId(), SourceKind.CHAPTER_COMMENT));
    }

    private ChapterCommentEntity findOwned(Long authorId, Long commentId, Predicate<ChapterCommentEntity> open) {
        userDirectory.lockWriter(authorId);
        ChapterCommentEntity comment = commentRepository.findById(commentId)
                .filter(open)
                .orElseThrow(() -> new ApiException(DiscussionErrorKind.COMMENT_NOT_FOUND));
        if (!comment.getUserId().equals(authorId)) {
            throw new ApiException(DiscussionErrorKind.COMMENT_NOT_OWNED);
        }

        return comment;
    }

    private List<ChapterCommentEntity> liveRepliesOf(ChapterCommentEntity comment, HiddenMembersProjection hidden) {
        return comment.isRoot()
                ? commentRepository.findVisibleRepliesOf(List.of(comment.getId()), hidden.asParameter(),
                        reports.reportedBy(comment.getUserId(), Target.CHAPTER_COMMENT))
                : List.of();
    }
}
