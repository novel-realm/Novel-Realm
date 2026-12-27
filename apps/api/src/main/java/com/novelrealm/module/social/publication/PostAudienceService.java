package com.novelrealm.module.social.publication;

import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.novelrealm.module.discussion.mention.MentionService;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.feed.PostActivityEvent.MentionsChanged;

@Service
class PostAudienceService {

    private final MentionService mentions;
    private final ApplicationEventPublisher events;

    PostAudienceService(MentionService mentions, ApplicationEventPublisher events) {
        this.mentions = mentions;
        this.events = events;
    }

    void publish(long post, long author, UpdateSocialPostRequest request) {
        Set<Long> notified = request.mentionedUserIds() == null ? Set.of() : revise(post, author, request).added();

        events.publishEvent(new PostActivityEvent.Published(post, null, notified));
    }

    MentionsChanged revise(long post, long author, UpdateSocialPostRequest request) {
        var revision = mentions.revisePost(post, author, request.words(), request.mentionedUserIds());
        var change = new MentionsChanged(post, author, Set.copyOf(revision.added()), revision.removed());

        if (change.changed()) {
            events.publishEvent(change);
        }

        return change;
    }

    void edited(long post) {
        events.publishEvent(new PostActivityEvent.PostVisibilityChanged(post, null));
    }

    void withdraw(long post) {
        events.publishEvent(new PostActivityEvent.PostWithdrawn(post));
    }
}
