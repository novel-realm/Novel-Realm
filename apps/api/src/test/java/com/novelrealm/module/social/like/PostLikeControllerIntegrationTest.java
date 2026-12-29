package com.novelrealm.module.social.like;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;

class PostLikeControllerIntegrationTest extends SocialFeedControllerFixtureTest {

    private static final String COMMENTS = "/api/social/comments/";

    private Member other;
    private Member last;
    private String post;
    private String comment;

    @BeforeEach
    void open() throws Exception {
        other = member("Other", "other@example.test");
        last = member("Last", "last@example.test");
        post = POSTS + "/" + publish(author, "post", Map.of("novelId", novel, "text", "Read"), 201).get("id").asLong();
        comment = COMMENTS + call(neighbor, "POST", post + "/comments", Map.of("body", "First"), 201).get("id").asLong();
    }

    @ParameterizedTest
    @ValueSource(strings = {"blocked", "blocking", "muted"})
    void whoTheReaderDoesNotSeeLeavesTheNamesAndTheTotalAsTheyLeaveTheHeart(String restriction) throws Exception {
        like(other, last, viewer);

        switch (restriction) {
            case "blocked" -> call(viewer, "PUT", "/api/me/blocks/" + other.id(), null, 204);
            case "blocking" -> call(other, "PUT", "/api/me/blocks/" + viewer.id(), null, 204);
            case "muted" -> call(viewer, "PUT", "/api/me/mutes/" + other.id(), null, 204);
            default -> throw new AssertionError(restriction);
        }

        assertThat(likers(viewer, post)).containsExactly(viewer.id(), last.id());
        assertThat(likers(viewer, comment)).containsExactly(viewer.id(), last.id());
        assertThat(total(viewer, post)).isEqualTo(get(viewer, post).get("reactionCount").asLong()).isEqualTo(2);
        assertThat(total(viewer, comment)).isEqualTo(get(viewer, comment).at("/comment/likes").asLong()).isEqualTo(2);
        assertThat(get(viewer, post + "/likes?size=1").get("totalElements").asLong()).isEqualTo(2);
        assertThat(total(last, post)).isEqualTo(3);
        assertThat(total(last, comment)).isEqualTo(3);
    }

    @Test
    void aRemovedPostOrCommentNoLongerTellsWhoLikedIt() throws Exception {
        String second = COMMENTS + call(viewer, "POST", post + "/comments", Map.of("body", "Second"), 201).get("id").asLong();
        like(other);
        call(other, "PUT", second + "/vote", Map.of("value", 1), 200);

        call(neighbor, "DELETE", comment, null, 204);
        call(viewer, "GET", comment + "/likes", null, 404);

        call(author, "DELETE", post, null, 204);
        assertThat(get(viewer, post).get("deleted").asBoolean()).isTrue();
        call(viewer, "GET", post + "/likes", null, 404);
        assertThat(likers(viewer, second)).containsExactly(other.id());
    }

    @Test
    void aPostVeiledForTheReaderKeepsItsLikersUntilTheyOpenIt() throws Exception {
        var linked = Map.of("text", "Read", "novelId", novel, "chapterId", chapter);
        post = POSTS + "/" + publish(author, "linked", linked, 201).get("id").asLong();
        comment = COMMENTS + call(neighbor, "POST", post + "/comments", Map.of("body", "First"), 201).get("id").asLong();
        like(other);
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);

        for (String place : List.of(post, comment)) {
            assertThat(call(viewer, "GET", place + "/likes", null, 403).get("code").asString()).isEqualTo("POST_DISCUSSION_HIDDEN");
            assertThat(get(viewer, place + "/likes?reveal=true").at("/content/0/userId").asLong()).isEqualTo(other.id());
        }
    }

    @Test
    void aFormerMemberStaysCountedUnderNoName() throws Exception {
        like(other);
        call(other, "DELETE", "/api/users/me", null, 204);

        for (String place : List.of(post, comment)) {
            var liker = get(viewer, place + "/likes").at("/content/0");
            assertThat(liker.get("authorDeleted").asBoolean()).isTrue();
            assertThat(liker.get("pseudo").asString()).isNotEqualTo(other.pseudo());
            assertThat(liker.get("avatarUrl").isNull()).isTrue();
        }

        assertThat(total(viewer, post)).isEqualTo(get(viewer, post).get("reactionCount").asLong()).isOne();
        assertThat(total(viewer, comment)).isEqualTo(get(viewer, comment).at("/comment/likes").asLong()).isOne();
    }

    @Test
    void theReaderComesFirstThenTheLatestHeartsOfACommentPageAfterPage() throws Exception {
        like(viewer, author, neighbor, other, last);
        call(last, "PUT", comment + "/vote", Map.of("value", -1), 200);
        dateHeartsFromTheOldest(viewer, other, author, neighbor);

        assertThat(pages(comment)).containsExactly(
                List.of(viewer.id(), neighbor.id()), List.of(author.id(), other.id()), List.of());
        var first = get(viewer, comment + "/likes?size=2");
        assertThat(first.get("totalElements").asLong()).isEqualTo(4);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.at("/content/0/mine").asBoolean()).isTrue();
        assertThat(first.at("/content/1/mine").asBoolean()).isFalse();
        assertThat(get(viewer, comment + "/likes?size=2&page=7").get("totalElements").asLong()).isEqualTo(4);
    }

    @Test
    void aHeartThatReplacesAVoteAgainstIsTheLatestOne() throws Exception {
        call(other, "PUT", comment + "/vote", Map.of("value", -1), 200);
        like(last);
        dateHeartsFromTheOldest(other, last);

        call(other, "PUT", comment + "/vote", Map.of("value", 1, "active", true), 200);

        assertThat(likers(viewer, comment)).containsExactly(other.id(), last.id());
    }

    @Test
    void theHeartsOfAPostHaveNoDateButKeepTheirPlaceFromPageToPage() throws Exception {
        like(last, viewer, other, neighbor, author);

        assertThat(pages(post)).containsExactly(
                List.of(viewer.id(), author.id()), List.of(neighbor.id(), other.id()), List.of(last.id()));
        call(viewer, "DELETE", post + "/reaction", null, 200);
        assertThat(likers(viewer, post)).containsExactly(author.id(), neighbor.id(), other.id(), last.id());
    }

    private void like(Member... members) throws Exception {
        for (Member member : members) {
            call(member, "PUT", post + "/reaction", null, 200);
            call(member, "PUT", comment + "/vote", Map.of("value", 1, "active", true), 200);
        }
    }

    private void dateHeartsFromTheOldest(Member... members) {
        for (int day = 0; day < members.length; day++) {
            jdbc.sql("UPDATE comment_vote SET created_at = timestamp '2026-12-01' + ? * interval '1 day' WHERE user_id = ?")
                    .params(day, members[day].id()).update();
        }
    }

    private List<Long> likers(Member reader, String place) throws Exception {
        return ids(get(reader, place + "/likes"));
    }

    private long total(Member reader, String place) throws Exception {
        return get(reader, place + "/likes").get("totalElements").asLong();
    }

    private List<List<Long>> pages(String place) throws Exception {
        var pages = new ArrayList<List<Long>>();

        for (int page = 0; page < 3; page++) {
            pages.add(ids(get(viewer, place + "/likes?size=2&page=" + page)));
        }

        return pages;
    }

    private static List<Long> ids(JsonNode page) {
        return page.get("content").valueStream().map(liker -> liker.get("userId").asLong()).toList();
    }
}
