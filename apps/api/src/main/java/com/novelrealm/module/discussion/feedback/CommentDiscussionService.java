package com.novelrealm.module.discussion.feedback;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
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
    public List<MentionResponse> announce(MessagePostedEvent message, CommentProjection.@Nullable InChapter repliedTo,
            @Nullable List<Long> mentionedUserIds) {
        List<Long> recipients = new ArrayList<>();

        if (repliedTo != null) {
            addReply(recipients, repliedTo);
            addReply(recipients, repliedTo.getParent());
        }

        return announceTo(message, recipients, mentionedUserIds).mentions();
    }

    public Announcement announceTo(MessagePostedEvent message, List<Long> recipients, @Nullable List<Long> mentionedUserIds) {
        List<MentionResponse> kept = mentions.attach(message, mentionedUserIds);
        Map<Long, Object> notices = new TreeMap<>();
        recipients.forEach(id -> notices.put(id, new ReplyPostedEvent(id, message)));
        kept.forEach(mention -> notices.putIfAbsent(
                mention.userId(), new MentionPostedEvent(mention.userId(), message)));
        notices.values().forEach(events::publishEvent);

        return new Announcement(kept, Set.copyOf(notices.keySet()));
    }

    public record Announcement(List<MentionResponse> mentions, Set<Long> recipients) {}

    private static void addReply(List<Long> recipients, CommentProjection.@Nullable InChapter recipient) {
        if (recipient != null && !recipient.isDeleted()) {
            recipients.add(recipient.getUserId());
        }
    }

    public boolean reviseMentions(MessagePostedEvent message, @Nullable List<Long> mentionedUserIds) {
        var added = mentions.revise(message, mentionedUserIds);
        added.stream().sorted()
                .forEach(id -> events.publishEvent(new MentionPostedEvent(id, message)));

        return !added.isEmpty();
    }

    public void announceChapterEdit(MessagePostedEvent message) {
        events.publishEvent(new MessagePostedEvent.Edited(message));
        events.publishEvent(new DiscussionChangedEvent(message.locationId(), message.kind()));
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
