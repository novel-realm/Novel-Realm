package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

class SocialFeedControllerIntegrationTest extends SocialFeedControllerFixtureTest {

    private static final String MEMBER_REPORTS = "/api/admin/reports?kind=MEMBER";
    private static final String POST_REPORTS = "/api/admin/reports?kind=POST";

    @Test
    void aWithdrawnLikeCountsOnceEvenWithoutANotice() throws Exception {
        long post = publish(author, "self-like", Map.of("text", "Hello"), 201).get("id").asLong();
        String path = POSTS + "/" + post + "/reaction";
        call(author, "PUT", path, null, 200);
        call(author, "PUT", path, null, 200);

        call(author, "DELETE", path, null, 200);
        call(author, "DELETE", path, null, 200);

        assertThat(jdbc.sql("SELECT used FROM community_usage WHERE user_id = ? AND action = 'REACTION'")
                .param(author.id()).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void aLikeGroupSurvivesUntilTheLastReactionIsWithdrawn() throws Exception {
        long post = publish(author, "likes", Map.of("text", "Hello"), 201).get("id").asLong();
        String path = POSTS + "/" + post + "/reaction";
        call(viewer, "PUT", path, null, 200);
        call(neighbor, "PUT", path, null, 200);
        var notice = get(author, INBOX).at("/items/0");
        var active = INBOX + "/active?keys=" + notice.get("id").asString();

        assertThat(notice.get("eventCount").asInt()).isEqualTo(2);

        call(neighbor, "DELETE", path, null, 200);

        assertThat(get(author, active).size()).isOne();
        assertThat(get(author, INBOX).at("/items/0/eventCount").asInt()).isOne();

        call(viewer, "DELETE", path, null, 200);
        call(viewer, "DELETE", path, null, 200);

        assertThat(get(author, active).size()).isZero();
        assertThat(get(author, INBOX).get("unreadCount").asLong()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE post_id = ?")
                .param(post).query(Long.class).single()).isZero();
    }

    @Test
    void privateProfilesAndSharedShelvesAreProjectedForTheActualVisitor() throws Exception {
        long shared = shelf(author, "Shared");
        long secret = shelf(author, "Secret");
        long foreign = shelf(viewer, "Other");
        MemberRows rows = new MemberRows(jdbc);
        rows.file(author.id(), rows.library(author.id(), rows.edition(novel)), shared);

        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("MEMBERS");
        assertThat(get(viewer, author.profile()).get("sharedShelves").size()).isZero();
        call(author, "PATCH", PREFERENCES, Map.of("shareLibrary", true, "sharedShelfIds", List.of(shared)), 200);
        assertThat(get(viewer, author.profile()).get("sharedShelves").toString()).contains("Shared").doesNotContain("Secret");
        String shelves = "/api/members/" + author.id() + "/shelves/";
        assertThat(get(viewer, shelves + shared + "/novels").at("/items/0/id").asLong()).isEqualTo(novel);
        assertThat(get(viewer, shelves + shared + "/novels").at("/items/0/novelRef/address").asString())
                .isEqualTo("novel-" + novel);
        call(viewer, "GET", shelves + secret + "/novels", null, 404);
        long unlinked = jdbc.sql("""
                INSERT INTO member_novel (user_id, source, address, title, cover_url, favorite_at, seq)
                VALUES (?, 'romans', '/roman/unlinked', 'Not reported yet', 'https://romans.example/c.jpg', now(), 900)
                RETURNING id
                """).param(author.id()).query(Long.class).single();
        rows.file(author.id(), unlinked, shared);
        JsonNode page = get(viewer, shelves + shared + "/novels");
        assertThat(page.at("/items/0/entryId").asLong()).isEqualTo(unlinked);
        assertThat(page.at("/items/0/title").asString()).isEqualTo("Not reported yet");
        assertThat(page.at("/items/0/id").isNull()).isTrue();
        assertThat(page.at("/items/0/novelRef").isNull()).isTrue();
        assertThat(page.at("/items/0/source").asString() + page.at("/items/0/address").asString())
                .isEqualTo("romans/roman/unlinked");
        assertThat(page.at("/items/1/id").asLong()).isEqualTo(novel);
        assertThat(get(viewer, author.profile()).at("/sharedShelves/0/novelCount").asLong()).isEqualTo(2);
        assertThat(get(viewer, author.profile()).at("/sharedShelves/0/coverUrls/0").asString())
                .isEqualTo("https://romans.example/c.jpg");
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true, "sharedShelfIds", List.of(foreign)), 400);
        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("MEMBERS");

        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        JsonNode minimal = get(viewer, author.profile());
        assertThat(minimal.get("followerCount").isNull()).isTrue();
        assertThat(minimal.get("sections").size()).isZero();
        assertThat(minimal.at("/member/bio").isNull()).isTrue();
        assertThat(get(author, author.profile() + "?preview=true")).isEqualTo(minimal);
        call(viewer, "GET", shelves + shared + "/novels", null, 404);
        call(viewer, "GET", "/api/users/" + author.id(), null, 404);
        assertThat(get(author, author.profile()).get("sections").toString()).contains("NOTEBOOK");

        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "PUT", viewer.accept(), null, 204);
        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("FOLLOWERS");
        assertThat(get(viewer, author.profile()).get("sections").toString()).contains("LIBRARY").doesNotContain("NOTEBOOK");
    }

    @Test
    void concurrentFollowRetriesCreateOneRelationshipAndOneNotice() throws Exception {
        Callable<JsonNode> follow = () -> call(viewer, "PUT", author.follow(), null, 200);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(follow, follow));
            assertThat(results.getFirst().get()).isEqualTo(results.getLast().get());
        }

        assertThat(get(viewer, author.profile()).get("followerCount").asLong()).isEqualTo(1);
        assertThat(get(viewer, viewer.profile()).get("followingCount").asLong()).isEqualTo(1);
        JsonNode inbox = get(author, INBOX);
        assertThat(inbox.get("unreadCount").asLong()).isEqualTo(1);
        assertThat(inbox.at("/items/0/kind").asString()).isEqualTo("NEW_FOLLOWER");
        assertThat(get(author, "/api/notifications").get("content").size()).isZero();
        call(viewer, "DELETE", author.follow(), null, 204);
        call(viewer, "DELETE", author.follow(), null, 204);

        assertThat(get(author, author.profile()).get("followerCount").asLong()).isZero();
        assertThat(get(author, INBOX).get("unreadCount").asLong()).isZero();
    }

    @Test
    void aCanceledOrRefusedRequestCannotBeAcceptedAndAnAcceptedRequestCountsOnce() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", author.follow(), null, 200);
        assertThat(get(author, INBOX).at("/items/0/kind").asString()).isEqualTo("FOLLOW_REQUEST");
        assertThat(get(author, author.profile()).get("followerCount").asLong()).isZero();
        call(viewer, "DELETE", author.follow(), null, 204);
        call(author, "PUT", viewer.accept(), null, 404);
        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "DELETE", "/api/me/follow-requests/" + viewer.id(), null, 204);
        call(author, "PUT", viewer.accept(), null, 404);
        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "PUT", viewer.accept(), null, 204);
        call(author, "PUT", viewer.accept(), null, 204);

        assertThat(get(author, author.profile()).get("followerCount").asLong()).isEqualTo(1);
        assertThat(get(author, "/api/me/follow-requests").get("items").size()).isZero();
        assertThat(get(viewer, INBOX).at("/items/0/kind").asString()).isEqualTo("FOLLOW_REQUEST_ACCEPTED");
        assertThat(get(viewer, INBOX).get("unreadCount").asLong()).isEqualTo(1);
    }

    @Test
    void inboxCombinesLegacyAndSocialEventsBeforeCountingFilteringAndPaging() throws Exception {
        jdbc.sql("""
                INSERT INTO notification(user_id, actor_id, type, novel_id, chapter_id, excerpt, created_at, updated_at)
                VALUES (?, ?, 'MENTION', ?, ?, 'Hidden excerpt', now(), now())
                """).params(author.id(), neighbor.id(), novel, chapter).update();
        call(author, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        call(viewer, "PUT", author.follow(), null, 200);

        JsonNode first = get(author, INBOX + "?limit=1");
        assertThat(first.get("unreadCount").asLong()).isEqualTo(2);
        assertThat(first.at("/items/0/kind").asString()).isEqualTo("NEW_FOLLOWER");
        JsonNode second = get(author, INBOX + "?limit=1&cursor=" + first.get("nextCursor").asString());
        assertThat(second.at("/items/0/kind").asString()).isEqualTo("MENTION");
        assertThat(second.at("/items/0/excerpt").isNull()).isTrue();
        assertThat(second.get("nextCursor").isNull()).isTrue();

        String oldId = second.at("/items/0/id").asString();
        call(author, "PUT", INBOX + "/" + oldId + "/read", null, 204);
        assertThat(get(author, INBOX + "?unreadOnly=true").get("items").size()).isEqualTo(1);
        assertThat(get(author, "/api/notifications").at("/content/0/read").asBoolean()).isTrue();
        call(author, "PUT", "/api/me/blocks/" + neighbor.id(), null, 204);
        assertThat(get(author, "/api/notifications").get("content").size()).isZero();
        call(author, "PUT", INBOX + "/read-all", null, 204);
        assertThat(get(author, INBOX).get("unreadCount").asLong()).isZero();
    }

    @Test
    void restrictionsFilterBeforeListsCountersSearchAndMentionDelivery() throws Exception {
        call(viewer, "PUT", author.follow(), null, 200);
        call(neighbor, "PUT", author.follow(), null, 200);
        call(viewer, "PUT", "/api/me/blocks/" + neighbor.id(), null, 204);
        JsonNode page = get(viewer, "/api/members/" + author.id() + "/followers?limit=1");
        assertThat(page.at("/items/0/id").asLong()).isEqualTo(viewer.id());
        assertThat(page.get("nextCursor").isNull()).isTrue();
        assertThat(get(viewer, author.profile()).get("followerCount").asLong()).isEqualTo(1);
        assertThat(get(author, author.profile()).get("followerCount").asLong()).isEqualTo(2);

        call(viewer, "PUT", neighbor.follow(), null, 404);
        call(neighbor, "GET", viewer.profile(), null, 404);
        call(neighbor, "GET", "/api/users/" + viewer.id(), null, 404);
        assertThat(get(viewer, "/api/users/search?q=" + neighbor.pseudo()).size()).isZero();
        assertThat(get(viewer, "/api/members/search?q=" + neighbor.pseudo()).get("items").size()).isZero();
        call(author, "PUT", "/api/me/mutes/" + viewer.id(), null, 204);
        JsonNode comment = call(viewer, "POST", "/api/chapters/" + chapter + "/comments",
                Map.of("body", "@" + author.pseudo(), "mentionedUserIds", List.of(author.id())), 201);
        assertThat(comment.at("/mentions/0/userId").asLong()).isEqualTo(author.id());
        assertThat(get(author, INBOX).get("items").toString()).doesNotContain(viewer.pseudo());

        call(viewer, "POST", "/api/members/" + author.id() + "/reports", Map.of("reason", "Unwanted contact"), 204);
        assertThat(get(viewer, author.profile()).get("sections").toString()).contains("ACTIVITY");
        assertThat(get(viewer, "/api/users/search?q=" + author.pseudo()).size()).isOne();
        assertThat(get(viewer, author.profile()).get("reported").asBoolean()).isTrue();
        assertThat(get(viewer, author.profile()).get("muted").asBoolean()).isFalse();
    }

    @Test
    void aMemberReportCanBeRetriedWithoutConfirmingDifferentEvidence() throws Exception {
        String reports = "/api/members/" + author.id() + "/reports";
        Map<String, String> reason = Map.of("reason", "Unwanted contact");
        call(viewer, "POST", reports, reason, 204);
        call(viewer, "POST", reports, reason, 204);

        JsonNode conflict = call(viewer, "POST", reports, Map.of("reason", "Other evidence"), 409);

        assertThat(conflict.get("code").asString()).isEqualTo("ALREADY_REPORTED");
        call(viewer, "POST", reports, Map.of("reasonCode", "SPAM", "reason", "Unwanted contact"), 409);
        call(viewer, "POST", reports, reason, 204);
    }

    @Test
    void theProfileOffersTheReportAgainOnceThePreviousOneIsReviewed() throws Exception {
        var moderator = new Member(0, "safety@example.test", "Moderator");
        String reports = "/api/members/" + author.id() + "/reports";
        call(viewer, "POST", reports, Map.of("reasonCode", "SPAM"), 204);
        assertThat(get(viewer, author.profile()).get("actions").toString()).doesNotContain("REPORT");

        long first = get(moderator, MEMBER_REPORTS).at("/items/0/id").asLong();
        call(moderator, "PUT", "/api/admin/reports/" + first + "/reviewed", null, 204);

        JsonNode profile = get(viewer, author.profile());
        assertThat(profile.get("reported").asBoolean()).isFalse();
        assertThat(profile.get("actions").toString()).contains("REPORT");
        call(viewer, "POST", reports, Map.of("reasonCode", "HARASSMENT"), 204);
        assertThat(get(moderator, MEMBER_REPORTS).at("/items/0/counts").asString()).isEqualTo("{\"HARASSMENT\": 1}");
    }

    @Test
    void aBlockerCanStillReportTheMemberOnce() throws Exception {
        call(viewer, "PUT", "/api/me/blocks/" + author.id(), null, 204);
        assertThat(get(viewer, author.profile()).get("actions").toString()).isEqualTo("[\"REPORT\"]");

        call(viewer, "POST", "/api/members/" + author.id() + "/reports", Map.of("reasonCode", "HARASSMENT"), 204);

        JsonNode profile = get(viewer, author.profile());
        assertThat(profile.get("reported").asBoolean()).isTrue();
        assertThat(profile.get("actions").size()).isZero();
    }

    @Test
    void aBlockHidesReviewsInBothDirectionsBeforePagingAndKeepsThePublicRating() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        String restriction = "/api/me/blocks/" + author.id();
        call(neighbor, "PUT", reviews, Map.of("body", "First review", "rating", 4), 200);
        call(author, "PUT", reviews, Map.of("body", "Second review", "rating", 2), 200);
        call(viewer, "PUT", restriction, null, 204);

        JsonNode page = get(viewer, reviews + "?size=1");
        assertThat(page.at("/content/0/userId").asLong()).isEqualTo(neighbor.id());
        assertThat(page.get("totalElements").asLong()).isOne();
        assertThat(page.get("totalPages").asInt()).isOne();
        assertThat(get(viewer, reviews + "/summary").get("average").asDouble()).isEqualTo(3.0);

        call(viewer, "PUT", reviews, Map.of("body", "Third review", "rating", 5), 200);
        assertThat(get(author, reviews).get("content").toString()).doesNotContain("Third review");
        assertThat(get(viewer, reviews + "/me").get("body").asString()).isEqualTo("Third review");
        assertThat(get(neighbor, reviews).get("totalElements").asLong()).isEqualTo(3);

        call(viewer, "DELETE", restriction, null, 204);
        assertThat(get(viewer, reviews).get("totalElements").asLong()).isEqualTo(3);
    }

    @Test
    void onlyModeratorsCanReadAndAcknowledgeAReport() throws Exception {
        var moderator = new Member(0, "safety@example.test", "Moderator");
        long post = publish(author, "reviewed", recap("Published text"), 201).get("id").asLong();
        call(viewer, "POST", POSTS + "/" + post + "/reports", Map.of("reason", "Unwanted contact"), 204);
        call(viewer, "POST", POSTS + "/" + post + "/reports", Map.of("reason", "Repeated submission"), 204);
        call(viewer, "GET", POST_REPORTS, null, 403);
        JsonNode queue = get(moderator, POST_REPORTS).get("items");
        assertThat(queue.size()).isEqualTo(1);
        assertThat(queue.at("/0/targetId").asLong()).isEqualTo(post);
        String reported = "/api/admin/reports/" + queue.at("/0/id").asLong();
        assertThat(get(moderator, reported + "/submissions").at("/items/0/reason").asString()).isEqualTo("Unwanted contact");
        call(moderator, "PUT", reported + "/reviewed", null, 204);

        assertThat(get(moderator, POST_REPORTS).get("items").size()).isZero();
        call(viewer, "GET", POSTS + "/" + post, null, 404);
        assertThat(get(neighbor, POSTS + "/" + post).at("/content/text").asString()).isEqualTo("Published text");
    }

    @Test
    void aReplyIsRemovedByItsAuthorThePostAuthorOrAModeratorWhoAloneSettlesItsReports() throws Exception {
        Member moderator = member("Moderator" + UUID.randomUUID().toString().substring(0, 8), "safety@example.test");
        long post = publish(author, "replied", recap("Published text"), 201).get("id").asLong();
        String replies = POSTS + "/" + post + "/replies";
        long own = call(viewer, "POST", replies, Map.of("body", "Mine"), 201).get("id").asLong();
        long rude = call(neighbor, "POST", replies, Map.of("body", "Rude"), 201).get("id").asLong();
        long spam = call(neighbor, "POST", replies, Map.of("body", "Spam"), 201).get("id").asLong();

        assertThat(get(viewer, replies).findValues("removable").toString()).isEqualTo("[false, false, true]");
        assertThat(get(author, replies).findValues("removable").toString()).isEqualTo("[true, true, true]");
        call(neighbor, "DELETE", replies + "/" + own, null, 404);
        call(viewer, "POST", replies + "/" + rude + "/reports", Map.of("reasonCode", "HARASSMENT"), 204);
        call(viewer, "POST", replies + "/" + rude + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(viewer, "POST", replies + "/" + own + "/reports", Map.of("reasonCode", "SPAM"), 400);
        JsonNode queue = get(moderator, "/api/admin/reports?kind=REPLY").get("items");
        assertThat(queue.size()).isEqualTo(1);
        assertThat(queue.at("/0/targetId").asLong()).isEqualTo(rude);
        JsonNode reported = get(moderator, "/api/admin/reports/" + queue.at("/0/id").asLong() + "/submissions");
        assertThat(reported.at("/items/0/snapshot").asString()).contains("\"post_id\": " + post);

        call(viewer, "POST", replies + "/" + spam + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(author, "POST", replies + "/" + own + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(author, "DELETE", replies + "/" + rude, null, 204);
        call(viewer, "DELETE", replies + "/" + own, null, 204);
        call(moderator, "DELETE", replies + "/" + spam, null, 204);
        call(viewer, "DELETE", replies + "/" + own, null, 404);
        assertThat(get(author, replies).get("items").size()).isZero();
        assertThat(get(moderator, "/api/admin/reports?kind=REPLY").findValues("targetId").toString())
                .isEqualTo("[" + own + ", " + rude + "]");
        assertThat(get(moderator, "/api/admin/reports?kind=REPLY&reviewed=true").findValues("targetId").toString())
                .isEqualTo("[" + spam + "]");
    }

    @Test
    void aReaderThePostAuthorBlockedCannotReportTheRepliesUnderThePost() throws Exception {
        long post = publish(author, "shut", recap("Published text"), 201).get("id").asLong();
        String replies = POSTS + "/" + post + "/replies";
        long reply = call(neighbor, "POST", replies, Map.of("body", "Open reply"), 201).get("id").asLong();

        call(author, "PUT", "/api/me/blocks/" + viewer.id(), null, 204);

        call(viewer, "GET", replies, null, 404);
        call(viewer, "POST", replies + "/" + reply + "/reports", Map.of("reasonCode", "SPAM"), 404);
        assertThat(jdbc.sql("SELECT count(*) FROM social_report WHERE reply_id = ?").param(reply)
                .query(Long.class).single()).isZero();
    }

    @Test
    void aReplyTheReaderReportedLeavesTheirRepliesAndTheirCountOnly() throws Exception {
        long post = publish(author, "reported-reply", recap("Published text"), 201).get("id").asLong();
        String replies = POSTS + "/" + post + "/replies";
        long reply = call(neighbor, "POST", replies, Map.of("body", "Reported"), 201).get("id").asLong();

        call(viewer, "POST", replies + "/" + reply + "/reports", Map.of("reasonCode", "SPAM"), 204);

        assertThat(get(viewer, replies).get("items").size()).isZero();
        assertThat(get(viewer, POSTS + "/" + post).get("replyCount").asLong()).isZero();
        assertThat(get(author, replies).at("/items/0/id").asLong()).isEqualTo(reply);
        assertThat(get(author, POSTS + "/" + post).get("replyCount").asLong()).isEqualTo(1);
    }

    @Test
    void theBlockerListsTheMembersTheyBlockedSeesTheirIdentityAloneAndUnblocksThem() throws Exception {
        call(viewer, "PUT", "/api/me/blocks/" + neighbor.id(), null, 204);
        call(viewer, "PUT", "/api/me/blocks/" + author.id(), null, 204);

        JsonNode blocked = get(viewer, "/api/me/blocks");
        assertThat(blocked.findValues("id").toString()).isEqualTo("[%d, %d]".formatted(author.id(), neighbor.id()));
        assertThat(get(viewer, "/api/me/blocks?limit=1").get("nextCursor").asString()).isEqualTo("1");
        assertThat(get(neighbor, "/api/me/blocks").get("items").size()).isZero();
        JsonNode profile = get(viewer, neighbor.profile());
        assertThat(profile.get("blocked").asBoolean()).isTrue();
        assertThat(profile.get("actions").toString()).isEqualTo("[\"REPORT\"]");
        assertThat(profile.at("/member/pseudo").asString()).isEqualTo(neighbor.pseudo());
        assertThat(profile.at("/member/bio").isNull()).isTrue();
        assertThat(profile.get("followerCount").isNull()).isTrue();
        call(neighbor, "GET", viewer.profile(), null, 404);

        call(viewer, "DELETE", "/api/me/blocks/" + neighbor.id(), null, 204);
        assertThat(get(viewer, neighbor.profile()).get("blocked").asBoolean()).isFalse();
        assertThat(get(neighbor, viewer.profile()).get("blocked").asBoolean()).isFalse();
        assertThat(get(viewer, "/api/me/blocks").findValues("id").toString()).isEqualTo("[%d]".formatted(author.id()));
    }

    @Test
    void feedUsesTheFullKeyAndFiltersAudienceBeforeTakingTheNextPage() throws Exception {
        call(viewer, "PUT", author.follow(), null, 200);
        long first = publish(author, "first", recap("first"), 201).get("id").asLong();
        long second = publish(author, "second", recap("second"), 201).get("id").asLong();
        long hidden = publish(neighbor, "private", recap("secret"), 201).get("id").asLong();
        jdbc.sql("UPDATE social_post SET published_at = '2026-01-01T10:00:00Z' WHERE id IN (?, ?, ?)").params(first, second, hidden).update();
        call(neighbor, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);

        JsonNode page = get(viewer, COMMUNITY + "&limit=1");
        assertThat(page.at("/items/0/id").asLong()).isEqualTo(second);
        assertThat(get(viewer, "/api/social/feed?scope=COMMUNITY&limit=1")).isEqualTo(page);
        publish(author, "newer", recap("newer"), 201);
        call(author, "DELETE", POSTS + "/" + second, null, 204);
        JsonNode next = get(viewer, COMMUNITY + "&limit=1&cursor=" + page.get("nextCursor").asString());
        assertThat(next.at("/items/0/id").asLong()).isEqualTo(first);
        assertThat(next.get("nextCursor").isNull()).isTrue();
        call(viewer, "GET", COMMUNITY + "&cursor=broken", null, 400);
        call(viewer, "DELETE", author.follow(), null, 204);
        assertThat(get(viewer, "/api/social/feed?scope=following").get("items").size()).isZero();
        call(viewer, "POST", POSTS + "/" + hidden + "/reveal", null, 404);
        call(viewer, "POST", POSTS + "/" + first + "/reports", Map.of("reason", "Unwanted post"), 204);
        call(viewer, "GET", POSTS + "/" + first, null, 404);
        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("MEMBERS");
    }

    @Test
    void aWrittenReviewIsOpenOnTheNovelProfileAndFeedInEveryMode() throws Exception {
        String path = publishReview("The ending");
        String reviews = "/api/novels/" + novel + "/reviews";
        String profile = "/api/members/" + author.id() + "/posts?kind=REVIEW";
        new MemberRows(jdbc).read(viewer.id(), chapter);
        chapter(2);

        for (String mode : List.of("ALWAYS", "READING", "NEVER")) {
            call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", mode), 200);
            assertThat(get(viewer, reviews + "/summary").get("reviewTextVisible").asBoolean()).isTrue();
            assertThat(get(viewer, reviews).at("/content/0/body").asString()).isEqualTo("The ending");
            assertThat(get(viewer, path).at("/content/reviewText").asString()).isEqualTo("The ending");
            assertThat(get(viewer, profile).at("/items/0/content/reviewText").asString()).isEqualTo("The ending");
            assertThat(get(viewer, COMMUNITY).at("/items/0/content/reviewText").asString()).isEqualTo("The ending");
        }
    }

    @Test
    void aChapterLinkedReviewKeepsItsStarsAndOneRevealOpensBothProtections() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        var body = Map.of("body", "The ending", "rating", 4, "spoiler", true);
        long review = call(author, "PUT", reviews, body, 200).get("id").asLong();
        var draft = Map.of("reviewId", review, "chapterId", chapter, "text", "Secret caption");
        String path = POSTS + "/" + publish(author, "review", draft, 201).get("id").asLong();
        MemberRows rows = new MemberRows(jdbc);
        rows.library(viewer.id(), rows.edition(novel));

        var hidden = get(viewer, path);
        assertThat(hidden.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(hidden.get("spoiler").asBoolean()).isTrue();
        assertThat(hidden.at("/veil/reviewId").asLong()).isEqualTo(review);
        assertThat(hidden.at("/veil/rating").asInt()).isEqualTo(4);
        assertThat(hidden.get("content").isNull()).isTrue();
        assertThat(hidden.at("/book/chapterTitle").isNull()).isTrue();
        assertThat(hidden.at("/book/chapterNumber").asInt()).isOne();
        assertThat(hidden.at("/author/id").asLong()).isEqualTo(author.id());
        call(viewer, "GET", path + "/replies", null, 403);

        var open = call(viewer, "POST", path + "/reveal", null, 200);
        assertThat(open.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(open.at("/content/reviewText").asString()).isEqualTo("The ending");
        assertThat(open.at("/content/text").asString()).isEqualTo("Secret caption");
        assertThat(open.at("/book/chapterTitle").asString()).isEqualTo("Title");
        assertThat(get(viewer, path)).isEqualTo(hidden);
    }

    @Test
    void aReviewMarkFollowsAnEditButAnInstalledEditorDoesNotClearIt() throws Exception {
        String path = publishReview("The ending");
        String reviews = "/api/novels/" + novel + "/reviews";
        var marked = call(author, "PUT", reviews, Map.of("rating", 5, "body", "The ending", "spoiler", true), 200);
        assertThat(marked.get("spoiler").asBoolean()).isTrue();

        call(author, "PUT", reviews, Map.of("rating", 4, "body", "Revised"), 200);
        assertThat(get(author, reviews + "/me").get("spoiler").asBoolean()).isTrue();
        assertThat(get(viewer, reviews).at("/content/0/spoiler").asBoolean()).isTrue();
        assertThat(get(viewer, COMMUNITY).at("/items/0/spoiler").asBoolean()).isTrue();
        assertThat(get(viewer, path).at("/content/reviewText").asString()).isEqualTo("Revised");
        assertThat(get(viewer, path).at("/content/rating").asInt()).isEqualTo(4);

        call(author, "PUT", reviews, Map.of("rating", 4, "body", "Revised", "spoiler", false), 200);
        assertThat(get(viewer, path).get("spoiler").asBoolean()).isFalse();
    }

    @Test
    void withdrawingAMarkedReviewKeepsTheMarkOnTheCaptionAndLeavesRepliesIndependent() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        var body = Map.of("body", "The ending", "rating", 4, "spoiler", true);
        long review = call(author, "PUT", reviews, body, 200).get("id").asLong();
        var draft = Map.of("reviewId", review, "text", "Secret caption");
        String path = POSTS + "/" + publish(author, "review", draft, 201).get("id").asLong();
        call(viewer, "POST", path + "/replies", Map.of("body", "Reply"), 201);

        call(author, "DELETE", reviews + "/me", null, 204);
        assertThat(get(neighbor, path).at("/content/text").asString()).isEqualTo("Secret caption");
        assertThat(get(neighbor, path).get("spoiler").asBoolean()).isTrue();
        assertThat(get(neighbor, path).get("spoilerHidden").asBoolean()).isFalse();

        call(author, "DELETE", path, null, 204);
        assertThat(get(neighbor, path + "/replies").at("/items/0/body").asString()).isEqualTo("Reply");
    }

    @Test
    void withdrawingAReviewPostKeepsItsDiscussionOpen() throws Exception {
        String path = publishReview("The ending");
        call(viewer, "POST", path + "/replies", Map.of("body", "Reply"), 201);
        call(author, "DELETE", path, null, 204);

        assertThat(get(neighbor, path).get("spoilerHidden").asBoolean()).isFalse();
        assertThat(get(neighbor, path + "/replies").at("/items/0/body").asString()).isEqualTo("Reply");
    }

    @Test
    void aRatingAndItsLaterReviewAreBothVisible() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("rating", 4), 200).get("id").asLong();
        long post = publish(author, "rating", Map.of("reviewId", review), 201).get("id").asLong();
        String path = POSTS + "/" + post;

        assertThat(get(viewer, path).at("/content/rating").asInt()).isEqualTo(4);
        call(author, "PUT", reviews, Map.of("body", "The ending", "rating", 4), 200);
        assertThat(get(viewer, path).at("/content/reviewText").asString()).isEqualTo("The ending");
    }

    @Test
    void quotesHideTheirTextAnchorAndRepliesUntilTheChapterOrALaterOneIsReadOrRevealed() throws Exception {
        long secret = chapter(12);
        long quote = privateQuote(secret);
        assertThat(get(viewer, COMMUNITY).get("items").size()).isZero();
        var draft = Map.of("quoteId", quote, "text", "Caption");
        publish(viewer, "stolen", draft, 404);
        JsonNode post = publish(author, "quote", draft, 201);
        assertThat(publish(author, "quote", draft, 201).get("id")).isEqualTo(post.get("id"));
        publish(author, "quote", recap("changed"), 409);
        String path = POSTS + "/" + post.get("id").asLong();
        call(viewer, "DELETE", path, null, 204);
        call(author, "POST", path + "/replies", Map.of("body", "Revealing reply"), 201);
        new MemberRows(jdbc).read(viewer.id(), chapter);

        JsonNode masked = get(viewer, path);
        assertThat(masked.get("content").isNull()).isTrue();
        assertThat(masked.at("/book/chapterNumber").asInt()).isEqualTo(12);
        assertThat(masked.at("/veil/shape").asString()).isEqualTo("QUOTE");
        assertThat(masked.toString()).doesNotContain("Secret passage", "Caption", "Revealing reply");
        call(viewer, "GET", path + "/anchor", null, 403);
        call(viewer, "GET", path + "/replies", null, 403);
        assertThat(call(viewer, "POST", path + "/reveal", null, 200).at("/content/quotedText").asString()).isEqualTo("Secret passage");
        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isTrue();
        new MemberRows(jdbc).read(viewer.id(), chapter(20));
        assertThat(get(viewer, path).at("/content/text").asString()).isEqualTo("Caption");
        assertThat(get(viewer, path + "/replies").at("/items/0/body").asString()).isEqualTo("Revealing reply");
        call(viewer, "PUT", path + "/reaction", null, 200);
        assertThat(call(viewer, "PUT", path + "/reaction", null, 200).get("reactionCount").asLong()).isEqualTo(1);
        publish(author, "again", draft, 409);
        call(author, "DELETE", path, null, 204);
        publish(author, "quote", draft, 410);
        assertThat(jdbc.sql("SELECT is_private FROM passage_annotation WHERE id = ?").param(quote).query(Boolean.class).single()).isTrue();
    }

    @Test
    void aQuotePostCarriesTheCardOfItsAuthorOnlyOnceItIsOpen() throws Exception {
        long quote = privateQuote(chapter(12));
        saveDesign(quote);
        String path = POSTS + "/" + publish(author, "card", Map.of("quoteId", quote), 201).get("id").asLong();

        JsonNode own = get(author, path);
        assertThat(own.at("/content/card/design/look/template").asString()).isEqualTo("LUEUR");
        assertThat(own.at("/book/author").asString()).isEqualTo("Writer");
        assertThat(own.at("/book/chapterTitle").asString()).isEqualTo("Title");
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        JsonNode veiled = get(viewer, path);
        assertThat(veiled.get("content").isNull()).isTrue();
        assertThat(veiled.at("/book/chapterTitle").isNull()).isTrue();
        assertThat(veiled.toString()).doesNotContain("LUEUR");
        assertThat(call(viewer, "POST", path + "/reveal", null, 200).at("/content/card/design/ratio").asString())
                .isEqualTo("SQUARE");
    }

    @Test
    void aNovelNotStartedShowsMarkedQuotesWithTheirMark() throws Exception {
        long quote = privateQuote(chapter(12));
        String path = POSTS + "/" + publish(author, "quote", Map.of("quoteId", quote), 201).get("id").asLong();
        String mark = "/api/quotes/" + quote + "/spoiler";

        assertThat(get(viewer, path).at("/content/quotedText").asString()).isEqualTo("Secret passage");
        assertThat(get(viewer, path).get("spoiler").asBoolean()).isFalse();
        call(viewer, "PUT", mark, null, 404);
        call(author, "PUT", mark, null, 204);

        JsonNode marked = get(viewer, path);
        assertThat(marked.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(marked.get("spoiler").asBoolean()).isTrue();
        assertThat(marked.at("/content/quotedText").asString()).isEqualTo("Secret passage");
        assertThat(get(viewer, path + "/anchor").at("/chapterRef/title").asString()).isEmpty();
        assertThat(get(viewer, path + "/anchor?reveal=true").at("/chapterRef/title").asString()).isEqualTo("Title");
        assertThat(get(author, path + "/anchor").at("/chapterRef/title").asString()).isEqualTo("Title");
        assertThat(get(author, path).get("spoilerHidden").asBoolean()).isFalse();
        assertThat(get(author, "/api/me/quotes").at("/content/0/spoiler").asBoolean()).isTrue();
        assertThat(call(viewer, "POST", path + "/reveal", null, 200).at("/content/quotedText").asString()).isEqualTo("Secret passage");
        new MemberRows(jdbc).read(viewer.id(), chapter(13));
        JsonNode read = get(viewer, path);
        assertThat(read.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(read.get("spoiler").asBoolean()).isTrue();
        call(author, "DELETE", mark, null, 204);
        assertThat(get(viewer, path).get("spoiler").asBoolean()).isFalse();
    }

    @Test
    void theSettingOfTheViewerDecidesHowFarTheGateGoes() throws Exception {
        long quote = privateQuote(chapter(12));
        String path = POSTS + "/" + publish(author, "quote", Map.of("quoteId", quote), 201).get("id").asLong();
        assertThat(get(viewer, PREFERENCES).get("spoilers").asString()).isEqualTo("READING");

        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isTrue();
        assertThat(get(viewer, PREFERENCES).get("spoilers").asString()).isEqualTo("ALWAYS");
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "NEVER"), 200);
        new MemberRows(jdbc).read(viewer.id(), chapter);
        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isFalse();
        call(author, "PUT", "/api/quotes/" + quote + "/spoiler", null, 204);
        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isFalse();
        assertThat(get(viewer, path).get("spoiler").asBoolean()).isTrue();
        call(author, "DELETE", "/api/quotes/" + quote + "/spoiler", null, 204);
        call(viewer, "PATCH", PREFERENCES, Map.of("showStats", true), 200);
        assertThat(get(viewer, PREFERENCES).get("spoilers").asString()).isEqualTo("NEVER");
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "READING"), 200);
        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isTrue();
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "SOMETIMES"), 400);
    }

    @Test
    void aProfileThatTurnsPublicAcceptsItsPendingFollowRequests() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(author, "PUT", "/api/me/mutes/" + viewer.id(), null, 204);
        assertThat(call(viewer, "PUT", author.follow(), null, 200).get("relation").asString()).isEqualTo("REQUESTED");
        call(neighbor, "PUT", author.follow(), null, 200);
        assertThat(get(author, "/api/me/follow-requests").get("items").size()).isEqualTo(2);

        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", false), 200);

        assertThat(get(author, author.profile()).get("followerCount").asLong()).isEqualTo(2);
        assertThat(get(author, "/api/me/follow-requests").get("items").size()).isZero();
        assertThat(get(author, INBOX).get("unreadCount").asLong()).isZero();
        assertThat(get(viewer, INBOX).at("/items/0/kind").asString()).isEqualTo("FOLLOW_REQUEST_ACCEPTED");
        assertThat(get(neighbor, INBOX).at("/items/0/kind").asString()).isEqualTo("FOLLOW_REQUEST_ACCEPTED");
        assertThat(get(viewer, author.profile()).at("/member/relation").asString()).isEqualTo("FOLLOWING");
    }

    @Test
    void aDeclaredSpoilerIsHeldBackUntilItsChapterIsReadThenComesOpenButMarked() throws Exception {
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        String words = "The lighthouse was the key";
        JsonNode own = publish(author, "declared", Map.of("novelId", novel, "chapterId", chapter, "text", words,
                "spoiler", true), 201);
        String path = POSTS + "/" + own.get("id").asLong();
        String plain = POSTS + "/" + publish(author, "plain", Map.of("novelId", novel, "chapterId", chapter, "text",
                "Fine"), 201).get("id").asLong();

        JsonNode veiled = get(viewer, path);
        assertThat(own.get("spoiler").asBoolean()).isTrue();
        assertThat(get(author, path).at("/content/text").asString()).isEqualTo(words);
        assertThat(veiled.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(veiled.toString()).doesNotContain("lighthouse");
        assertThat(get(viewer, plain).get("spoiler").asBoolean()).isFalse();
        assertThat(call(viewer, "POST", path + "/reveal", null, 200).at("/content/text").asString()).isEqualTo(words);
        new MemberRows(jdbc).read(viewer.id(), chapter);
        JsonNode read = get(viewer, path);
        assertThat(read.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(read.get("spoiler").asBoolean()).isTrue();
    }

    @Test
    void aPostLocatesTheEditionOfItsChapterAlwaysAndTheChapterOnlyOnceOpen() throws Exception {
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        jdbc.sql("UPDATE chapters SET address = '/chapter/1', source_number = 1.5 WHERE id = ?").param(chapter).update();
        String path = POSTS + "/" + publish(author, "located", Map.of("novelId", novel, "chapterId", chapter, "text",
                "The twist", "spoiler", true), 201).get("id").asLong();

        JsonNode veiled = get(viewer, path);
        JsonNode open = get(author, path);

        assertThat(veiled.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(veiled.at("/book/novelRef/novelId").asLong()).isEqualTo(novel);
        assertThat(veiled.at("/book/novelRef/address").asString()).isEqualTo("novel-" + novel);
        assertThat(veiled.at("/book/chapterRef").isNull()).isTrue();
        assertThat(veiled.at("/book/chapterSourceNumber").asDouble()).isEqualTo(1.5);
        assertThat(open.at("/book/novelRef")).isEqualTo(veiled.at("/book/novelRef"));
        assertThat(open.at("/book/chapterRef/address").asString()).isEqualTo("/chapter/1");
        assertThat(open.at("/book/chapterRef/title").asString()).isEqualTo("Title");
    }

    @Test
    void aVeiledPostSaysItsChapterHasNoNumberWithoutGivingItsTitle() throws Exception {
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        jdbc.sql("UPDATE chapters SET address = '/interlude', title = 'The gulls', source_number = NULL WHERE id = ?")
                .param(chapter).update();
        long numbered = chapter(2);
        jdbc.sql("UPDATE chapters SET source_number = 2 WHERE id = ?").param(numbered).update();
        String path = POSTS + "/" + publish(author, "unnumbered", Map.of("novelId", novel, "chapterId", chapter,
                "text", "The twist", "spoiler", true), 201).get("id").asLong();
        String other = POSTS + "/" + publish(author, "numbered", Map.of("novelId", novel, "chapterId", numbered,
                "text", "The end", "spoiler", true), 201).get("id").asLong();

        JsonNode veiled = get(viewer, path);

        assertThat(veiled.get("spoilerHidden").asBoolean()).isTrue();
        assertThat(veiled.at("/book/chapterUnnumbered").asBoolean()).isTrue();
        assertThat(veiled.toString()).doesNotContain("gulls");
        assertThat(get(author, path).at("/book/chapterTitle").asString()).isEqualTo("The gulls");
        assertThat(get(viewer, other).at("/book/chapterUnnumbered").asBoolean()).isFalse();
    }

    @Test
    void aDeclaredSpoilerWithoutABookComesMarkedAndAQuotePostTakesTheMarkOfItsQuote() throws Exception {
        long quote = privateQuote(chapter(12));
        jdbc.sql("UPDATE passage_annotation SET is_spoiler = true WHERE id = ?").param(quote).update();
        String bare = POSTS + "/" + publish(author, "bare", Map.of("text", "Nobody survives", "spoiler", true), 201)
                .get("id").asLong();
        String quoted = POSTS + "/" + publish(author, "quoted", Map.of("quoteId", quote), 201).get("id").asLong();

        assertThat(get(viewer, bare).get("spoilerHidden").asBoolean()).isFalse();
        assertThat(get(viewer, bare).get("spoiler").asBoolean()).isTrue();
        assertThat(get(viewer, quoted).get("spoilerHidden").asBoolean()).isFalse();
        assertThat(get(viewer, quoted).get("spoiler").asBoolean()).isTrue();
        assertThat(get(author, quoted).at("/content/quotedText").asString()).isEqualTo("Secret passage");
    }

    @Test
    void withdrawingAPostRemovesItsContentsButTheLastReplyControlsTheLifeOfTheThread() throws Exception {
        var original = Map.of("novelId", novel, "text", "Withdraw this", "spoiler", true);
        long post = publish(author, "withdraw", original, 201).get("id").asLong();
        String path = POSTS + "/" + post;
        String replies = path + "/replies";
        long first = call(viewer, "POST", replies, Map.of("body", "Keep this"), 201).get("id").asLong();
        call(viewer, "PUT", path + "/reaction", null, 200);
        call(author, "DELETE", path, null, 204);
        call(author, "DELETE", path, null, 204);

        JsonNode marker = get(viewer, path);
        assertThat(marker.get("deleted").asBoolean()).isTrue();
        assertThat(marker.get("attachmentDeleted").asBoolean()).isFalse();
        assertThat(marker.get("spoiler").asBoolean()).isTrue();
        assertThat(marker.get("spoilerHidden").asBoolean()).isFalse();
        assertThat(marker.get("content").isNull()).isTrue();
        assertThat(marker.get("book").isNull()).isTrue();
        assertThat(marker.at("/author/id").asLong()).isZero();
        assertThat(marker.get("reactionCount").asLong()).isZero();
        assertThat(marker.get("replyCount").asLong()).isOne();
        assertThat(get(viewer, replies).at("/items/0/body").asString()).isEqualTo("Keep this");
        assertThat(get(viewer, "/api/members/" + author.id() + "/posts").get("items").size()).isZero();
        call(viewer, "PUT", path + "/reaction", null, 404);
        publish(author, "withdraw", original, 410);

        long next = call(neighbor, "POST", replies, Map.of("body", "Still open"), 201).get("id").asLong();
        call(viewer, "DELETE", replies + "/" + first, null, 204);
        assertThat(get(viewer, path).get("replyCount").asLong()).isOne();
        call(neighbor, "DELETE", replies + "/" + next, null, 204);
        call(viewer, "GET", path, null, 404);
        assertThat(jdbc.sql("SELECT count(*) FROM social_post WHERE id = ?").param(post).query(Long.class).single()).isZero();
    }

    @Test
    void deletingAReviewKeepsItsThreadAndTheOriginalAudienceWithoutRestoringTheRating() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("body", "Remove me", "rating", 4), 200).get("id").asLong();
        long post = publish(author, "review", Map.of("reviewId", review), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        new MemberRows(jdbc).read(viewer.id(), chapter);
        call(viewer, "POST", path + "/replies", Map.of("body", "Keep me"), 201);
        call(viewer, "PUT", path + "/reaction", null, 200);
        call(author, "DELETE", reviews + "/me", null, 204);

        JsonNode marker = get(viewer, path);
        assertThat(marker.get("deleted").asBoolean()).isTrue();
        assertThat(marker.get("attachmentDeleted").asBoolean()).isTrue();
        assertThat(marker.get("kind").asString()).isEqualTo("REVIEW");
        assertThat(marker.get("reactionCount").asLong()).isZero();
        assertThat(get(viewer, path + "/replies").at("/items/0/body").asString()).isEqualTo("Keep me");
        assertThat(get(viewer, reviews).get("content").size()).isZero();
        call(neighbor, "GET", path, null, 404);
        call(neighbor, "GET", path + "/replies", null, 404);
    }

    @Test
    void deletingAQuoteKeepsThePostAndItsPassagePinAndSpoilerGate() throws Exception {
        long quote = privateQuote(chapter);
        jdbc.sql("UPDATE passage_annotation SET is_spoiler = true WHERE id = ?").param(quote).update();
        long post = publish(author, "caption", Map.of("text", "Separate words", "quoteId", quote), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        call(author, "PUT", "/api/me/pinned-post", Map.of("postId", post), 200);
        call(viewer, "POST", path + "/replies?reveal=true", Map.of("body", "Keep me"), 201);
        call(viewer, "PUT", path + "/reaction?reveal=true", null, 200);
        call(author, "DELETE", "/api/quotes/" + quote, null, 204);
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);

        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isTrue();
        assertThat(get(viewer, path).get("spoiler").asBoolean()).isTrue();
        JsonNode saved = get(author, path);
        assertThat(saved.get("deleted").asBoolean()).isFalse();
        assertThat(saved.get("attachmentDeleted").asBoolean()).isFalse();
        assertThat(saved.get("kind").asString()).isEqualTo("QUOTE");
        assertThat(saved.at("/content/text").asString()).isEqualTo("Separate words");
        assertThat(saved.at("/content/quotedText").asString()).isEqualTo("Secret passage");
        assertThat(saved.at("/content/quoteId").asLong()).isEqualTo(quote);
        assertThat(get(author, path + "/anchor").get("chapterId").asLong()).isEqualTo(chapter);
        assertThat(saved.get("reactionCount").asLong()).isOne();
        assertThat(saved.get("replyCount").asLong()).isOne();
        assertThat(get(viewer, author.profile()).get("pinnedPostId").asLong()).isEqualTo(post);
        assertThat(get(viewer, "/api/members/" + author.id() + "/posts?kind=QUOTE").get("items").size()).isOne();

        call(author, "DELETE", path, null, 204);
        assertThat(get(viewer, path).get("spoilerHidden").asBoolean()).isTrue();
        assertThat(get(author, path).get("deleted").asBoolean()).isTrue();
        assertThat(get(author, path).get("reactionCount").asLong()).isZero();
    }

    @Test
    void onlyReadersWhoCanSeeAReplyGetTheMarkerEvenOnTheFirstPageOfFollowing() throws Exception {
        call(viewer, "PUT", author.follow(), null, 200);
        long first = publish(author, "earlier", recap("Earlier"), 201).get("id").asLong();
        long latest = publish(author, "latest", recap("Latest"), 201).get("id").asLong();
        String path = POSTS + "/" + latest;
        long reply = call(neighbor, "POST", path + "/replies", Map.of("body", "Hidden"), 201).get("id").asLong();
        call(viewer, "POST", path + "/replies/" + reply + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(author, "DELETE", path, null, 204);

        assertThat(get(viewer, "/api/social/feed?scope=following&limit=1").at("/items/0/id").asLong()).isEqualTo(first);
        assertThat(get(viewer, COMMUNITY + "&limit=1").at("/items/0/id").asLong()).isEqualTo(first);
        call(viewer, "GET", path, null, 404);
        assertThat(get(neighbor, path).get("replyCount").asLong()).isOne();
    }

    @Test
    void aQuoteWithoutACaptionOrRepliesStillBelongsInTheFeedAfterDeletion() throws Exception {
        long quote = privateQuote(chapter);
        long post = publish(author, "unanswered", Map.of("quoteId", quote), 201).get("id").asLong();
        call(viewer, "PUT", POSTS + "/" + post + "/reaction", null, 200);
        call(author, "DELETE", "/api/quotes/" + quote, null, 204);

        assertThat(get(viewer, POSTS + "/" + post).at("/content/quotedText").asString()).isEqualTo("Secret passage");
        assertThat(get(viewer, COMMUNITY).get("items").size()).isOne();
    }

    @Test
    void theProfileListsTheMemberPublicationsOfTheKindsAsked() throws Exception {
        long quote = privateQuote(chapter);
        long recap = publish(author, "recap", recap("Finished it"), 201).get("id").asLong();
        long published = publish(author, "quote", Map.of("quoteId", quote), 201).get("id").asLong();
        String posts = "/api/members/" + author.id() + "/posts";

        assertThat(get(viewer, posts + "?kind=QUOTE").at("/items/0/id").asLong()).isEqualTo(published);
        assertThat(get(viewer, posts + "?kind=QUOTE").get("items").size()).isEqualTo(1);
        assertThat(get(viewer, posts + "?kind=REVIEW&kind=NOTE").at("/items/0/id").asLong()).isEqualTo(recap);
        assertThat(get(viewer, posts).get("items").size()).isEqualTo(2);
        assertThat(get(author, "/api/me/quotes").at("/content/0/publishedPostId").asLong()).isEqualTo(published);
        call(viewer, "GET", posts + "?kind=POEM", null, 400);
    }

    @Test
    void aPublicationStillAcceptsRepliesReactionsAndReportsAfterTheProfileIsGone() throws Exception {
        long post = publish(author, "published", recap("Still here"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        String replies = path + "/replies";
        long reply = call(author, "POST", replies, Map.of("body", "A detail"), 201).get("id").asLong();
        call(author, "DELETE", "/api/users/me", null, 204);

        JsonNode saved = get(viewer, path);
        assertThat(saved.at("/author/deleted").asBoolean()).isTrue();
        assertThat(saved.at("/author/pseudo").asString()).isEqualTo("Deleted account");
        assertThat(saved.at("/author/avatarUrl").isNull()).isTrue();
        assertThat(saved.at("/content/text").asString()).isEqualTo("Still here");
        assertThat(get(viewer, replies).at("/items/0/author/deleted").asBoolean()).isTrue();
        assertThat(call(viewer, "PUT", path + "/reaction", null, 200).get("reactionCount").asLong()).isEqualTo(1);
        call(viewer, "POST", replies, Map.of("body", "My reply"), 201);
        assertThat(get(viewer, path).get("replyCount").asLong()).isEqualTo(2);

        call(viewer, "POST", replies + "/" + reply + "/reports", Map.of("reasonCode", "SPAM"), 204);
        assertThat(get(viewer, path).get("replyCount").asLong()).isEqualTo(1);
        call(viewer, "POST", path + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(viewer, "GET", path, null, 404);
        call(neighbor, "PUT", path + "/hidden", null, 204);
        call(neighbor, "GET", path, null, 404);
        call(neighbor, "DELETE", path + "/hidden", null, 204);
        assertThat(get(neighbor, path).get("replyCount").asLong()).isEqualTo(2);
    }

    @Test
    void retainedActivityGivesNoAccessToProfilesDiscoveryOrNewRelationships() throws Exception {
        String member = "/api/members/" + author.id();
        publish(author, "active", recap("Active"), 201);
        call(author, "PATCH", PREFERENCES, Map.of("showComments", true, "showStats", true), 200);
        assertThat(get(viewer, "/api/members/suggestions").at("/items/0/member/id").asLong()).isEqualTo(author.id());
        call(author, "DELETE", "/api/users/me", null, 204);

        assertThat(get(viewer, "/api/members/suggestions").get("items").size()).isZero();
        assertThat(get(viewer, "/api/members/search?q=Deleted").get("items").size()).isZero();
        assertThat(get(viewer, "/api/users/search?q=Deleted").size()).isZero();
        call(viewer, "GET", "/api/users/" + author.id(), null, 404);

        for (String page : List.of("profile", "followers", "following", "posts", "suggestions", "comments", "stats")) {
            call(viewer, "GET", member + "/" + page, null, 404);
        }

        call(viewer, "PUT", author.follow(), null, 404);
        call(viewer, "PUT", "/api/me/mutes/" + author.id(), null, 404);
        call(viewer, "PUT", "/api/me/blocks/" + author.id(), null, 404);
        call(viewer, "PUT", "/api/me/suggestion-dismissals/" + author.id(), null, 404);
        call(viewer, "POST", member + "/reports", Map.of("reasonCode", "SPAM"), 404);
    }

    @Test
    void aPrivatePostKeepsItsApprovedAudienceWithoutKeepingTheFollow() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", author.follow(), null, 200);
        call(neighbor, "PUT", author.follow(), null, 200);
        call(author, "PUT", viewer.accept(), null, 204);
        long post = publish(author, "private", recap("For followers"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        call(author, "DELETE", "/api/users/me", null, 204);

        assertThat(get(viewer, path).at("/content/text").asString()).isEqualTo("For followers");
        assertThat(get(viewer, COMMUNITY).at("/items/0/id").asLong()).isEqualTo(post);
        assertThat(get(viewer, "/api/social/feed?scope=following").get("items").size()).isZero();
        assertThat(get(viewer, "/api/members/" + viewer.id() + "/following").get("items").size()).isZero();
        assertThat(get(viewer, INBOX).get("unreadCount").asLong()).isZero();
        assertThat(get(neighbor, COMMUNITY).get("items").size()).isZero();
        call(neighbor, "GET", path, null, 404);
        call(neighbor, "POST", path + "/reveal", null, 404);
        call(neighbor, "POST", path + "/replies", Map.of("body", "Pending"), 404);
        call(neighbor, "POST", path + "/reports", Map.of("reasonCode", "SPAM"), 404);
        call(viewer, "GET", author.profile(), null, 404);
    }

    @Test
    void aMuteStillFiltersRetainedContributionsForTheReaderWhoChoseIt() throws Exception {
        long post = publish(author, "muted", recap("Still here"), 201).get("id").asLong();
        call(viewer, "PUT", "/api/me/mutes/" + author.id(), null, 204);
        call(author, "DELETE", "/api/users/me", null, 204);

        assertThat(get(viewer, COMMUNITY).get("items").size()).isZero();
        call(viewer, "GET", POSTS + "/" + post, null, 404);
        assertThat(get(neighbor, POSTS + "/" + post).at("/content/text").asString()).isEqualTo("Still here");
    }

    @Test
    void twoFormerReadersKeepSeparateReviewsOfTheSameNovel() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        call(author, "PUT", reviews, Map.of("body", "A different ending", "rating", 3), 200);
        call(neighbor, "PUT", reviews, Map.of("body", "As expected", "rating", 5), 200);
        call(author, "DELETE", "/api/users/me", null, 204);
        call(neighbor, "DELETE", "/api/users/me", null, 204);

        JsonNode rows = get(viewer, reviews).get("content");
        assertThat(rows.size()).isEqualTo(2);
        assertThat(rows.at("/0/authorDeleted").asBoolean()).isTrue();
        assertThat(rows.at("/1/authorDeleted").asBoolean()).isTrue();
        assertThat(rows.at("/0/userId").asLong()).isNotEqualTo(rows.at("/1/userId").asLong());
        assertThat(rows.findValuesAsString("body")).containsExactlyInAnyOrder("As expected", "A different ending");
        assertThat(get(viewer, reviews + "/summary").get("average").asDouble()).isEqualTo(4.0);
    }

    @Test
    void accountDeletionKeepsOnlyThePrintsThatLeftInPostsOrMessages() throws Exception {
        long published = privateQuote(chapter);
        long shared = privateQuote(chapter);
        long withdrawn = privateQuote(chapter);
        long unshared = privateQuote(chapter);
        saveDesign(published);
        saveDesign(shared);
        saveDesign(unshared);
        long post = publish(author, "card", Map.of("quoteId", published), 201).get("id").asLong();
        jdbc.sql("UPDATE passage_annotation SET is_spoiler = true WHERE id = ?").param(shared).update();
        jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind, created_at)
                VALUES (?, ?, 0, 'hash', 0, 14, 'HIGHLIGHT', now())
                """).params(chapter, author.id()).update();
        sendQuotes(shared, withdrawn);

        call(author, "DELETE", "/api/users/me", null, 204);

        assertThat(get(viewer, POSTS + "/" + post).at("/content/card/design/look/template").asString()).isEqualTo("LUEUR");
        assertThat(jdbc.sql("SELECT id FROM passage_annotation WHERE user_id = ?").param(author.id())
                .query(Long.class).list()).isEmpty();
        assertThat(jdbc.sql("SELECT source_id FROM quote_print WHERE owner_id = ? AND quote_id IS NULL")
                .param(author.id()).query(Long.class).list()).containsExactlyInAnyOrder(published, shared);
        assertThat(jdbc.sql("SELECT spoiler FROM quote_print WHERE source_id = ? AND design IS NOT NULL").param(shared)
                .query(Boolean.class).single()).isTrue();
    }

    private void saveDesign(long quote) throws Exception {
        var design = Map.of("schema", 2, "look", Map.of("template", "LUEUR", "tint", "NIGHT"), "ratio", "SQUARE",
                "picture", Map.of("source", "COVER", "zoom", 1),
                "signature", Map.of("chapterTitle", true, "author", true, "reader", false));
        call(author, "PUT", "/api/quotes/" + quote + "/card", design, 200);
    }

    private void sendQuotes(long shared, long withdrawn) {
        long conversation = jdbc.sql("INSERT INTO dm_conversation(direct_low, direct_high) VALUES (?, ?) RETURNING id")
                .params(author.id(), viewer.id()).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id) VALUES (?, ?), (?, ?)")
                .params(conversation, author.id(), conversation, viewer.id()).update();
        jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, novel_id, chapter_id,
                                       quote_id, quote_text, removed_at)
                SELECT ?, user_id, gen_random_uuid(), repeat('a', 64), 'QUOTE', ?, chapter_id, nullif(id, ?), quoted_text,
                       CASE WHEN id = ? THEN now() END
                FROM passage_annotation WHERE id IN (?, ?)
                """).params(conversation, novel, withdrawn, withdrawn, shared, withdrawn).update();
    }

    private long shelf(Member member, String name) {
        return new MemberRows(jdbc).category(member.id(), name);
    }
}
