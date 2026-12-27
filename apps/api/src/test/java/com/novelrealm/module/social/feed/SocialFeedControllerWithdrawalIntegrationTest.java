package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.module.notification.social.SocialNoticeEvent;

@RecordApplicationEvents
class SocialFeedControllerWithdrawalIntegrationTest extends SocialFeedControllerPublicationFixtureTest {

    @Autowired private ApplicationEvents published;
    @Autowired private SocialInboxService inbox;

    @ParameterizedTest
    @CsvSource({"POSTS,2", "REVIEWS,1", "OFF,0"})
    void changingTheBellCancelsOnlyExcludedDeliveriesAndKeepsTheHistory(String level, int remaining) throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        long post = publish(author, "post", recap("Words"), 201).get("id").asLong();
        publishReview("Excellent");
        call(author, "POST", POSTS + "/" + post + "/comments", Map.of("body", "More"), 201);
        complete();

        var alerts = get(viewer, INBOX + "/alerts?after=0");
        assertThat(alerts).hasSize(3);
        var reply = alerts.get(2);
        String key = reply.get("id").asString();
        var push = new SocialNoticeEvent(viewer.id(), Long.parseLong(key.substring(7)), reply.get("seq").asLong(), "FOLLOWED_REPLY");
        assertThat(inbox.eligible(push)).isTrue();
        published.clear();

        call(viewer, "PATCH", author.follow(), Map.of("alerts", level), 200);

        assertThat(get(viewer, INBOX + "/alerts?after=0")).hasSize(remaining);
        assertThat(inbox.eligible(push)).isFalse();
        assertThat(get(viewer, INBOX + "/active?keys=" + key)).isEmpty();
        assertThat(get(viewer, INBOX).get("unreadCount").asInt()).isEqualTo(3);
        assertThat(published.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).containsOnlyOnce(viewer.id());

        call(viewer, "PATCH", author.follow(), Map.of("alerts", "POSTS_AND_REPLIES"), 200);
        assertThat(get(viewer, INBOX + "/alerts?after=0")).hasSize(remaining);
    }

    @ParameterizedTest
    @CsvSource({"mutes,true", "mutes,false", "blocks,true", "blocks,false"})
    void aRestrictionInEitherDirectionSilencesExistingAndNewPublications(String kind, boolean byReader) throws Exception {
        subscribe(viewer, "POSTS");
        publish(author, "first", recap("Before"), 201);
        complete();
        assertThat(get(viewer, INBOX).get("unreadCount").asInt()).isOne();
        published.clear();

        String path = "/api/me/" + kind + "/" + (byReader ? author.id() : viewer.id());
        call(byReader ? viewer : author, "PUT", path, null, 204);
        publish(author, "second", recap("After"), 201);
        complete();

        assertThat(get(viewer, INBOX).get("unreadCount").asInt()).isZero();
        assertThat(get(viewer, INBOX + "/alerts?after=0")).isEmpty();
        assertThat(published.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).contains(viewer.id());
        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE user_id = ? AND kind = 'FOLLOWED_POST'")
                .param(viewer.id()).query(Long.class).single()).isEqualTo(kind.equals("mutes") ? 1L : 0L);
    }

    @ParameterizedTest
    @CsvSource({"HIDE,true", "MODERATE,true", "REPORT,false", "WITHDRAW,false", "CLOSE,false"})
    void losingThePostWithdrawsBothKeysAndCancelsRetries(String action, boolean reversible) throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        long post = publish(author, "post", recap("Words"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        call(author, "POST", path + "/replies", Map.of("body", "Also"), 201);
        complete();

        var alerts = get(viewer, INBOX + "/alerts?after=0");
        assertThat(alerts).hasSize(2);
        String first = alerts.at("/0/id").asString();
        String active = INBOX + "/active?keys=" + first + "&keys=" + alerts.at("/1/id").asString();
        var push = new SocialNoticeEvent(viewer.id(), Long.parseLong(first.substring(7)), alerts.at("/0/seq").asLong(), "FOLLOWED_POST");
        assertThat(inbox.eligible(push)).isTrue();
        assertThat(get(viewer, active)).hasSize(2);
        published.clear();

        Member moderator = member("Moderator", "safety@example.test");
        String admin = "/api/admin/social/posts/" + post + "/hidden";

        switch (action) {
            case "HIDE" -> call(viewer, "PUT", path + "/hidden", null, 204);
            case "MODERATE" -> call(moderator, "PUT", admin, null, 204);
            case "REPORT" -> call(viewer, "POST", path + "/reports", Map.of("reasonCode", "SPAM"), 204);
            case "WITHDRAW" -> call(author, "DELETE", path, null, 204);
            case "CLOSE" -> call(author, "DELETE", "/api/users/me", null, 204);
            default -> throw new AssertionError(action);
        }

        assertThat(get(viewer, INBOX).get("items")).isEmpty();
        assertThat(get(viewer, INBOX + "/unread-count").get("count").asLong()).isZero();
        assertThat(get(viewer, active)).isEmpty();
        assertThat(inbox.eligible(push)).isFalse();
        assertThat(published.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).containsOnlyOnce(viewer.id());
        call(viewer, "GET", INBOX + "/" + first, null, 404);

        if (reversible) {
            if (action.equals("HIDE")) call(viewer, "DELETE", path + "/hidden", null, 204);
            else call(moderator, "DELETE", admin, null, 204);

            assertThat(get(viewer, active)).hasSize(2);
        }
    }

    @Test
    void deletingAReplyWithdrawsEachCopyAndDoesNotTouchThePost() throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        String path = POSTS + "/" + publish(neighbor, "post", recap("Words"), 201).get("id").asLong() + "/replies";
        long reply = call(author, "POST", path, Map.of("body", "Answer"), 201).get("id").asLong();
        complete();
        assertThat(get(viewer, INBOX).get("items")).hasSize(1);
        assertThat(get(neighbor, INBOX).get("items")).hasSize(1);
        published.clear();

        call(author, "DELETE", path + "/" + reply, null, 204);

        assertThat(get(viewer, INBOX).get("items")).isEmpty();
        assertThat(get(neighbor, INBOX).get("items")).isEmpty();
        assertThat(published.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId))
                .containsExactlyInAnyOrder(viewer.id(), neighbor.id());
    }

    @Test
    void aReportedReviewStaysOutAndDeletionClearsTheOtherRecipients() throws Exception {
        subscribe(viewer, "REVIEWS");
        subscribe(neighbor, "REVIEWS");
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("rating", 4, "body", "Text"), 200).get("id").asLong();
        complete();
        assertThat(get(viewer, INBOX).get("items")).hasSize(1);

        call(viewer, "POST", "/api/community/REVIEW/" + review + "/reports", Map.of("reasonCode", "SPAM"), 204);
        assertThat(get(viewer, INBOX).get("items")).isEmpty();
        assertThat(get(neighbor, INBOX).get("items")).hasSize(1);
        published.clear();
        call(author, "DELETE", reviews + "/me", null, 204);

        assertThat(get(neighbor, INBOX).get("items")).isEmpty();
        assertThat(published.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId)).contains(neighbor.id());
    }
}
