package com.novelrealm.module.discussion.feedback;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.EmojiValidator;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReactionPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.ReactToCommentRequest;
import com.novelrealm.module.discussion.vote.CommentVoteService;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.discussion.vote.VoteOnCommentRequest;

/**
 * The source locks the reader and checks the message before a vote or reaction. A gesture that says the state it wants,
 * sent again after its answer was lost, finds that state and changes nothing: it neither takes the first one back nor
 * tells the author twice.
 */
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

    public CommentReactionsResponse react(Long readerId, MessagePostedEvent target, ReactToCommentRequest gesture) {
        String emoji = gesture.emoji();
        Boolean wanted = gesture.active();

        if (wanted != null && wanted == reactions.holds(target.kind(), target.messageId(), readerId, emoji)) {
            return reactions.current(target.kind(), target.messageId(), readerId);
        }

        CommentReactionsResponse after = reactions.toggle(target.kind(), target.messageId(), readerId, emoji);
        boolean added = EmojiValidator.sanitize(emoji).filter(after.myReactions()::contains).isPresent();

        // Under a post only a heart tells the author, and the vote for is that heart.
        if (target.kind() != SourceKind.POST_COMMENT) {
            changed(readerId, target, added);
        }

        return after;
    }

    public CommentVotesResponse vote(Long readerId, MessagePostedEvent target, VoteOnCommentRequest gesture) {
        int value = gesture.value();
        Boolean wanted = gesture.active();

        if (wanted != null && wanted == votes.holds(target.kind(), target.messageId(), readerId, value)) {
            return votes.current(target.kind(), target.messageId(), readerId);
        }

        CommentVotesResponse after = votes.vote(target.kind(), target.messageId(), readerId, value);
        changed(readerId, target, after.myVote() == CommentVotesResponse.VOTE_FOR);

        return after;
    }

    private void changed(Long readerId, MessagePostedEvent target, boolean positive) {
        if (!readerId.equals(target.authorId())) {
            events.publishEvent(positive
                    ? new ReactionPostedEvent(readerId, target)
                    : new ReactionPostedEvent.Withdrawn(readerId, target));
        }

        if (target.kind() != SourceKind.POST_COMMENT) {
            events.publishEvent(new DiscussionChangedEvent(target.locationId(), target.kind()));
        }
    }
}
