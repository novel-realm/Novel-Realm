package com.novelrealm.module.notification.social;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;
import com.novelrealm.module.social.feed.SocialPostResponse.SocialActorResponse;

/** The author has a post, a comment under it and a message under a chapter: each is one line for all who react to it. */
class SocialInboxServicePeopleIntegrationTest extends SocialFeedControllerFixtureTest {

    private static final String FACE = "/faces/viewer.jpg";

    private Member third;
    private String post;
    private String comment;
    private String message;

    @BeforeEach
    void open() throws Exception {
        third = member("Third", "third@example.test");
        jdbc.sql("UPDATE users SET avatar_url = ? WHERE id = ?").params(FACE, viewer.id()).update();
        post = POSTS + "/" + publish(author, "post", Map.of("text", "Hello"), 201).get("id").asLong();
        comment = "/api/social/comments/" + call(author, "POST", post + "/comments", Map.of("body", "First"), 201).get("id").asLong();
        message = "/api/comments/" + jdbc.sql("""
                INSERT INTO chapter_comment(chapter_id, user_id, body, is_spoiler, created_at, updated_at)
                VALUES (?, ?, 'Under the chapter', false, now(), now()) RETURNING id
                """).params(chapter, author.id()).query(Long.class).single();
    }

    @Test
    void theOtherPersonIsNamedOnlyWhileTwoShareTheLine() throws Exception {
        react(viewer, true);
        assertEveryRouteTells(1, viewer, null);

        react(neighbor, true);
        assertEveryRouteTells(2, neighbor, new SocialActorResponse(viewer.id(), viewer.pseudo(), FACE, false));

        react(viewer, false);
        assertEveryRouteTells(1, neighbor, null);

        react(viewer, true);
        react(third, true);
        assertEveryRouteTells(3, third, null);

        react(third, false);
        assertEveryRouteTells(2, viewer, new SocialActorResponse(neighbor.id(), neighbor.pseudo(), null, false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"blocked", "blocking", "muted", "closed"})
    void whoTheRecipientNoLongerSeesIsNeitherCountedNorNamedInAnyPlace(String end) throws Exception {
        react(viewer, true);
        react(neighbor, true);
        react(third, true);

        leave(third, end);
        assertEveryRouteTells(2, viewer, new SocialActorResponse(neighbor.id(), neighbor.pseudo(), null, false));

        leave(viewer, end);
        assertEveryRouteTells(1, neighbor, null);
    }

    private void leave(Member member, String end) throws Exception {
        switch (end) {
            case "blocked" -> call(author, "PUT", "/api/me/blocks/" + member.id(), null, 204);
            case "blocking" -> call(member, "PUT", "/api/me/blocks/" + author.id(), null, 204);
            case "muted" -> call(author, "PUT", "/api/me/mutes/" + member.id(), null, 204);
            case "closed" -> call(member, "DELETE", "/api/users/me", null, 204);
            default -> throw new AssertionError(end);
        }
    }

    @Test
    void aLikeQuotesThePostToItsAuthorWhateverTheMarkAndNothingWhenItHasNoWords() throws Exception {
        call(author, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        var marked = Map.of("text", "He dies at the end", "novelId", novel, "chapterId", chapter, "spoiler", true);

        assertThat(excerptOnceLiked(POSTS + "/" + publish(author, "marked", marked, 201).get("id").asLong())).isEqualTo("He dies at the end");
        assertThat(excerptOnceLiked(publishReview("The words of the review"))).isEmpty();
    }

    private String excerptOnceLiked(String liked) throws Exception {
        call(viewer, "PUT", liked + "/reaction?reveal=true", null, 200);
        var line = get(author, INBOX).at("/items/0");
        assertThat(line.get("kind").asString()).isEqualTo("POST_LIKE");

        return line.get("excerpt").asString();
    }

    private void react(Member member, boolean active) throws Exception {
        call(member, active ? "PUT" : "DELETE", post + "/reaction", null, 200);
        call(member, "PUT", comment + "/vote", Map.of("value", 1, "active", active), 200);
        call(member, "PUT", message + "/reactions", Map.of("emoji", "🔥", "active", active), 200);
    }

    private void assertEveryRouteTells(int people, Member first, @Nullable SocialActorResponse second) throws Exception {
        var lines = get(author, INBOX).get("items");

        assertThat(lines.valueStream().map(line -> line.get("kind").asString()))
                .containsExactlyInAnyOrder("POST_LIKE", "POST_COMMENT_REACTION", "REACTION");
        assertThat(get(author, INBOX + "/alerts?after=0")).containsExactlyInAnyOrderElementsOf(lines);
        assertThat(lines).allSatisfy(line -> {
            assertThat(get(author, INBOX + "/" + line.get("id").asString())).isEqualTo(line);
            assertThat(line.get("eventCount").asInt()).isEqualTo(people);
            assertThat(line.get("actorId").asLong()).isEqualTo(first.id());
            assertThat(line.has("secondActor")).isEqualTo(second != null);
            assertThat(JsonMapper.shared().treeToValue(line.get("secondActor"), SocialActorResponse.class)).isEqualTo(second);
        });
    }
}
