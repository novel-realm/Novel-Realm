package com.novelrealm.module.discussion.feedback;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.EmojiValidator;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReactionPostedEvent;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;

/** The source locks the reader and checks the message before a vote or reaction. */
@Service
public class CommentFeedbackService {

    private final CommentReactionService reactions;
    private final CommentVoteService votes;
    private final ApplicationEventPublisher events;

    public CommentFeedbackService(CommentReactionService reactions, CommentVoteService votes,
            ApplicationEventPublisher events) {
        this.reactions = reactions;
        this.votes = votes;
        this.events = events;
    }

    public CommentReactionsResponse react(Long readerId, MessagePostedEvent target, String emoji) {
        CommentReactionsResponse after = reactions.toggle(target.kind(), target.messageId(), readerId, emoji);
        boolean added = EmojiValidator.sanitize(emoji).filter(after.myReactions()::contains).isPresent();
        changed(readerId, target, added);

        return after;
    }

    public CommentVotesResponse vote(Long readerId, MessagePostedEvent target, int value) {
        CommentVotesResponse after = votes.vote(target.kind(), target.messageId(), readerId, value);
        changed(readerId, target, after.myVote() == CommentVotesResponse.VOTE_FOR);

        return after;
    }

    private void changed(Long readerId, MessagePostedEvent target, boolean positive) {
        if (positive && !readerId.equals(target.authorId())) {
            events.publishEvent(new ReactionPostedEvent(readerId, target));
        }

        events.publishEvent(new DiscussionChangedEvent(target.chapterId(), target.kind(), target.blockIndex()));
    }
}
