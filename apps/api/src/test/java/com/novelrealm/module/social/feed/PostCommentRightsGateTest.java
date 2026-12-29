package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

class PostCommentRightsGateTest extends SocialFeedControllerFixtureTest {

    private static final String COMMENTS = "/api/social/comments/";

    @ParameterizedTest
    @ValueSource(strings = {"private", "block", "hidden", "moderated", "reported"})
    void losingAccessClosesEveryWayIntoThePost(String reason) throws Exception {
        long post = publish(author, "post", recap("Hello"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        var words = Map.of("body", "@" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()));
        long root = call(neighbor, "POST", path + "/comments", words, 201).get("id").asLong();
        assertThat(get(viewer, INBOX).get("items")).hasSize(1);

        switch (reason) {
            case "private" -> call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
            case "block" -> call(author, "PUT", "/api/me/blocks/" + viewer.id(), null, 204);
            case "hidden" -> call(viewer, "PUT", path + "/hidden", null, 204);
            case "moderated" -> call(member("Mod", "safety@example.test"), "PUT", "/api/admin/social/posts/" + post + "/hidden", null, 204);
            case "reported" -> call(viewer, "POST", path + "/reports", Map.of("reasonCode", "SPAM"), 204);
            default -> throw new AssertionError(reason);
        }

        call(viewer, "GET", path + "/comments?reveal=true", null, 404);
        call(viewer, "POST", path + "/comments", words, 404);
        call(viewer, "GET", path + "/mention-suggestions", null, 404);
        call(viewer, "GET", path + "/likes?reveal=true", null, 404);
        call(viewer, "GET", COMMENTS + root, null, 404);
        call(viewer, "PUT", COMMENTS + root + "/vote", Map.of("value", 1), 404);
        call(viewer, "PUT", COMMENTS + root + "/reactions", Map.of("emoji", "👍"), 404);
        call(viewer, "GET", COMMENTS + root + "/reactions", null, 404);
        call(viewer, "GET", COMMENTS + root + "/likes?reveal=true", null, 404);
        call(viewer, "POST", "/api/community/POST_COMMENT/" + root + "/reports", Map.of("reasonCode", "SPAM"), 404);
        assertThat(get(viewer, INBOX).get("items")).isEmpty();
    }

    @Test
    void aBlockOnTheRootClosesItsAnswersWhileAMuteLeavesDeliberateGesturesAvailable() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Hello"), 201).get("id").asLong();
        long root = call(neighbor, "POST", post + "/comments", Map.of("body", "First"), 201).get("id").asLong();
        var answer = Map.of("body", "Second", "parentId", root);
        long second = call(author, "POST", post + "/comments", answer, 201).get("id").asLong();
        String other = POSTS + "/" + publish(viewer, "another", recap("Other"), 201).get("id").asLong();

        call(viewer, "POST", other + "/comments", answer, 404);
        call(viewer, "PUT", "/api/me/mutes/" + neighbor.id(), null, 204);
        assertThat(get(viewer, post + "/comments").get("total").asLong()).isZero();
        assertThat(get(viewer, post).get("replyCount").asLong()).isZero();
        call(viewer, "PUT", COMMENTS + second + "/vote", Map.of("value", 1), 200);
        call(viewer, "POST", post + "/comments", answer, 201);
        assertThat(get(viewer, post + "/comments").get("total").asLong()).isZero();
        call(neighbor, "PUT", "/api/me/blocks/" + viewer.id(), null, 204);

        call(viewer, "GET", COMMENTS + second, null, 404);
        call(viewer, "GET", COMMENTS + second + "/likes", null, 404);
        call(viewer, "PUT", COMMENTS + second + "/vote", Map.of("value", -1), 404);
        call(viewer, "POST", post + "/comments", answer, 404);
        call(viewer, "POST", "/api/community/POST_COMMENT/" + second + "/reports", Map.of("reasonCode", "SPAM"), 404);
    }

    @Test
    void aPrivateReplyFromBeforeTheFeedKeepsItsDateAndProtectsItsWholeThread() throws Exception {
        long post = publish(author, "post", recap("Read"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        long root = jdbc.sql("""
                INSERT INTO social_reply(post_id, author_id, body, published_at, legacy_private)
                VALUES (?, ?, 'Older', '2025-02-01 09:00:00+00', true) RETURNING id
                """).params(post, neighbor.id()).query(Long.class).single();
        var answer = Map.of("body", "A reply", "parentId", root);
        long reply = call(author, "POST", path + "/comments", answer, 201).get("id").asLong();
        call(author, "PUT", neighbor.follow(), null, 200);
        call(neighbor, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);

        assertThat(get(viewer, path + "/comments").get("total").asLong()).isZero();
        assertThat(get(viewer, path + "/replies").get("items")).isEmpty();
        assertThat(get(viewer, path).get("replyCount").asInt()).isZero();
        call(viewer, "GET", COMMENTS + reply, null, 404);
        call(viewer, "POST", path + "/comments", answer, 404);
        var visible = get(author, path + "/comments");
        assertThat(visible.at("/content/0/createdAt").asString()).isEqualTo("2025-02-01T09:00:00Z");
        assertThat(visible.get("total").asLong()).isEqualTo(2);

        call(author, "POST", "/api/community/REPLY/" + root + "/reports", Map.of("reasonCode", "SPAM"), 204);
        assertThat(get(author, path + "/comments").get("total").asLong()).isZero();
    }

    @Test
    void suggestionsPreferParticipantsThenFollowsAndFilterBothSelectedAndForgedMentions() throws Exception {
        Member followed = member("Abel", "abel@example.test");
        Member stranger = member("Aaron", "aaron@example.test");
        String path = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong();
        call(viewer, "PUT", followed.follow(), null, 200);
        long first = call(neighbor, "POST", path + "/comments", Map.of("body", "Hello"), 201).get("id").asLong();
        var suggestions = get(viewer, path + "/mention-suggestions?replyTo=" + first);

        assertThat(suggestions.findValues("id").stream().map(JsonNode::asLong))
                .containsExactly(neighbor.id(), author.id(), followed.id(), stranger.id());
        assertThat(suggestions.at("/0/role").asString()).isEqualTo("REPLIED_AUTHOR");
        assertThat(get(viewer, path + "/mention-suggestions?query=aar")).hasSize(1);

        call(viewer, "PUT", author.follow(), null, 200);
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        assertThat(get(viewer, path + "/mention-suggestions").findValues("id").stream().map(JsonNode::asLong))
                .containsExactly(author.id());
        var words = Map.of("body", "@Abel @" + neighbor.pseudo(), "mentionedUserIds", List.of(followed.id(), neighbor.id()));
        assertThat(call(viewer, "POST", path + "/comments", words, 201).get("mentions")).isEmpty();
        assertThat(get(neighbor, INBOX).get("items")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"mute", "mute of the author", "hidden", "reported", "comment reported"})
    void aMentionNeverTellsTheWriterWhatTheMemberKeepsToThemselves(String gesture) throws Exception {
        long post = publish(author, "post", recap("Hello"), 201).get("id").asLong();
        String path = POSTS + "/" + post;
        long root = call(author, "POST", path + "/comments", Map.of("body", "First"), 201).get("id").asLong();
        var spam = Map.of("reasonCode", "SPAM");

        switch (gesture) {
            case "mute" -> call(viewer, "PUT", "/api/me/mutes/" + neighbor.id(), null, 204);
            case "mute of the author" -> call(viewer, "PUT", "/api/me/mutes/" + author.id(), null, 204);
            case "hidden" -> call(viewer, "PUT", path + "/hidden", null, 204);
            case "reported" -> call(viewer, "POST", path + "/reports", spam, 204);
            case "comment reported" -> call(viewer, "POST", "/api/community/POST_COMMENT/" + root + "/reports", spam, 204);
            default -> throw new AssertionError(gesture);
        }

        var words = Map.of("body", "@" + viewer.pseudo(), "parentId", root, "mentionedUserIds", List.of(viewer.id()));
        assertThat(call(neighbor, "POST", path + "/comments", words, 201).at("/mentions/0/userId").asLong()).isEqualTo(viewer.id());
        assertThat(get(neighbor, path + "/mention-suggestions?query=" + viewer.pseudo())).hasSize(1);
        assertThat(get(viewer, INBOX).get("items")).isEmpty();
    }

    @Test
    void aDeletedMemberKeepsTheirWordsButNoProfileMentionOrNewInbox() throws Exception {
        String path = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong();
        long root = call(neighbor, "POST", path + "/comments", Map.of("body", "Keep"), 201).get("id").asLong();
        call(neighbor, "DELETE", "/api/users/me", null, 204);

        var comment = get(viewer, COMMENTS + root).get("comment");
        assertThat(comment.get("authorDeleted").asBoolean()).isTrue();
        assertThat(comment.get("body").asString()).isEqualTo("Keep");
        assertThat(get(viewer, path + "/mention-suggestions").toString()).doesNotContain(neighbor.pseudo());
        call(viewer, "POST", path + "/comments", Map.of("body", "After", "parentId", root), 201);
        call(viewer, "PUT", COMMENTS + root + "/vote", Map.of("value", 1), 200);

        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE user_id = ?").param(neighbor.id()).query(Long.class).single()).isZero();
    }

    @Test
    void aTeamMarkSurvivesEditsAndOnlyTheOwnerHostOrAdministratorCanRemoveAComment() throws Exception {
        var moderator = member("Moderator", "safety@example.test");
        String path = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong();
        long id = call(neighbor, "POST", path + "/comments", Map.of("body", "Ending"), 201).get("id").asLong();
        assertThat(get(viewer, COMMENTS + id).at("/comment/removable").asBoolean()).isFalse();
        assertThat(get(moderator, COMMENTS + id).at("/comment/removable").asBoolean()).isTrue();
        assertThat(get(author, COMMENTS + id).at("/comment/removable").asBoolean()).isTrue();
        call(viewer, "DELETE", COMMENTS + id, null, 404);
        call(author, "PATCH", COMMENTS + id, Map.of("body", "Change"), 403);
        call(viewer, "POST", "/api/community/POST_COMMENT/" + id + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        call(viewer, "POST", path + "/replies/" + id + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        long report = jdbc.sql("SELECT id FROM social_report WHERE reporter_id = ?").param(viewer.id()).query(Long.class).single();
        String decision = "/api/admin/moderation/cases/" + report + "/decision";
        long action = call(moderator, "POST", decision, Map.of("move", "MARK_SPOILER", "reason", "SPOILER"), 200).get("id").asLong();

        call(neighbor, "PATCH", COMMENTS + id, Map.of("body", "Edited", "spoiler", false), 200);
        assertThat(get(author, COMMENTS + id).at("/comment/spoiler").asBoolean()).isTrue();
        assertThat(get(author, INBOX).toString()).doesNotContain("Edited");
        call(moderator, "POST", "/api/admin/moderation/actions/" + action + "/undo", null, 204);
        assertThat(get(author, COMMENTS + id).at("/comment/spoiler").asBoolean()).isFalse();
        call(moderator, "DELETE", COMMENTS + id, null, 204);
        assertThat(get(author, path + "/comments").get("content")).isEmpty();
    }
}
