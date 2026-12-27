package com.novelrealm.module.social.conversation;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.discussion.feedback.CommentFeedbackService;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.CommentReactorService;
import com.novelrealm.module.discussion.reaction.ReactToCommentRequest;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.discussion.vote.VoteOnCommentRequest;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;

@Service
@Transactional
class PostCommentFeedbackService {

    private final PostCommentAccessService access;
    private final CommentFeedbackService feedback;
    private final CommentReactorService reactors;

    PostCommentFeedbackService(PostCommentAccessService access, CommentFeedbackService feedback, CommentReactorService reactors) {
        this.access = access;
        this.feedback = feedback;
        this.reactors = reactors;
    }

    CommentReactionsResponse react(Reader reader, long id, ReactToCommentRequest request) {
        var place = access.open(reader, access.postOf(id), true);

        return feedback.react(place.viewer(), access.visit(place, id, true), request);
    }

    CommentVotesResponse vote(Reader reader, long id, VoteOnCommentRequest request) {
        var place = access.open(reader, access.postOf(id), true);

        return feedback.vote(place.viewer(), access.visit(place, id, true), request);
    }

    @Transactional(readOnly = true)
    List<ReactorResponse> reactors(Reader reader, long id) {
        var place = access.open(reader, access.postOf(id), false);
        access.visit(place, id, false);

        return reactors.reactors(SourceKind.POST_COMMENT, id, place.viewer());
    }
}
