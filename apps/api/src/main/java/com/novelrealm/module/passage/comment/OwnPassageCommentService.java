package com.novelrealm.module.passage.comment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.message.CommentContentRequest;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;

@Service
class OwnPassageCommentService {

    private final PassageThreadService threads;
    private final CommunityPolicyService policy;
    private final CommentDiscussionService discussion;

    OwnPassageCommentService(PassageThreadService threads, CommunityPolicyService policy,
            CommentDiscussionService discussion) {
        this.threads = threads;
        this.policy = policy;
        this.discussion = discussion;
    }

    @Transactional
    PassageCommentResponse update(String email, long id, UpdatePassageCommentRequest request) {
        var comment = threads.forEdit(email, id);
        policy.requireNotSuspended(comment.getUserId());
        String body = CommentContentRequest.text(request.body(), () -> comment.getGifUrl() != null);

        var message = new MessagePostedEvent(SourceKind.PASSAGE_COMMENT, id, comment.getUserId(),
                comment.getChapterId(), comment.getBlockIndex(), body);
        boolean mentioned = discussion.reviseMentions(message, request.mentionedUserIds());

        if (comment.revise(body, request.spoiler(), mentioned)) {
            policy.record(comment.getUserId(), CommunityPolicyService.Action.COMMENT);
            discussion.announceChapterEdit(message);
        }

        return threads.edited(comment);
    }
}
