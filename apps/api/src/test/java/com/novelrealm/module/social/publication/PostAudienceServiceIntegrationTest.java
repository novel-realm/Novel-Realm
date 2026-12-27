package com.novelrealm.module.social.publication;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.social.feed.SocialFeedControllerPublicationFixtureTest;

class PostAudienceServiceIntegrationTest extends SocialFeedControllerPublicationFixtureTest {

    @Test
    void aMentionWinsOverAFollowAndOnlyAnAddedMentionRingsOnEdit() throws Exception {
        subscribe(viewer, "POSTS");
        subscribe(neighbor, "POSTS");
        var draft = Map.of("text", "Hi @" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id(), viewer.id(), neighbor.id()));
        var sent = publish(author, "hi", draft, 201);
        String path = POSTS + "/" + sent.get("id").asLong();
        complete();

        assertThat(sent.at("/content/mentions")).hasSize(1);
        assertThat(sent.at("/content/mentions/0/handle").asString()).isEqualTo(viewer.pseudo());
        assertThat(get(viewer, INBOX).get("items")).hasSize(1);
        var notice = get(viewer, INBOX).at("/items/0");
        assertThat(notice.get("kind").asString()).isEqualTo("POST_MENTION");
        assertThat(notice.get("postId")).isEqualTo(sent.get("id"));
        assertThat(notice.get("excerpt").asString()).isEqualTo(draft.get("text"));
        assertThat(get(neighbor, INBOX).at("/items/0/kind").asString()).isEqualTo("FOLLOWED_POST");

        var both = Map.of("text", "Hi @" + viewer.pseudo() + " @" + neighbor.pseudo(),
                "mentionedUserIds", List.of(neighbor.id()), "spoiler", true);
        var edit = call(author, "PATCH", path, both, 200);
        assertThat(call(author, "PATCH", path, both, 200)).isEqualTo(edit);
        assertThat(edit.at("/content/mentions")).hasSize(2);
        assertThat(get(viewer, INBOX).at("/items/0/seq")).isEqualTo(notice.get("seq"));
        assertThat(get(viewer, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(get(neighbor, INBOX).get("items")).hasSize(1);
        assertThat(get(neighbor, INBOX).at("/items/0/kind").asString()).isEqualTo("POST_MENTION");

        call(author, "PATCH", path, draft, 200);
        assertThat(get(neighbor, INBOX).get("items")).isEmpty();
        call(author, "DELETE", path, null, 204);
        assertThat(get(viewer, INBOX).get("items")).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM comment_mention WHERE source_kind = 'POST' AND source_id = ?")
                .param(sent.get("id").asLong()).query(Long.class).single()).isZero();
    }

    @Test
    void aMentionAddedBeforeTheReviewAlertMovesToThePostStillWins() throws Exception {
        subscribe(viewer, "REVIEWS");
        subscribe(neighbor, "POSTS");
        long review = call(author, "PUT", "/api/novels/" + novel + "/reviews", Map.of("rating", 5), 200).get("id").asLong();
        complete();
        assertThat(get(viewer, INBOX).at("/items/0/reviewId").asLong()).isEqualTo(review);

        long post;

        try (var _ = pauseDelivery()) {
            post = publish(author, "review", Map.of("reviewId", review), 201).get("id").asLong();
            assertThat(get(neighbor, INBOX).get("items")).isEmpty();

            var edit = Map.of("text", "Thanks @" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()));
            call(author, "PATCH", POSTS + "/" + post, edit, 200);
            assertThat(get(viewer, INBOX).get("items")).hasSize(1);
        }

        complete();
        assertThat(get(viewer, INBOX).get("items")).hasSize(1);
        assertThat(get(viewer, INBOX).at("/items/0/kind").asString()).isEqualTo("POST_MENTION");
        assertThat(get(neighbor, INBOX).at("/items/0/postId").asLong()).isEqualTo(post);
    }

    @Test
    void aPrivatePostOnlyRingsReadersAndTracksEachChangeInVisibility() throws Exception {
        subscribe(viewer, "OFF");
        call(author, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        var draft = Map.of("text", "@" + viewer.pseudo() + " @" + neighbor.pseudo(),
                "mentionedUserIds", List.of(viewer.id(), neighbor.id()));
        var sent = publish(author, "private", draft, 201);
        complete();

        assertThat(get(viewer, INBOX).at("/items/0/kind").asString()).isEqualTo("POST_MENTION");
        assertThat(get(neighbor, INBOX).get("items")).isEmpty();
        assertThat(jdbc.sql("SELECT user_id FROM social_notice WHERE post_id = ?").param(sent.get("id").asLong())
                .query(Long.class).list()).containsExactly(viewer.id());

        call(viewer, "DELETE", author.follow(), null, 204);
        assertThat(get(viewer, INBOX).get("items")).isEmpty();
    }

    @Test
    void aMutedAuthorCannotRingAndAVeiledPostNeverExposesWhoWasMentioned() throws Exception {
        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, 'MUTE')")
                .params(neighbor.id(), author.id()).update();
        var draft = Map.of("text", "@" + neighbor.pseudo(), "chapterId", chapter, "mentionedUserIds", List.of(neighbor.id()));
        var sent = publish(author, "muted", draft, 201);
        String path = POSTS + "/" + sent.get("id").asLong();
        assertThat(sent.at("/content/mentions")).hasSize(1);
        assertThat(get(neighbor, INBOX).get("items")).isEmpty();

        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        assertThat(get(viewer, path).toString()).doesNotContain(neighbor.pseudo());
        var reveal = call(viewer, "POST", path + "/reveal", null, 200);
        assertThat(reveal.at("/content/mentions")).hasSize(1);
        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, 'BLOCK')")
                .params(neighbor.id(), viewer.id()).update();
        assertThat(call(viewer, "POST", path + "/reveal", null, 200).at("/content/mentions")).isEmpty();
    }

    @Test
    void selectingAHandleWithoutChangingTheWordsCountsOnceAndARenameKeepsItsIdentity() throws Exception {
        var text = "@" + viewer.pseudo();
        var draft = Map.of("text", text, "mentionedUserIds", List.of(viewer.id(), author.id()));
        String path = POSTS + "/" + publish(author, "name", Map.of("text", text), 201).get("id").asLong();

        var first = call(author, "PATCH", path, draft, 200);
        assertThat(first.get("edited").asBoolean()).isTrue();
        assertThat(call(author, "PATCH", path, draft, 200)).isEqualTo(first);
        jdbc.sql("UPDATE users SET pseudo = 'Renamed' WHERE id = ?").param(viewer.id()).update();
        var next = call(author, "PATCH", path, Map.of("text", "Still " + text), 200);
        assertThat(next.at("/content/mentions/0/handle").asString()).isEqualTo(viewer.pseudo());
        assertThat(next.at("/content/mentions/0/pseudo").asString()).isEqualTo("Renamed");
        assertThat(get(viewer, INBOX).get("items")).hasSize(1);
    }

    @Test
    void suggestionsStartWithBothDirectionsOfActiveFollowsEvenForAMiddleMatch() throws Exception {
        String path = "/api/social/mention-suggestions";
        var other = member("Orchid", "orchid@example.test");
        var near = member("Director", "director@example.test");
        call(author, "PUT", near.follow(), null, 200);
        call(viewer, "PUT", author.follow(), null, 200);

        assertThat(get(author, path).findValues("id").stream().map(node -> node.asLong()))
                .containsExactly(near.id(), viewer.id());
        assertThat(get(author, path + "?query=OR").findValues("id").stream().map(node -> node.asLong()))
                .containsExactly(near.id(), other.id(), neighbor.id());
        jdbc.sql("INSERT INTO social_restriction(owner_id, member_id, kind) VALUES (?, ?, 'MUTE')")
                .params(author.id(), near.id()).update();
        assertThat(get(author, path).findValues("id").stream().map(node -> node.asLong())).containsExactly(viewer.id());
    }
}
