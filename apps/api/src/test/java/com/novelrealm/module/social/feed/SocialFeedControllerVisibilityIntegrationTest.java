package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class SocialFeedControllerVisibilityIntegrationTest extends SocialFeedControllerFixtureTest {

    @Test
    void aMemberMuteFiltersBothFeedsButKeepsSearchAndDeliberateProfileVisits() throws Exception {
        long post = publish(author, "visit", recap("Still here"), 201).get("id").asLong();
        String mute = "/api/me/mutes/" + author.id();
        String member = "/api/members/" + author.id();
        call(viewer, "PUT", mute, null, 204);
        call(viewer, "PUT", author.follow(), null, 200);

        assertThat(get(viewer, COMMUNITY).get("items").size()).isZero();
        assertThat(get(viewer, "/api/social/feed?scope=following").get("items").size()).isZero();
        var result = get(viewer, "/api/members/search?q=" + author.pseudo());
        assertThat(result.at("/items/0/id").asLong()).isEqualTo(author.id());
        assertThat(result.at("/items/0/muted").asBoolean()).isTrue();
        assertThat(get(viewer, "/api/users/search?q=" + author.pseudo()).size()).isOne();
        assertThat(get(viewer, author.profile()).get("muted").asBoolean()).isTrue();
        assertThat(get(viewer, author.profile()).at("/member/muted").asBoolean()).isTrue();
        assertThat(get(viewer, "/api/members/" + viewer.id() + "/following").at("/items/0/muted").asBoolean()).isTrue();
        assertThat(get(viewer, member + "/posts").at("/items/0/id").asLong()).isEqualTo(post);
        assertThat(get(viewer, POSTS + "/" + post).at("/content/text").asString()).isEqualTo("Still here");
        assertThat(get(viewer, "/api/me/mutes").at("/items/0/relation").asString()).isEqualTo("FOLLOWING");
        assertThat(get(viewer, "/api/me/mutes").at("/items/0/muted").asBoolean()).isTrue();
        assertThat(get(author, "/api/me/mutes").get("items").size()).isZero();

        call(viewer, "DELETE", mute, null, 204);
        assertThat(get(viewer, "/api/me/mutes").get("items").size()).isZero();
        assertThat(get(viewer, author.profile()).at("/member/muted").asBoolean()).isFalse();
        assertThat(get(viewer, COMMUNITY).at("/items/0/id").asLong()).isEqualTo(post);
    }

    @Test
    void thePreviousApiStillExcludesMutedAuthorsFromPostsAndRepliesDuringRollback() throws Exception {
        long post = publish(author, "rollback", recap("Read together"), 201).get("id").asLong();
        call(author, "POST", POSTS + "/" + post + "/replies", Map.of("body", "Additional detail"), 201);
        call(viewer, "PUT", "/api/me/mutes/" + author.id(), null, 204);

        assertThat(jdbc.sql("SELECT id FROM social_post WHERE id = ? AND social_can_read(?, author_id)")
                .params(post, viewer.id()).query(Long.class).list()).isEmpty();
        assertThat(jdbc.sql("SELECT id FROM social_reply WHERE post_id = ? AND social_can_read(?, author_id)")
                .params(post, viewer.id()).query(Long.class).list()).isEmpty();
        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("MEMBERS");
        assertThat(get(viewer, POSTS + "/" + post).get("replyCount").asLong()).isZero();
    }

    @Test
    void aMutedRequesterCanBeAcceptedWithoutTriggeringANoticeAndAReportDoesNotSilenceRequests() throws Exception {
        String requests = "/api/me/follow-requests";
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(author, "PUT", "/api/me/mutes/" + viewer.id(), null, 204);
        call(viewer, "PUT", author.follow(), null, 200);

        assertThat(get(author, requests).at("/items/0/id").asLong()).isEqualTo(viewer.id());
        assertThat(get(author, requests).at("/items/0/muted").asBoolean()).isTrue();
        assertThat(get(author, requests + "/summary").get("received").asLong()).isOne();
        assertThat(get(author, INBOX).get("unreadCount").asLong()).isZero();
        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("LIMITED");
        call(author, "PUT", viewer.accept(), null, 204);
        assertThat(get(viewer, author.profile()).get("audience").asString()).isEqualTo("FOLLOWERS");
        assertThat(get(author, author.profile()).get("followerCount").asLong()).isOne();

        call(author, "POST", "/api/members/" + neighbor.id() + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(neighbor, "PUT", author.follow(), null, 200);
        assertThat(get(author, requests).at("/items/0/id").asLong()).isEqualTo(neighbor.id());
        assertThat(get(author, INBOX).at("/items/0/kind").asString()).isEqualTo("FOLLOW_REQUEST");
        call(author, "DELETE", requests + "/" + neighbor.id(), null, 204);
        assertThat(get(neighbor, requests + "/sent").get("items").size()).isZero();
    }

    @Test
    void aMuteRespectsPrivateProfilesAndBlocksTakePrecedenceUntilLifted() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PUT", "/api/me/mutes/" + author.id(), null, 204);
        call(viewer, "PUT", "/api/me/mutes/" + neighbor.id(), null, 204);
        assertThat(get(viewer, "/api/me/mutes?limit=1").get("nextCursor").asString()).isEqualTo("1");
        assertThat(get(viewer, author.profile()).get("actions").toString()).contains("REQUEST_FOLLOW");
        call(viewer, "GET", "/api/members/" + author.id() + "/posts", null, 404);
        call(viewer, "PUT", author.follow(), null, 200);
        assertThat(get(viewer, "/api/me/follow-requests/sent").at("/items/0/id").asLong()).isEqualTo(author.id());

        call(author, "PUT", "/api/me/blocks/" + viewer.id(), null, 204);
        assertThat(get(viewer, "/api/me/mutes").get("items").size()).isOne();
        assertThat(get(viewer, "/api/me/follow-requests/sent").get("items").size()).isZero();
        call(viewer, "GET", author.profile(), null, 404);
        call(author, "DELETE", "/api/me/blocks/" + viewer.id(), null, 204);
        assertThat(get(viewer, "/api/me/mutes").get("items").size()).isEqualTo(2);
    }

    @Test
    void aPrivateMembersNewReplyInheritsThePostAudienceAndCanBeReportedOrRemovedByThePostAuthor() throws Exception {
        String path = POSTS + "/" + publish(author, "public", recap("Read together"), 201).get("id").asLong();
        String replies = path + "/replies";
        call(viewer, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        long reply = call(viewer, "POST", replies, Map.of("body", "A public response"), 201).get("id").asLong();

        assertThat(get(author, path).get("replyCount").asLong()).isOne();
        assertThat(get(author, replies).at("/items/0/removable").asBoolean()).isTrue();
        assertThat(get(neighbor, replies).at("/items/0/id").asLong()).isEqualTo(reply);
        call(neighbor, "POST", replies + "/" + reply + "/reports", Map.of("reasonCode", "SPAM"), 204);
        assertThat(get(neighbor, path).get("replyCount").asLong()).isZero();
        assertThat(get(author, path).get("replyCount").asLong()).isOne();
        call(author, "DELETE", replies + "/" + reply, null, 204);
        assertThat(get(author, replies).get("items").size()).isZero();
    }

    @Test
    void olderPrivateRepliesRemainRestrictedEvenWhenOnlyTheThreadPlaceholderSurvives() throws Exception {
        long post = publish(author, "legacy", recap("Read together"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        String replies = path + "/replies";
        call(neighbor, "PUT", viewer.follow(), null, 200);
        call(viewer, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        long older = jdbc.sql("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Restricted') RETURNING id")
                .params(post, viewer.id()).query(Long.class).single();

        assertThat(get(author, path).get("replyCount").asLong()).isZero();
        assertThat(get(author, replies).get("items").size()).isZero();
        call(author, "DELETE", replies + "/" + older, null, 404);
        call(author, "POST", replies + "/" + older + "/reports", Map.of("reasonCode", "SPAM"), 404);
        assertThat(get(neighbor, replies).at("/items/0/id").asLong()).isEqualTo(older);
        call(author, "DELETE", path, null, 204);
        call(viewer, "DELETE", "/api/users/me", null, 204);
        call(author, "GET", path, null, 404);
        assertThat(get(author, COMMUNITY).get("items").size()).isZero();
        assertThat(get(neighbor, path).get("deleted").asBoolean()).isTrue();
        assertThat(get(neighbor, replies).at("/items/0/id").asLong()).isEqualTo(older);
    }

    @Test
    void aPrivatePostKeepsItsAudienceAndAMutedReplyDoesNotRevealTheWithdrawnPost() throws Exception {
        String path = POSTS + "/" + publish(author, "shared", recap("On my profile"), 201).get("id").asLong();
        String replies = path + "/replies";
        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(viewer, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        long reply = call(viewer, "POST", replies, Map.of("body", "For approved readers"), 201).get("id").asLong();

        call(neighbor, "GET", replies, null, 404);
        assertThat(get(author, replies).at("/items/0/id").asLong()).isEqualTo(reply);
        call(author, "PUT", "/api/me/mutes/" + viewer.id(), null, 204);
        assertThat(get(author, path).get("replyCount").asLong()).isZero();
        call(author, "DELETE", path, null, 204);
        assertThat(get(author, "/api/social/feed?scope=following").get("items").size()).isZero();
        call(author, "DELETE", "/api/me/mutes/" + viewer.id(), null, 204);
        assertThat(get(author, path).get("replyCount").asLong()).isOne();
        call(neighbor, "GET", path, null, 404);
    }

    @Test
    void profilePostCountsMatchEachVisitorsActivityAcrossReportsHidesAndModeration() throws Exception {
        var moderator = new Member(0, "safety@example.test", "Moderator");
        long hidden = publish(author, "hidden", recap("Personal hide"), 201).get("id").asLong();
        long reported = publish(author, "reported", recap("Under review"), 201).get("id").asLong();
        long removed = publish(author, "removed", recap("Moderator only"), 201).get("id").asLong();
        publish(author, "quote", Map.of("quoteId", privateQuote(chapter)), 201);
        long review = call(author, "PUT", "/api/novels/" + novel + "/reviews", Map.of("rating", 4), 200).get("id").asLong();
        publish(author, "review", Map.of("reviewId", review), 201);
        call(viewer, "PUT", POSTS + "/" + hidden + "/hidden", null, 204);
        call(viewer, "POST", POSTS + "/" + reported + "/reports", Map.of("reasonCode", "SPAM"), 204);
        call(moderator, "PUT", "/api/admin/social/posts/" + removed + "/hidden", null, 204);

        assertThat(get(viewer, author.profile()).get("postCount").asLong()).isOne();
        assertThat(get(neighbor, author.profile()).get("postCount").asLong()).isEqualTo(3);
        assertThat(get(author, author.profile()).get("postCount").asLong()).isEqualTo(4);
        assertThat(get(author, POSTS + "/" + removed).get("takenDown").asBoolean()).isTrue();

        for (var reader : List.of(author, viewer, neighbor)) {
            long shown = get(reader, "/api/members/" + author.id() + "/posts?kind=NOTE&kind=REVIEW").get("items").size();
            assertThat(get(reader, author.profile()).get("postCount").asLong()).isEqualTo(shown);
        }
    }

    @Test
    void retryingTheLastReplyReportOnAWithdrawnThreadRequiresAccessToThatExactReply() throws Exception {
        long post = publish(author, "retry-report", recap("Read together"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        String replies = path + "/replies";
        call(viewer, "PUT", author.follow(), null, 200);
        call(neighbor, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        long legacy = jdbc.sql("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Restricted') RETURNING id")
                .params(post, neighbor.id()).query(Long.class).single();
        long reply = call(neighbor, "POST", replies, Map.of("body", "Open"), 201).get("id").asLong();
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        call(author, "DELETE", path, null, 204);

        String report = replies + "/" + reply + "/reports";
        var reason = Map.of("reasonCode", "SPAM");
        assertThat(get(viewer, path).get("replyCount").asLong()).isOne();
        call(viewer, "POST", report, reason, 204);
        call(viewer, "GET", path, null, 404);
        call(viewer, "POST", report, reason, 204);
        call(viewer, "POST", replies + "/" + legacy + "/reports", reason, 404);
        assertThat(jdbc.sql("SELECT reply_id FROM social_report WHERE post_id = ? AND reporter_id = ?")
                .params(post, viewer.id()).query(Long.class).list()).containsExactly(reply);

        call(viewer, "DELETE", author.follow(), null, 204);
        call(viewer, "POST", report, reason, 404);
    }

    @Test
    void onlyTheReviewOwnerCanFindThePublicationAndShareAgainAfterWithdrawal() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        String path = publishReview("The ending");
        JsonNode mine = get(author, reviews + "/me");
        long review = mine.get("id").asLong();
        call(author, "DELETE", reviews + "/me?reviewId=" + (review + 1), null, 404);
        assertThat(get(author, reviews + "/me").get("id").asLong()).isEqualTo(review);
        assertThat(POSTS + "/" + mine.get("postId").asLong()).isEqualTo(path);
        assertThat(get(viewer, reviews).at("/content/0/postId").isNumber()).isFalse();
        assertThat(call(author, "PUT", reviews, Map.of("rating", 5), 200).get("postId")).isEqualTo(mine.get("postId"));

        call(author, "DELETE", path, null, 204);
        assertThat(get(author, reviews + "/me").at("/postId").isNumber()).isFalse();
        long next = publish(author, "share-again", Map.of("reviewId", review), 201).get("id").asLong();
        assertThat(get(author, reviews + "/me").get("postId").asLong()).isEqualTo(next);
    }
}
