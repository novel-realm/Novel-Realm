package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import com.novelrealm.module.notification.read.NotificationReadEvent;

/** A gesture that takes a line out of a bell, or brings it back, tells the member whose bell it is, once. */
@RecordApplicationEvents
class SocialFeedControllerNoticesIntegrationTest extends SocialFeedControllerFixtureTest {

    @Autowired private ApplicationEvents published;

    @ParameterizedTest
    @ValueSource(strings = {"REFUSED", "CANCELLED"})
    void aRequestThatEndsLeavesTheBellOfWhoReceivedIt(String end) throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", author.follow(), null, 200);
        assertThat(unread(author)).isOne();

        if (end.equals("REFUSED")) {
            call(author, "DELETE", "/api/me/follow-requests/" + viewer.id(), null, 204);
        } else {
            call(viewer, "DELETE", author.follow(), null, 204);
        }

        assertThat(unread(author)).isZero();
        assertThat(signalled()).containsExactly(author.id());
    }

    @Test
    void aFollowThatEndsLeavesTheBellOfBothMembers() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "PUT", viewer.accept(), null, 204);
        assertThat(unread(viewer)).isOne();
        published.clear();

        call(viewer, "DELETE", author.follow(), null, 204);
        call(viewer, "DELETE", author.follow(), null, 204);

        assertThat(unread(viewer)).isZero();
        assertThat(signalled()).containsExactly(viewer.id());
    }

    @Test
    void aProfileThatOpensAnswersItsRequestsWithOneSignalToItsOwner() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", author.follow(), null, 200);
        call(neighbor, "PUT", author.follow(), null, 200);
        published.clear();

        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", false), 200);

        assertThat(unread(author)).isZero();
        assertThat(signalled()).containsExactly(author.id());
    }

    @Test
    void aReplyRemovedByItsAuthorLeavesTheBellOfThePostAuthor() throws Exception {
        long post = publish(author, "replied", Map.of("text", "Hello"), 201).get("id").asLong();
        long reply = call(viewer, "POST", POSTS + "/" + post + "/replies", Map.of("body", "Mine"), 201).get("id").asLong();
        assertThat(unread(author)).isOne();

        call(viewer, "DELETE", POSTS + "/" + post + "/replies/" + reply, null, 204);

        assertThat(unread(author)).isZero();
        assertThat(signalled()).containsExactly(author.id());
    }

    @Test
    void aReplyThePostAuthorReportedLeavesTheirBellAndAStrangersReportChangesNothing() throws Exception {
        long post = publish(author, "reported", Map.of("text", "Hello"), 201).get("id").asLong();
        String replies = POSTS + "/" + post + "/replies/";
        long reply = call(viewer, "POST", POSTS + "/" + post + "/replies", Map.of("body", "Rude"), 201).get("id").asLong();

        call(neighbor, "POST", replies + reply + "/reports", Map.of("reasonCode", "SPAM"), 204);
        assertThat(unread(author)).isOne();
        assertThat(signalled()).isEmpty();
        call(author, "POST", replies + reply + "/reports", Map.of("reasonCode", "SPAM"), 204);

        assertThat(unread(author)).isZero();
        assertThat(signalled()).containsExactly(author.id());
    }

    @Test
    void aPostWithdrawnTakesItsLikesOutOfTheBellAndKeepsTheReplies() throws Exception {
        long post = publish(author, "withdrawn", Map.of("text", "Hello"), 201).get("id").asLong();
        call(viewer, "PUT", POSTS + "/" + post + "/reaction", null, 200);
        call(neighbor, "POST", POSTS + "/" + post + "/replies", Map.of("body", "Mine"), 201);
        assertThat(unread(author)).isEqualTo(2);

        call(author, "DELETE", POSTS + "/" + post, null, 204);
        call(author, "DELETE", POSTS + "/" + post, null, 204);

        assertThat(get(author, INBOX).get("items").findValues("kind").toString()).isEqualTo("[\"POST_REPLY\"]");
        assertThat(signalled()).containsExactly(author.id());
    }

    @Test
    void onlyDeletingThePostClearsTheLikesOfAFrozenQuoteOrCaptionedReview() throws Exception {
        long quote = privateQuote(chapter);
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("body", "Good", "rating", 4), 200).get("id").asLong();
        long bare = publish(author, "bare", Map.of("quoteId", quote), 201).get("id").asLong();
        long captioned = publish(author, "captioned", Map.of("reviewId", review, "text", "My words"), 201).get("id").asLong();
        call(viewer, "PUT", POSTS + "/" + bare + "/reaction?reveal=true", null, 200);
        call(viewer, "PUT", POSTS + "/" + captioned + "/reaction?reveal=true", null, 200);
        assertThat(unread(author)).isEqualTo(2);

        call(author, "DELETE", "/api/quotes/" + quote, null, 204);

        assertThat(unread(author)).isEqualTo(2);
        assertThat(signalled()).isEmpty();

        call(author, "DELETE", reviews + "/me", null, 204);

        assertThat(unread(author)).isEqualTo(2);
        assertThat(signalled()).isEmpty();
        call(author, "DELETE", POSTS + "/" + bare, null, 204);

        assertThat(unread(author)).isOne();
        assertThat(signalled()).containsExactly(author.id());
    }

    @Test
    void aGroupTurnedUnreadComesBackAtOnceWithOneSignal() throws Exception {
        for (Member member : List.of(viewer, neighbor)) {
            long post = publish(author, "liked by " + member.id(), Map.of("text", "Hello"), 201).get("id").asLong();
            call(member, "PUT", POSTS + "/" + post + "/reaction", null, 200);
        }

        List<String> keys = get(author, INBOX).get("items").valueStream().map(item -> item.get("id").asString()).toList();
        String group = "?keys=" + String.join("&keys=", keys);
        call(author, "PUT", INBOX + "/read" + group, null, 204);
        assertThat(get(author, INBOX + "/unread-count").get("count").asLong()).isZero();
        published.clear();

        call(author, "PUT", INBOX + "/unread" + group, null, 204);
        call(author, "PUT", INBOX + "/unread" + group, null, 204);

        assertThat(get(author, INBOX + "/unread-count").get("count").asLong()).isEqualTo(2);
        assertThat(signalled()).containsExactly(author.id());
    }

    /** A block hides each from the other; a mute hides the member from its owner alone. */
    @ParameterizedTest
    @CsvSource({"blocks,0,true", "mutes,0,false"})
    void aRestrictionAndItsLiftingMoveTheBellOfWhoReadsDifferently(String kind, long hidden, boolean both) throws Exception {
        long post = publish(author, "restricted", Map.of("text", "Hello"), 201).get("id").asLong();
        call(viewer, "POST", POSTS + "/" + post + "/replies", Map.of("body", "Mine"), 201);
        String path = "/api/me/" + kind + "/" + viewer.id();
        List<Long> told = both ? List.of(author.id(), viewer.id()) : List.of(author.id());

        call(author, "PUT", path, null, 204);
        call(author, "PUT", path, null, 204);
        assertThat(unread(author)).isEqualTo(hidden);
        assertThat(signalled()).containsExactlyElementsOf(told);
        published.clear();

        call(author, "DELETE", path, null, 204);
        call(author, "DELETE", path, null, 204);

        assertThat(unread(author)).isOne();
        assertThat(signalled()).containsExactlyElementsOf(told);
    }

    @Test
    void anAccountThatClosesTakesItsFollowsAndLikesAndLeavesItsRepliesAndTheLikesOfOthers() throws Exception {
        long shared = publish(author, "shared", Map.of("text", "Hello"), 201).get("id").asLong();
        long alone = publish(author, "alone", Map.of("text", "Again"), 201).get("id").asLong();
        call(neighbor, "PUT", POSTS + "/" + shared + "/reaction", null, 200);
        call(viewer, "PUT", POSTS + "/" + shared + "/reaction", null, 200);
        call(viewer, "PUT", POSTS + "/" + alone + "/reaction", null, 200);
        call(viewer, "POST", POSTS + "/" + shared + "/replies", Map.of("body", "Mine"), 201);
        call(viewer, "PUT", author.follow(), null, 200);
        assertThat(unread(author)).isEqualTo(4);

        call(viewer, "DELETE", "/api/users/me", null, 204);

        var items = get(author, INBOX).get("items");
        assertThat(items.findValues("kind").toString()).isEqualTo("[\"POST_REPLY\", \"POST_LIKE\"]");
        assertThat(items.at("/0/actorDeleted").asBoolean()).isTrue();
        assertThat(items.at("/1/actorId").asLong()).isEqualTo(neighbor.id());
        assertThat(items.at("/1/eventCount").asInt()).isOne();
        assertThat(unread(author)).isEqualTo(2);
        assertThat(signalled()).contains(author.id()).containsOnly(author.id());
    }

    @Test
    void readingAnEmptyOrReadLineSendsNoSignalAndReadingEverythingSendsOne() throws Exception {
        long post = publish(author, "read", Map.of("text", "Hello"), 201).get("id").asLong();
        call(viewer, "PUT", POSTS + "/" + post + "/reaction", null, 200);
        comment();

        call(author, "PUT", INBOX + "/read-all", null, 204);
        assertThat(signalled()).containsExactly(author.id());
        published.clear();

        String key = get(author, INBOX).at("/items/0/id").asString();
        call(author, "PUT", INBOX + "/" + key + "/read", null, 204);
        call(author, "PUT", INBOX + "/read-all", null, 204);
        assertThat(signalled()).isEmpty();

        call(author, "PUT", INBOX + "/" + key + "/unread", null, 204);
        assertThat(signalled()).containsExactly(author.id());
    }

    /** A mention of the author under the chapter, the other half of the inbox. */
    private void comment() {
        jdbc.sql("""
                WITH comment AS (
                    INSERT INTO chapter_comment(chapter_id, user_id, body, is_spoiler, created_at, updated_at)
                    VALUES (:chapter, :viewer, 'Body', false, now(), now()) RETURNING id)
                INSERT INTO notification(user_id, actor_id, type, novel_id, chapter_id, comment_kind, comment_id, excerpt,
                    created_at, updated_at)
                SELECT :author, :viewer, 'MENTION', :novel, :chapter, 'CHAPTER_COMMENT', id, 'Body', now(), now() FROM comment
                """).param("chapter", chapter).param("viewer", viewer.id()).param("author", author.id()).param("novel", novel)
                .update();
    }

    private long unread(Member member) throws Exception {
        return get(member, INBOX).get("unreadCount").asLong();
    }

    private List<Long> signalled() {
        return published.stream(NotificationReadEvent.class).map(NotificationReadEvent::userId).toList();
    }
}
