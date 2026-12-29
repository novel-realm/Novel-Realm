package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.review.ReviewTakedownService;
import com.novelrealm.module.social.takedown.PostTakedownService;

/** A phone keeps the words of an alert it shows until it is told to read them again. */
@RecordApplicationEvents
class SpoilerSignalGateTest extends SocialFeedControllerFixtureTest {

    private static final String CHATS = "/api/messaging/conversations";

    @Autowired private ApplicationEvents events;
    @Autowired private PostTakedownService posts;
    @Autowired private ReviewTakedownService reviews;

    enum Change { WORDS, MARK, CHAPTER, TEAM_CHAPTER, QUOTE, REVIEW, TEAM_REVIEW, TAKEN_DOWN, WITHDRAWN }

    @ParameterizedTest
    @EnumSource(Change.class)
    void whatAPostStopsShowingLeavesTheAlertsAlreadyOnAPhone(Change change) throws Exception {
        long source = source(change);
        var draft = Map.of("text", "Hi @" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()), key(change), source);
        long post = publish(author, "post", draft, 201).get("id").asLong();
        send(neighbor, Map.of("kind", "POST", "objectId", post, "text", "Beside it"));
        events.clear();

        apply(change, post, source);

        assertThat(told()).contains(viewer.id()).doesNotContain(neighbor.id());
        assertThat(events.stream(DirectAlertEvent.class).map(DirectAlertEvent::recipientId)).containsOnly(viewer.id());
    }

    private long source(Change change) throws Exception {
        return switch (change) {
            case QUOTE -> privateQuote(chapter);
            case REVIEW, TEAM_REVIEW -> review(false);
            default -> novel;
        };
    }

    private static String key(Change change) {
        return switch (change) {
            case QUOTE -> "quoteId";
            case REVIEW, TEAM_REVIEW -> "reviewId";
            default -> "novelId";
        };
    }

    private void apply(Change change, long post, long source) throws Exception {
        String path = POSTS + "/" + post;
        var mentioned = List.of(viewer.id());
        String words = "Hi @" + viewer.pseudo();

        switch (change) {
            case WORDS -> call(author, "PATCH", path, Map.of("text", words + "!", "novelId", novel, "mentionedUserIds", mentioned), 200);
            case MARK -> call(author, "PATCH", path, Map.of("text", words, "novelId", novel, "spoiler", true), 200);
            case CHAPTER -> call(author, "PATCH", path, Map.of("text", words, "chapterId", chapter), 200);
            case TEAM_CHAPTER -> posts.anchorOn(post, chapter);
            case QUOTE -> call(author, "PUT", "/api/quotes/" + source + "/spoiler", null, 204);
            case REVIEW -> review(true);
            case TEAM_REVIEW -> reviews.markSpoiler(source, true);
            case TAKEN_DOWN -> posts.hide(post);
            case WITHDRAWN -> call(author, "DELETE", path, null, 204);
        }
    }

    private long review(boolean marked) throws Exception {
        var body = Map.of("rating", 4, "body", "Good", "spoiler", marked);

        return call(author, "PUT", "/api/novels/" + novel + "/reviews", body, 200).get("id").asLong();
    }

    @Test
    void anEditThatChangesNothingAndAReadMessageDisturbNoPhone() throws Exception {
        var draft = Map.of("text", "Hi @" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()));
        long post = publish(author, "post", draft, 201).get("id").asLong();
        String chat = send(neighbor, Map.of("kind", "POST", "objectId", post, "text", "Beside it"));
        long last = get(viewer, chat).at("/lastMessage/id").asLong();
        call(viewer, "PUT", chat + "/read", Map.of("messageId", last), 204);
        events.clear();

        call(author, "PATCH", POSTS + "/" + post, draft, 200);
        assertThat(told()).isEmpty();
        call(author, "PATCH", POSTS + "/" + post, Map.of("text", "Hi @" + viewer.pseudo(), "spoiler", true), 200);

        assertThat(told()).containsExactly(viewer.id());
        assertThat(events.stream(DirectAlertEvent.class)).isEmpty();
    }

    @Test
    void theWordsALikeQuotesFollowTheEditOfThePost() throws Exception {
        String post = POSTS + "/" + publish(author, "post", Map.of("text", "Helo"), 201).get("id").asLong();
        call(viewer, "PUT", post + "/reaction", null, 200);
        events.clear();

        call(author, "PATCH", post, Map.of("text", "Hello"), 200);

        assertThat(told()).containsExactly(author.id());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void anAuthorWhoClosesTheirPostsTakesBackTheWordsSentBesideThem(boolean dropsAFollower) throws Exception {
        if (dropsAFollower) {
            call(viewer, "PUT", author.follow(), null, 200);
            call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
            call(neighbor, "PUT", author.follow(), null, 200);
            call(author, "PUT", "/api/me/follow-requests/" + neighbor.id() + "/accept", null, 204);
        }

        long post = publish(author, "post", Map.of("text", "Hello"), 201).get("id").asLong();
        send(neighbor, Map.of("kind", "POST", "objectId", post, "text", "Beside it"));
        assertThat(get(viewer, CHATS + "/alerts").toString()).contains("Beside it");
        events.clear();

        if (dropsAFollower) {
            call(author, "DELETE", "/api/me/followers/" + viewer.id(), null, 204);
        } else {
            call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        }

        assertThat(get(viewer, CHATS + "/alerts").toString()).doesNotContain("Beside it");
        assertThat(events.stream(DirectAlertEvent.class)).containsExactly(new DirectAlertEvent(viewer.id()));
    }

    @Test
    void markingAQuoteTakesBackTheWordsSentBesideIt() throws Exception {
        long quote = privateQuote(chapter);
        send(author, Map.of("kind", "QUOTE", "objectId", quote, "text", "The end"));
        String mark = "/api/quotes/" + quote + "/spoiler";
        events.clear();

        call(author, "PUT", mark, null, 204);
        call(author, "PUT", mark, null, 204);

        assertThat(events.stream(DirectAlertEvent.class)).containsExactly(new DirectAlertEvent(viewer.id()));
        assertThat(get(viewer, CHATS + "/alerts").toString()).doesNotContain("The end");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CHAPTER_COMMENT", "PASSAGE_COMMENT"})
    void theMarkOfTheTeamReachesTheBellOfThoseTheMessageTold(String kind) throws Exception {
        Member moderator = member("Moderator", "safety@example.test");
        boolean passage = kind.equals("PASSAGE_COMMENT");
        String path = "/api/chapters/" + chapter + (passage ? "/passages/comments" : "/comments");
        var words = Map.of("body", "@" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()),
                "blockIndex", 0, "textHash", "0123456789abcdef");
        long id = call(author, "POST", path, words, 201).get("id").asLong();
        call(neighbor, "POST", "/api/community/" + kind + "/" + id + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        long report = jdbc.sql("SELECT id FROM social_report WHERE reporter_id = ?").param(neighbor.id()).query(Long.class).single();
        events.clear();

        String decision = "/api/admin/moderation/cases/" + report + "/decision";
        call(moderator, "POST", decision, Map.of("move", "MARK_SPOILER", "reason", "SPOILER"), 200);

        assertThat(told()).contains(viewer.id());
        assertThat(get(viewer, INBOX).at("/items/0/excerpt").isNull()).isTrue();
    }

    /** The viewer follows the sender first, so that the message is no request and its words show. */
    private String send(Member sender, Map<String, Object> message) throws Exception {
        call(viewer, "PUT", sender.follow(), null, 200);
        String chat = CHATS + "/" + call(sender, "POST", CHATS, Map.of("memberId", viewer.id()), 200).get("id").asLong();
        var body = new HashMap<>(message);
        body.put("clientId", UUID.randomUUID());
        call(sender, "POST", chat + "/messages", body, 201);

        return chat;
    }

    private List<Long> told() {
        return events.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId).toList();
    }
}
