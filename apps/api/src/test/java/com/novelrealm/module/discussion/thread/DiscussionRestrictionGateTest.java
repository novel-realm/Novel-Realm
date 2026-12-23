package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;

/**
 * What a block and a mute hide in the discussions of a chapter and of its passages, read and written through the API
 * on a real database: Alice blocks or mutes Bob, Carol stands by.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class DiscussionRestrictionGateTest {

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String FIRE = "🔥";
    /** The hash of the block the passages stand on, as the app sends it. */
    private static final String HASH = BlockHashes.of("The opening line");

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private Member alice;
    private Member bob;
    private Member carol;
    private long novel;
    private long chapter;
    private long aliceRoot;
    private long bobRoot;

    @BeforeEach
    void writeTheDiscussion() throws Exception {
        alice = member("Alice");
        bob = member("Bob");
        carol = member("Carol");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Book', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'Title', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();

        aliceRoot = comment(alice, null);
        bobRoot = comment(bob, null);
        comment(bob, aliceRoot);
        comment(carol, bobRoot);
        call(bob, "PUT", "/api/comments/" + aliceRoot + "/reactions", Map.of("emoji", FIRE), 200);
        call(bob, "PUT", "/api/comments/" + aliceRoot + "/vote", Map.of("value", 1), 200);
        passageComment(bob);
        call(bob, "PUT", "/api/chapters/" + chapter + "/passages/reactions",
                Map.of("blockIndex", 0, "textHash", HASH, "emoji", FIRE), 200);
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
    }

    @Test
    void aBlockHidesEachMembersMessagesFeedbackAndCountsFromTheOtherButNotFromABystander() throws Exception {
        call(alice, "PUT", "/api/me/blocks/" + bob.id(), null, 204);

        JsonNode aliceThreads = threads(alice);
        assertThat(rootIds(aliceThreads)).containsExactly(aliceRoot);
        assertThat(aliceThreads.at("/content/0/replies").size()).isZero();
        assertThat(aliceThreads.at("/content/0/likes").asLong()).isZero();
        assertThat(aliceThreads.at("/content/0/reactions").size()).isZero();
        assertThat(aliceThreads.get("totalElements").asLong()).isEqualTo(1);
        assertThat(count(alice)).isEqualTo(1);
        assertThat(call(alice, "GET", "/api/comments/" + aliceRoot + "/reactions", null, 200).size()).isZero();
        assertThat(call(alice, "GET", passage(), null, 200).size()).isZero();
        assertThat(call(alice, "GET", "/api/chapters/" + chapter + "/activity", null, 200).get("blocks").size()).isZero();

        JsonNode bobThreads = threads(bob);
        assertThat(rootIds(bobThreads)).containsExactly(bobRoot);
        assertThat(bobThreads.at("/content/0/replies").size()).isEqualTo(1);
        assertThat(count(bob)).isEqualTo(2);

        assertThat(rootIds(threads(carol))).containsExactly(bobRoot, aliceRoot);
        assertThat(count(carol)).isEqualTo(4);
        assertThat(call(carol, "GET", "/api/chapters/" + chapter + "/activity", null, 200).at("/blocks/0/commentCount")
                .asLong()).isEqualTo(1);
    }

    @Test
    void aBlockedMemberCanNeitherReplyNorReactNorVoteOnTheMessagesOfTheBlocker() throws Exception {
        call(alice, "PUT", "/api/me/blocks/" + bob.id(), null, 204);
        outlastTheFloodLimit();

        call(bob, "POST", "/api/chapters/" + chapter + "/comments", Map.of("body", "Again", "parentId", aliceRoot), 404);
        call(bob, "PUT", "/api/comments/" + aliceRoot + "/reactions", Map.of("emoji", "❤️"), 404);
        call(bob, "PUT", "/api/comments/" + aliceRoot + "/vote", Map.of("value", -1), 404);
        call(alice, "PUT", "/api/comments/" + bobRoot + "/vote", Map.of("value", 1), 404);
        call(carol, "PUT", "/api/comments/" + aliceRoot + "/vote", Map.of("value", 1), 200);
    }

    @Test
    void aPrivateProfileAndAMemberReportKeepReviewsAndDiscussionVisibleAtTheirSource() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        call(bob, "PATCH", "/api/me/social-preferences", Map.of("privateProfile", true), 200);
        call(bob, "PUT", reviews, Map.of("body", "Worth reading", "rating", 5), 200);
        call(alice, "POST", "/api/members/" + bob.id() + "/reports", Map.of("reasonCode", "SPAM"), 204);

        assertThat(rootIds(threads(alice))).containsExactly(bobRoot, aliceRoot);
        assertThat(call(alice, "GET", passage(), null, 200).get(0).get("body").asString()).isEqualTo("Note");
        assertThat(call(alice, "GET", reviews, null, 200).at("/content/0/userId").asLong()).isEqualTo(bob.id());
        call(alice, "GET", "/api/members/" + bob.id() + "/comments", null, 404);

        call(alice, "PUT", "/api/me/mutes/" + bob.id(), null, 204);
        assertThat(rootIds(threads(alice))).containsExactly(aliceRoot);
        assertThat(call(alice, "GET", passage(), null, 200).size()).isZero();
        assertThat(call(alice, "GET", reviews, null, 200).get("totalElements").asLong()).isZero();
    }

    @Test
    void aReportedCommentLeavesItsReporterWithTheThreadItOpenedAndNobodyElse() throws Exception {
        long note = call(alice, "GET", passage(), null, 200).at("/0/id").asLong();
        long reply = threads(alice).at("/content/1/replies/0/id").asLong();
        comment(alice, bobRoot);
        assertThat(count(alice)).isEqualTo(5);
        assertThat(bell(alice)).contains(reply);

        report(alice, "CHAPTER_COMMENT", reply);
        assertThat(threads(alice).at("/content/1/replies").size()).isZero();
        assertThat(count(alice)).isEqualTo(4);
        assertThat(bell(alice)).doesNotContain(reply);

        report(alice, "CHAPTER_COMMENT", bobRoot);
        report(alice, "PASSAGE_COMMENT", note);
        report(alice, "PASSAGE_COMMENT", note);
        jdbc.sql("UPDATE social_report SET reviewed_at = now() WHERE reporter_id = ? AND target_id = ?")
                .params(alice.id(), bobRoot).update();
        assertThat(rootIds(threads(alice))).containsExactly(aliceRoot);
        assertThat(threads(alice).get("totalElements").asLong()).isEqualTo(1);
        assertThat(count(alice)).isEqualTo(1);
        assertThat(call(alice, "GET", "/api/novels/" + novel + "/comment-counts", null, 200).get(String.valueOf(chapter))
                .asLong()).isEqualTo(1);
        assertThat(call(alice, "GET", passage(), null, 200).size()).isZero();
        assertThat(call(alice, "GET", "/api/chapters/" + chapter + "/activity", null, 200).at("/blocks/0/commentCount")
                .asLong()).isZero();

        assertThat(rootIds(threads(carol))).containsExactly(bobRoot, aliceRoot);
        assertThat(count(bob)).isEqualTo(5);
        assertThat(call(carol, "GET", passage(), null, 200).size()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT kind FROM social_report WHERE reporter_id = ? AND reviewed_at IS NULL ORDER BY kind")
                .param(alice.id()).query(String.class).list()).containsExactly("CHAPTER_COMMENT", "PASSAGE_COMMENT");
    }

    @Test
    void aReportedReviewLeavesItsReporterWithThePostThatSharesIt() throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        call(bob, "PUT", reviews, Map.of("body", "Worth reading", "rating", 5), 200);
        long review = call(alice, "GET", reviews, null, 200).at("/content/0/id").asLong();
        long post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, review_id)
                VALUES (?, 'REVIEW', ?, ?) RETURNING id
                """).params(bob.id(), novel, review).query(Long.class).single();
        call(alice, "GET", "/api/social/posts/" + post, null, 200);

        report(alice, "REVIEW", review);

        assertThat(call(alice, "GET", reviews, null, 200).get("totalElements").asLong()).isZero();
        call(alice, "GET", "/api/social/posts/" + post, null, 404);
        assertThat(call(carol, "GET", reviews, null, 200).get("totalElements").asLong()).isEqualTo(1);
        call(carol, "GET", "/api/social/posts/" + post, null, 200);
    }

    @Test
    void aMuteHidesTheMutedMemberFromTheMuterOnlyAndRestrictsNothing() throws Exception {
        call(alice, "PUT", "/api/me/mutes/" + bob.id(), null, 204);
        outlastTheFloodLimit();

        assertThat(rootIds(threads(alice))).containsExactly(aliceRoot);
        assertThat(rootIds(threads(bob))).containsExactly(bobRoot, aliceRoot);
        call(bob, "POST", "/api/chapters/" + chapter + "/comments", Map.of("body", "Still here", "parentId", aliceRoot), 201);
        assertThat(threads(alice).at("/content/0/replies").size()).isZero();
    }

    @Test
    void closingAnAccountKeepsItsDiscussionsAndFeedbackWithoutReopeningBlockedThreads() throws Exception {
        call(bob, "PUT", "/api/me/blocks/" + alice.id(), null, 204);
        call(bob, "DELETE", "/api/users/me", null, 204);

        JsonNode messages = threads(carol).get("content");
        assertThat(messages.at("/0/id").asLong()).isEqualTo(bobRoot);
        assertThat(messages.at("/0/authorDeleted").asBoolean()).isTrue();
        assertThat(messages.at("/0/deleted").asBoolean()).isFalse();
        assertThat(messages.at("/0/body").asString()).isEqualTo("Message");
        assertThat(messages.at("/0/replies/0/body").asString()).isEqualTo("Reply");
        assertThat(messages.at("/1/replies/0/authorDeleted").asBoolean()).isTrue();
        assertThat(messages.at("/1/likes").asLong()).isEqualTo(1);
        assertThat(messages.at("/1/reactions/0/count").asLong()).isEqualTo(1);
        JsonNode reactor = call(carol, "GET", "/api/comments/" + aliceRoot + "/reactions", null, 200).get(0);
        assertThat(reactor.get("authorDeleted").asBoolean()).isTrue();
        JsonNode note = call(carol, "GET", passage(), null, 200).get(0);
        assertThat(note.get("authorDeleted").asBoolean()).isTrue();
        assertThat(note.get("body").asString()).isEqualTo("Note");

        assertThat(rootIds(threads(alice))).containsExactly(aliceRoot);
        assertThat(call(alice, "GET", passage(), null, 200).size()).isZero();
        comment(carol, bobRoot);
        assertThat(threads(carol).at("/content/0/replies").size()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT count(*) FROM notification WHERE user_id = ?").param(bob.id())
                .query(Long.class).single()).isZero();
    }

    @Test
    void closingAnAccountClearsItsFavouritesAndMentionsWhileKeepingTheWritersWords() throws Exception {
        jdbc.sql("""
                INSERT INTO gif_favorite(user_id, gif_id, url, preview_url, width, height)
                VALUES (?, 'gift', 'animation', 'still', 40, 40), (?, 'gift', 'animation', 'still', 40, 40)
                """).params(bob.id(), carol.id()).update();
        String path = "/api/chapters/" + chapter + "/comments";
        String text = "Hello @" + bob.pseudo() + " @" + carol.pseudo();
        var greeting = Map.of("body", text, "mentionedUserIds", List.of(bob.id(), carol.id()));
        JsonNode sent = call(alice, "POST", path, greeting, 201);
        assertThat(sent.get("mentions").size()).isEqualTo(2);

        call(bob, "DELETE", "/api/users/me", null, 204);

        JsonNode message = threads(alice).at("/content/0");
        assertThat(message.get("body").asString()).isEqualTo(text);
        assertThat(message.get("mentions").size()).isEqualTo(1);
        assertThat(message.at("/mentions/0/userId").asLong()).isEqualTo(carol.id());
        assertThat(jdbc.sql("SELECT user_id FROM gif_favorite WHERE user_id IN (?, ?)")
                .params(bob.id(), carol.id()).query(Long.class).list()).containsExactly(carol.id());
        assertThat(jdbc.sql("SELECT mentioned_user_id FROM comment_mention WHERE source_kind = 'CHAPTER_COMMENT' AND source_id = ?")
                .param(sent.get("id").asLong()).query(Long.class).list()).containsExactly(carol.id());

        var stale = Map.of("body", "Hi @" + bob.pseudo(), "mentionedUserIds", List.of(bob.id()));
        assertThat(call(carol, "POST", path, stale, 201).get("mentions").size()).isZero();
    }

    @Test
    void editsReplaceMentionsWithoutRingingTwiceForAReplyOrARestoredMention() throws Exception {
        long reply = comment(alice, bobRoot);
        String path = "/api/comments/" + reply;
        var edit = Map.of("body", "Hi @" + bob.pseudo() + " @" + carol.pseudo(),
                "mentionedUserIds", List.of(bob.id(), carol.id(), carol.id()));

        assertThat(call(alice, "PATCH", path, edit, 200).get("mentions").size()).isEqualTo(2);
        var legacy = Map.of("body", "Just @" + carol.pseudo());
        JsonNode kept = call(alice, "PATCH", path, legacy, 200).get("mentions");
        assertThat(kept.size()).isOne();
        assertThat(kept.at("/0/userId").asLong()).isEqualTo(carol.id());
        assertThat(call(alice, "PATCH", path, Map.of("body", "Nobody"), 200).get("mentions").size()).isZero();
        call(alice, "PATCH", path, edit, 200);
        call(alice, "PATCH", path, edit, 200);

        assertThat(jdbc.sql("""
                SELECT type FROM notification WHERE comment_kind = 'CHAPTER_COMMENT' AND comment_id = ?
                ORDER BY user_id
                """).param(reply).query(String.class).list()).containsExactly("COMMENT_REPLY", "MENTION");
    }

    @Test
    void chapterRetriesBypassTheFloodLimitOnlyForTheOriginalRequest() throws Exception {
        String path = "/api/chapters/" + chapter + "/comments";
        var body = Map.of("body", "Once", "parentId", bobRoot);
        long first = keyed(path, body, 201).get("id").asLong();

        assertThat(keyed(path, body, 201).get("id").asLong()).isEqualTo(first);
        keyed(path, Map.of("body", "Changed"), 409);
        jdbc.sql("UPDATE community_usage SET used = 120 WHERE user_id = ? AND action = 'COMMENT'").param(alice.id()).update();
        call(alice, "POST", path, body, 429);
        outlastTheFloodLimit();
        assertThat(keyed(path, body, 201).get("id").asLong()).isEqualTo(first);
        assertThat(count(alice)).isEqualTo(5);

        call(alice, "DELETE", "/api/comments/" + first, null, 204);
        keyed(path, body, 410);
        assertThat(count(alice)).isEqualTo(4);
    }

    @Test
    void passageAndChapterRetriesUseIndependentKeysAndNeverReviveDeletedComments() throws Exception {
        String path = "/api/chapters/" + chapter + "/passages/comments";
        var body = Map.of("blockIndex", 0, "textHash", HASH, "body", "Only once");
        keyed("/api/chapters/" + chapter + "/comments", Map.of("body", "Same key"), 201);
        long first = keyed(path, body, 201).get("id").asLong();

        assertThat(keyed(path, body, 201).get("id").asLong()).isEqualTo(first);
        assertThat(call(alice, "GET", passage(), null, 200).size()).isEqualTo(2);
        keyed(path, Map.of("blockIndex", 1, "textHash", HASH, "body", "Only once"), 409);

        call(alice, "DELETE", "/api/passages/annotations/" + first, null, 204);
        keyed(path, body, 410);
    }

    @Test
    void aFeedReplyRetriesOnlyWhereItsAuthorStillHasAccess() throws Exception {
        long post = jdbc.sql("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Note') RETURNING id")
                .param(bob.id()).query(Long.class).single();
        String path = "/api/social/posts/" + post + "/replies";
        var body = Map.of("body", "Once");
        long first = keyed(path, body, 201).get("id").asLong();

        assertThat(keyed(path, body, 201).get("id").asLong()).isEqualTo(first);
        assertThat(call(alice, "GET", path, null, 200).get("items").size()).isEqualTo(1);
        keyed(path, Map.of("body", "Other"), 409);
        call(alice, "DELETE", path + "/" + first, null, 204);
        keyed(path, body, 410);

        call(bob, "PUT", "/api/me/blocks/" + alice.id(), null, 204);
        keyed(path, body, 404);
    }

    @Test
    void theSameKeyForAnotherAccountIsIndependentAndClosingOneForgetsOnlyItsReceipts() throws Exception {
        String path = "/api/chapters/" + chapter + "/comments";
        var body = Map.of("body", "Here");
        long first = keyed(path, body, 201).get("id").asLong();
        long second = keyed(carol, path, body, 201).get("id").asLong();

        assertThat(first).isNotEqualTo(second);
        call(alice, "DELETE", "/api/users/me", null, 204);
        assertThat(jdbc.sql("SELECT author_id FROM creation_receipt WHERE author_id IN (?, ?)")
                .params(alice.id(), carol.id()).query(Long.class).list()).containsExactly(carol.id());
        assertThat(keyed(carol, path, body, 201).get("id").asLong()).isEqualTo(second);
    }

    private JsonNode keyed(String path, Object body, int expected) throws Exception {
        return keyed(alice, path, body, expected);
    }

    private JsonNode keyed(Member author, String path, Object body, int expected) throws Exception {
        var builder = request(HttpMethod.POST, path).with(user(author.email())).header("Idempotency-Key", "same")
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));

        return JSON.readTree(mvc.perform(builder).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsByteArray());
    }

    private long comment(Member author, @Nullable Long parentId) throws Exception {
        var body = parentId == null ? Map.of("body", "Message") : Map.of("body", "Reply", "parentId", parentId);
        long id = call(author, "POST", "/api/chapters/" + chapter + "/comments", body, 201).get("id").asLong();

        // Each author writes more than once here: the flood limit counts from the time of the last message.
        jdbc.sql("UPDATE chapter_comment SET created_at = created_at - interval '1 minute' WHERE id = ?").param(id).update();

        return id;
    }

    private void report(Member reader, String kind, long target) throws Exception {
        call(reader, "POST", "/api/community/" + kind + "/" + target + "/reports", Map.of("reasonCode", "SPAM"), 204);
    }

    /** The comments the lines of the bell are about, as its unread count goes through the same rule. */
    private List<Long> bell(Member reader) {
        return jdbc.sql("""
                SELECT comment_id FROM notification
                WHERE user_id = ? AND notification_listed(id, user_id, actor_id, type, comment_kind, comment_id)
                """).param(reader.id()).query((row, index) -> row.getLong("comment_id")).list();
    }

    private void outlastTheFloodLimit() {
        jdbc.sql("UPDATE chapter_comment SET created_at = created_at - interval '1 minute' WHERE chapter_id = ?")
                .param(chapter).update();
    }

    private void passageComment(Member author) throws Exception {
        call(author, "POST", "/api/chapters/" + chapter + "/passages/comments",
                Map.of("blockIndex", 0, "textHash", HASH, "body", "Note"), 201);
    }

    private String passage() {
        return "/api/chapters/" + chapter + "/passages/0/comments?hash=" + HASH;
    }

    private JsonNode threads(Member reader) throws Exception {
        return call(reader, "GET", "/api/chapters/" + chapter + "/comments", null, 200);
    }

    private long count(Member reader) throws Exception {
        return call(reader, "GET", "/api/chapters/" + chapter + "/comments/count", null, 200).get("count").asLong();
    }

    private static List<Long> rootIds(JsonNode threads) {
        return StreamSupport.stream(threads.get("content").spliterator(), false).map(root -> root.get("id").asLong()).toList();
    }

    private JsonNode call(Member member, String method, String path, @Nullable Object body, int expected)
            throws Exception {
        var builder = request(HttpMethod.valueOf(method), path).with(user(member.email()));

        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));
        }

        String response = mvc.perform(builder).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    private Member member(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(id).update();

        return new Member(id, email, pseudo);
    }

    private record Member(long id, String email, String pseudo) {}
}
