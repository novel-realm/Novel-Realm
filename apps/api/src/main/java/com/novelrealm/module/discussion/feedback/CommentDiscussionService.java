package com.novelrealm.module.discussion.feedback;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.discussion.message.CommentProjection;
import com.novelrealm.module.discussion.message.MentionPostedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionService;
import com.novelrealm.module.discussion.vote.CommentVoteService;

/** Mentions and reply recipients are recorded in the same transaction as their comment. */
@Service
public class CommentDiscussionService {

    private final MentionService mentions;
    private final CommentReactionService reactions;
    private final CommentVoteService votes;
    private final ApplicationEventPublisher events;

    public CommentDiscussionService(MentionService mentions, CommentReactionService reactions,
            CommentVoteService votes, ApplicationEventPublisher events) {
        this.mentions = mentions;
        this.reactions = reactions;
        this.votes = votes;
        this.events = events;
    }

    /** A reply takes precedence over a mention. All writers lock the recipients' bells in ascending id order. */
    public List<MentionResponse> announce(MessagePostedEvent message, @Nullable CommentProjection repliedTo,
            @Nullable List<Long> mentionedUserIds) {
        List<MentionResponse> kept = mentions.attach(message, mentionedUserIds);
        Map<Long, Object> notices = new TreeMap<>();

        if (repliedTo != null) {
            addReply(notices, message, repliedTo);
            addReply(notices, message, repliedTo.getParent());
        }

        kept.forEach(mention -> notices.putIfAbsent(
                mention.userId(), new MentionPostedEvent(mention.userId(), message)));
        notices.values().forEach(events::publishEvent);

        return kept;
    }

    /** A removed root still anchors its thread but no longer receives replies. */
    private static void addReply(Map<Long, Object> notices, MessagePostedEvent message,
            @Nullable CommentProjection recipient) {
        if (recipient != null && !recipient.isDeleted()) {
            Long authorId = recipient.getUserId();
            notices.put(authorId, new ReplyPostedEvent(authorId, message));
        }
    }

    public boolean edited(MessagePostedEvent message, @Nullable List<Long> mentionedUserIds) {
        var added = mentions.revise(message, mentionedUserIds);
        added.stream().sorted()
                .forEach(id -> events.publishEvent(new MentionPostedEvent(id, message)));

        return !added.isEmpty();
    }

    public List<MentionResponse> mentionsOf(SourceKind kind, long id, long reader) {
        return mentions.mentionsOf(kind, List.of(id), reader).getOrDefault(id, List.of());
    }

    /** Removes only the named messages' feedback. Their replies keep their own. */
    public void forget(SourceKind kind, List<Long> ids) {
        mentions.deleteFor(kind, ids);
        reactions.deleteFor(kind, ids);
        votes.deleteFor(kind, ids);
    }
}
