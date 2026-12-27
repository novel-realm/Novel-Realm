package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

class SocialFeedControllerPublicationIntegrationTest extends SocialFeedControllerPublicationFixtureTest {

    @Autowired private ApplicationEventPublisher events;
    @Autowired private TransactionTemplate transactions;

    @ParameterizedTest
    @ValueSource(strings = {"POSTS", "POSTS_AND_REPLIES", "REVIEWS", "OFF"})
    void theBellMatchesTheLevelAndSharingAReviewKeepsOneReceipt(String level) throws Exception {
        subscribe(viewer, level);
        long note = publish(author, "note", recap("Hello"), 201).get("id").asLong();
        long quote = publish(author, "quote", Map.of("quoteId", privateQuote(chapter)), 201).get("id").asLong();
        long root = publish(neighbor, "question", recap("Question"), 201).get("id").asLong();
        long reply = call(author, "POST", POSTS + "/" + root + "/replies", Map.of("body", "Answer"), 201).get("id").asLong();
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("rating", 5, "body", "Good"), 200).get("id").asLong();
        complete();

        var before = get(viewer, INBOX).get("items");
        boolean reviewsOnly = level.equals("REVIEWS");
        assertThat(before.findValues("reviewId")).hasSize(reviewsOnly ? 1 : 0);

        if (reviewsOnly) {
            assertThat(before.at("/0/novelId").asLong()).isEqualTo(novel);
            assertThat(before.at("/0/reviewId").asLong()).isEqualTo(review);
            assertThat(before.at("/0/excerpt").isNull()).isTrue();
        }

        call(author, "PUT", reviews, Map.of("rating", 4), 200);
        long shared = publish(author, "review", Map.of("reviewId", review), 201).get("id").asLong();
        complete();

        var after = get(viewer, INBOX);
        var ids = after.get("items").findValues("postId").stream().map(JsonNode::asLong).toList();
        List<Long> expected = switch (level) {
            case "POSTS" -> List.of(shared, quote, note);
            case "POSTS_AND_REPLIES" -> List.of(shared, root, quote, note);
            case "REVIEWS" -> List.of(shared);
            default -> List.of();
        };

        assertThat(ids).containsExactlyElementsOf(expected);
        assertThat(after.get("unreadCount").asInt()).isEqualTo(ids.size());
        assertThat(get(viewer, INBOX + "/unread-count").get("count").asInt()).isEqualTo(ids.size());
        assertThat(get(viewer, INBOX + "/alerts?after=0")).hasSize(ids.size());
        checkReceipt(level, before, after, reply);
    }

    private static void checkReceipt(String level, JsonNode before, JsonNode after, long reply) {
        if (level.equals("REVIEWS")) {
            assertThat(after.at("/items/0/seq")).isEqualTo(before.at("/0/seq"));
        }

        if (level.equals("POSTS_AND_REPLIES")) {
            assertThat(after.at("/items/1/kind").asString()).isEqualTo("FOLLOWED_REPLY");
            assertThat(after.at("/items/1/replyId").asLong()).isEqualTo(reply);
            assertThat(after.at("/items/1/excerpt").asString()).isEqualTo("Answer");
        }
    }

    @Test
    void aSharedRatingKeepsItsReadStateAndYieldsToAMention() throws Exception {
        subscribe(viewer, "REVIEWS");
        subscribe(neighbor, "REVIEWS");
        long review = call(author, "PUT", "/api/novels/" + novel + "/reviews", Map.of("rating", 5), 200).get("id").asLong();
        complete();
        var original = get(viewer, INBOX).at("/items/0");
        call(viewer, "PUT", INBOX + "/targets/MEMBER/" + author.id() + "/read", null, 204);
        assertThat(get(viewer, INBOX).get("unreadCount").asInt()).isOne();
        call(viewer, "PUT", INBOX + "/targets/REVIEW/" + review + "/read", null, 204);
        assertThat(get(neighbor, INBOX).get("unreadCount").asInt()).isOne();

        long post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, review_id) VALUES (?, 'REVIEW', ?, ?) RETURNING id
                """).params(author.id(), novel, review).query(Long.class).single();
        transactions.executeWithoutResult(status -> events.publishEvent(new PostActivityEvent.Published(post, null, Set.of(neighbor.id()))));
        complete();

        var shared = get(viewer, INBOX).at("/items/0");
        assertThat(shared.get("id")).isEqualTo(original.get("id"));
        assertThat(shared.get("postId").asLong()).isEqualTo(post);
        assertThat(shared.get("read").asBoolean()).isTrue();
        assertThat(get(viewer, INBOX + "/alerts?after=0")).isEmpty();
        assertThat(get(neighbor, INBOX).get("items")).isEmpty();
    }

    @Test
    void twoPostsKeepTwoReceiptsDespiteReplaysAndRecipientsAlreadyToldAreSkipped() throws Exception {
        subscribe(viewer, "POSTS");
        subscribe(neighbor, "POSTS");
        long first = publish(author, "first", recap("First"), 201).get("id").asLong();
        publish(author, "first", recap("First"), 201);
        long second = publish(author, "second", recap("Second"), 201).get("id").asLong();
        long mentioned = jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Mention') RETURNING id")
                .param(author.id()).query(Long.class).single();

        transactions.executeWithoutResult(status -> {
            events.publishEvent(new PostActivityEvent.Published(first, null, Set.of()));
            events.publishEvent(new PostActivityEvent.Published(mentioned, null, Set.of(viewer.id())));
        });

        complete();

        var alerts = get(viewer, INBOX + "/alerts?after=0");
        assertThat(alerts.findValues("postId").stream().map(JsonNode::asLong)).containsExactly(first, second);
        assertThat(alerts.findValues("kind").stream().map(JsonNode::asString)).containsOnly("FOLLOWED_POST");
        assertThat(alerts.at("/1/seq").asLong()).isGreaterThan(alerts.at("/0/seq").asLong());
        assertThat(get(neighbor, INBOX).get("unreadCount").asInt()).isEqualTo(3);
        assertThat(get(author, INBOX).get("items").findValues("postId").stream().allMatch(JsonNode::isNull)).isTrue();
        call(viewer, "PUT", INBOX + "/targets/POST/" + first + "/read", null, 204);
        assertThat(get(viewer, INBOX).get("unreadCount").asInt()).isOne();
    }

    @Test
    void thePostAuthorAlreadyKnowsAndAPrivateDiscussionNeedsItsOwnInvitation() throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        subscribe(neighbor, "POSTS_AND_REPLIES");
        call(neighbor, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(author, "PUT", neighbor.follow(), null, 200);
        call(neighbor, "PUT", author.accept(), null, 204);
        long post = publish(neighbor, "private", recap("Private"), 201).get("id").asLong();
        String replies = POSTS + "/" + post + "/replies";
        call(author, "POST", replies, Map.of("body", "Secret"), 201);
        complete();

        assertThat(get(viewer, INBOX).get("items")).isEmpty();
        assertThat(get(neighbor, INBOX).get("items").findValues("kind").stream().map(JsonNode::asString))
                .containsExactly("POST_REPLY");

        call(viewer, "PUT", neighbor.follow(), null, 200);
        call(neighbor, "PUT", viewer.accept(), null, 204);
        call(author, "POST", replies, Map.of("body", "Second"), 201);
        complete();

        assertThat(get(viewer, INBOX).at("/items/0/excerpt").asString()).isEqualTo("Second");
        call(neighbor, "DELETE", "/api/me/followers/" + viewer.id(), null, 204);
        assertThat(get(viewer, INBOX).get("items")).isEmpty();
    }

    @Test
    void acceptingARequestStartsWithTheNextPublicationEvenWhenAnEarlierEventIsReplayed() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", author.follow(), null, 200);
        long first = publish(author, "pending", recap("Private"), 201).get("id").asLong();
        call(author, "PUT", viewer.accept(), null, 204);
        long second = publish(author, "accepted", recap("Welcome"), 201).get("id").asLong();

        transactions.executeWithoutResult(status -> events.publishEvent(new PostActivityEvent.Published(first, null, Set.of())));
        complete();

        var items = get(viewer, INBOX).get("items");
        assertThat(items.findValues("kind").stream().map(JsonNode::asString))
                .containsExactly("FOLLOWED_POST", "FOLLOW_REQUEST_ACCEPTED");
        assertThat(items.at("/0/postId").asLong()).isEqualTo(second);
    }

    @Test
    void chapterExcerptsFollowTheReadersCurrentSpoilerSetting() throws Exception {
        subscribe(viewer, "POSTS");
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        publish(author, "chapter", Map.of("novelId", novel, "chapterId", chapter, "text", "Chapter details"), 201);
        complete();

        assertThat(get(viewer, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(get(viewer, INBOX + "/alerts?after=0").toString()).doesNotContain("Chapter details");
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "NEVER"), 200);

        assertThat(get(viewer, INBOX).at("/items/0/excerpt").asString()).isEqualTo("Chapter details");
    }

    @Test
    void aReadablePostWithoutCaptionIsNotMistakenForAHiddenOne() throws Exception {
        subscribe(viewer, "POSTS");
        publish(author, "gif", Map.of("gifUrl", "https://static.klipy.com/a.gif",
                "gifPreviewUrl", "https://static.klipy.com/a.jpg"), 201);
        complete();

        assertThat(get(viewer, INBOX).at("/items/0/excerpt").asString("hidden")).isEmpty();
    }

    @Test
    void aReplyCanShowItsOwnWordsWithoutQuotingAMarkedPost() throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        long post = publish(author, "marked", Map.of("text", "Secret", "spoiler", true), 201).get("id").asLong();
        call(author, "POST", POSTS + "/" + post + "/replies?reveal=true", Map.of("body", "Read it twice"), 201);
        complete();

        var items = get(viewer, INBOX).get("items");
        assertThat(items).hasSize(2);
        assertThat(items.at("/0/excerpt").asString()).isEqualTo("Read it twice");
        assertThat(items.at("/1/excerpt").isNull()).isTrue();
        assertThat(get(viewer, INBOX).toString()).doesNotContain("Secret");
        assertThat(get(viewer, INBOX + "/alerts?after=0").toString()).doesNotContain("Secret");
    }

    @Test
    void aReviewNoticeFollowsTheLiveMarkOnItsCaptionEvenAfterSharing() throws Exception {
        subscribe(viewer, "REVIEWS");
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("rating", 4, "body", "Ending", "spoiler", true), 200)
                .get("id").asLong();
        complete();

        var receipt = get(viewer, INBOX).at("/items/0");
        String target = INBOX + "/" + receipt.get("id").asString();
        assertThat(receipt.get("reviewId").asLong()).isEqualTo(review);
        assertThat(receipt.get("excerpt").isNull()).isTrue();
        long post = publish(author, "review", Map.of("reviewId", review, "text", "My verdict"), 201).get("id").asLong();
        complete();

        assertThat(get(viewer, target).get("postId").asLong()).isEqualTo(post);
        assertThat(get(viewer, target).get("excerpt").isNull()).isTrue();
        assertThat(get(viewer, INBOX + "/alerts?after=0").toString()).doesNotContain("Ending", "My verdict");

        call(author, "PUT", reviews, Map.of("rating", 4, "body", "Ending", "spoiler", false), 200);
        assertThat(get(viewer, target).get("excerpt").asString()).isEqualTo("My verdict");
        jdbc.sql("UPDATE review SET moderator_spoiler = true WHERE id = ?").param(review).update();

        assertThat(get(viewer, target).get("excerpt").isNull()).isTrue();
        assertThat(get(viewer, INBOX).at("/items/0/seq")).isEqualTo(receipt.get("seq"));
        assertThat(get(viewer, INBOX + "/alerts?after=0")).hasSize(1);
        call(author, "DELETE", reviews + "/me", null, 204);

        assertThat(get(viewer, target).get("excerpt").isNull()).isTrue();
        assertThat(get(viewer, POSTS + "/" + post).get("spoiler").asBoolean()).isTrue();
    }

    @Test
    void readingTheChapterOpensOnlyTheUnmarkedReplyToAMarkedQuote() throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        subscribe(neighbor, "POSTS_AND_REPLIES");
        var rows = new MemberRows(jdbc);
        rows.library(viewer.id(), rows.edition(novel));
        rows.read(neighbor.id(), chapter(2));
        long quote = privateQuote(chapter);
        jdbc.sql("UPDATE passage_annotation SET is_spoiler = true WHERE id = ?").param(quote).update();
        long post = publish(author, "quote", Map.of("quoteId", quote, "text", "My caption"), 201).get("id").asLong();
        call(author, "POST", POSTS + "/" + post + "/replies", Map.of("body", "My reply"), 201);
        complete();

        var waiting = get(viewer, INBOX).get("items");
        assertThat(waiting).hasSize(2);
        assertThat(waiting.findValues("excerpt")).allMatch(JsonNode::isNull);
        var ahead = get(neighbor, INBOX).get("items");
        assertThat(ahead.at("/0/excerpt").asString()).isEqualTo("My reply");
        assertThat(ahead.at("/1/excerpt").isNull()).isTrue();

        rows.read(viewer.id(), chapter);
        var alerts = get(viewer, INBOX + "/alerts?after=0");
        assertThat(alerts.at("/0/excerpt").isNull()).isTrue();
        assertThat(alerts.at("/1/excerpt").asString()).isEqualTo("My reply");
        assertThat(alerts.toString()).doesNotContain("My caption", "Secret passage");
    }
}
