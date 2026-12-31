package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class PostCommentGateTest extends SocialFeedControllerFixtureTest {

    private static final String COMMENTS = "/api/social/comments/";

    @Test
    void anInstalledClientCanStartAThreadAndReadItsLiveRepliesInOrder() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Discuss"), 201).get("id").asLong();
        long root = call(viewer, "POST", post + "/replies", Map.of("body", "First"), 201).get("id").asLong();
        long reply = call(neighbor, "POST", post + "/comments", Map.of("body", "Second", "parentId", root), 201).get("id").asLong();
        var request = Map.of("parentId", reply, "body", "@" + neighbor.pseudo(), "mentionedUserIds", List.of(neighbor.id()));
        long answer = call(viewer, "POST", post + "/comments", request, 201).get("id").asLong();

        var page = get(author, post + "/comments");
        assertThat(page.get("total").asLong()).isEqualTo(3);
        assertThat(page.get("totalElements").asLong()).isOne();
        assertThat(page.at("/content/0/removable").asBoolean()).isTrue();
        assertThat(page.at("/content/0/replies/1/id").asLong()).isEqualTo(answer);
        assertThat(page.at("/content/0/replies/1/mentions/0/userId").asLong()).isEqualTo(neighbor.id());

        var revised = call(viewer, "PATCH", COMMENTS + root, Map.of("body", "Changed"), 200);
        assertThat(revised.get("replies")).hasSize(2);
        call(viewer, "PATCH", COMMENTS + root, Map.of("body", " "), 400);
        call(author, "DELETE", post + "/replies/" + root, null, 204);
        assertThat(get(author, post + "/comments").at("/content/0/deleted").asBoolean()).isTrue();
        assertThat(get(author, post).get("replyCount").asLong()).isEqualTo(2);
        assertThat(get(viewer, post + "/replies").get("items").findValues("body").toString())
                .isEqualTo("[\"@" + neighbor.pseudo() + "\", \"Second\"]");
        call(viewer, "DELETE", COMMENTS + reply, null, 404);
    }

    @Test
    void aReplyRetriedAfterUpgradingToThreadsKeepsTheOriginalReceipt() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong();
        var words = Map.of("body", "First");
        long id = exchange(viewer, "POST", post + "/replies", words, 201, "old-reply").get("id").asLong();
        String path = post + "/comments";

        assertThat(exchange(viewer, "POST", path, words, 201, "old-reply").get("id").asLong()).isEqualTo(id);
        exchange(viewer, "POST", path, Map.of("body", "Changed"), 409, "old-reply");
        exchange(viewer, "POST", path, Map.of("body", "First", "spoiler", true), 409, "old-reply");
        assertThat(get(viewer, path).get("total").asLong()).isOne();

        call(viewer, "DELETE", COMMENTS + id, null, 204);
        exchange(viewer, "POST", path, words, 410, "old-reply");
    }

    @Test
    void aDelayedFlatReplyCannotDuplicateTheRetryThatReachedTheThreadFirst() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong();
        var words = Map.of("body", "First");
        long id = exchange(viewer, "POST", post + "/comments", words, 201, "late").get("id").asLong();

        var reply = exchange(viewer, "POST", post + "/replies", words, 201, "late");

        assertThat(reply.get("id").asLong()).isEqualTo(id);
        assertThat(get(viewer, post + "/comments").get("total").asLong()).isOne();
        exchange(viewer, "POST", post + "/replies", Map.of("body", "Changed"), 409, "late");

        call(viewer, "DELETE", COMMENTS + id, null, 204);
        exchange(viewer, "POST", post + "/replies", words, 410, "late");
    }

    @Test
    void anOfflineRetryFindsTheEditedCommentUntilWithdrawal() throws Exception {
        String path = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong() + "/comments";
        var first = Map.of("body", "Draft");
        long id = exchange(viewer, "POST", path, first, 201, "once").get("id").asLong();
        var edited = call(viewer, "PATCH", COMMENTS + id, Map.of("body", "Revision", "spoiler", true), 200);
        assertThat(edited.get("edited").asBoolean()).isTrue();
        assertThat(edited.get("spoiler").asBoolean()).isTrue();

        assertThat(exchange(viewer, "POST", path, first, 201, "once").get("body").asString()).isEqualTo("Revision");
        exchange(viewer, "POST", path, Map.of("body", "Another"), 409, "once");
        assertThat(get(author, path).get("total").asLong()).isOne();
        assertThat(get(author, INBOX).at("/items/0/excerpt").isNull()).isTrue();

        call(viewer, "DELETE", COMMENTS + id, null, 204);
        exchange(viewer, "POST", path, first, 410, "once");
        assertThat(get(author, INBOX).get("items")).isEmpty();
    }

    @Test
    void twoEditsCannotMixOneMembersTextWithTheOtherMentionOrSpoilerFlag() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Read"), 201).get("id").asLong();
        long id = call(viewer, "POST", post + "/comments", Map.of("body", "First"), 201).get("id").asLong();
        var start = new CyclicBarrier(2);

        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            var left = threads.submit(() -> edit(start, id, neighbor, true));
            var right = threads.submit(() -> edit(start, id, author, false));

            assertThat(left.get(10, TimeUnit.SECONDS).get("body").asString()).isEqualTo("@" + neighbor.pseudo());
            assertThat(right.get(10, TimeUnit.SECONDS).get("body").asString()).isEqualTo("@" + author.pseudo());
        }

        var saved = get(viewer, COMMENTS + id).get("comment");
        Member mentioned = saved.get("spoiler").asBoolean() ? neighbor : author;
        assertThat(saved.get("body").asString()).isEqualTo("@" + mentioned.pseudo());
        assertThat(saved.get("mentions")).hasSize(1);
        assertThat(saved.at("/mentions/0/userId").asLong()).isEqualTo(mentioned.id());
        assertThat(get(author, INBOX).get("items")).hasSize(1);
        assertThat(get(neighbor, INBOX).get("items")).hasSize(mentioned.equals(neighbor) ? 1 : 0);
    }

    private JsonNode edit(CyclicBarrier start, long id, Member mentioned, boolean mark) throws Exception {
        var request = Map.of("body", "@" + mentioned.pseudo(), "mentionedUserIds", List.of(mentioned.id()), "spoiler", mark);
        start.await(5, TimeUnit.SECONDS);

        return call(viewer, "PATCH", COMMENTS + id, request, 200);
    }

    @Test
    void theChapterGateAndTheThreadMarkAlsoProtectRepliesOutsideTheThread() throws Exception {
        var linked = Map.of("text", "Read", "novelId", novel, "chapterId", chapter);
        String post = POSTS + "/" + publish(author, "post", linked, 201).get("id").asLong();
        call(viewer, "PATCH", PREFERENCES, Map.of("spoilers", "ALWAYS"), 200);
        var marked = Map.of("body", "Ending", "spoiler", true);
        long id = call(neighbor, "POST", post + "/comments", marked, 201).get("id").asLong();

        call(viewer, "GET", post + "/comments", null, 403);
        call(viewer, "GET", COMMENTS + id, null, 403);
        call(viewer, "POST", post + "/comments", marked, 403);
        call(viewer, "GET", post + "/mention-suggestions", null, 403);
        var revealed = get(viewer, COMMENTS + id + "?reveal=true").get("comment");
        assertThat(revealed.get("body").asString()).isEqualTo("Ending");
        assertThat(revealed.get("spoiler").asBoolean()).isTrue();
        assertThat(get(author, post + "/replies").toString()).doesNotContain("Ending");
        assertThat(get(neighbor, post + "/replies").at("/items/0/body").asString()).isEqualTo("Ending");

        call(viewer, "POST", post + "/comments?reveal=true", Map.of("parentId", id, "body", "Answer"), 201);
        var page = get(viewer, post + "/comments?reveal=true");
        var answer = page.at("/content/0/replies/0");
        assertThat(answer.get("spoiler").asBoolean()).isTrue();
        assertThat(answer.get("ownSpoiler").asBoolean()).isFalse();
        assertThat(get(author, COMMENTS + answer.get("id").asLong()).at("/comment/spoiler").asBoolean()).isTrue();
        assertThat(get(author, post + "/replies").toString()).doesNotContain("Answer");
        assertThat(get(author, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(get(author, INBOX).toString()).doesNotContain("Ending", "Answer");
    }

    @Test
    void aGifNeedsAProviderAndAnInstalledAppGetsASingleReadableLine() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Animation"), 201).get("id").asLong();
        call(viewer, "POST", post + "/comments", Map.of("body", " "), 400);
        call(viewer, "POST", post + "/comments", Map.of("gifUrl", "https://example.org/image.gif"), 400);
        var gif = Map.of("gifUrl", "https://media.klipy.com/pick.gif", "gifId", "pick", "gifWidth", 320, "gifHeight", 180);
        var sent = call(viewer, "POST", post + "/comments", gif, 201);

        assertThat(sent.get("gifId").asString()).isEqualTo("pick");
        assertThat(sent.get("gifPreviewUrl").asString()).isEqualTo(gif.get("gifUrl"));
        assertThat(get(author, post + "/replies").at("/items/0/body").asString()).isEqualTo("GIF");
        assertThat(get(author, post + "/comments").at("/content/0/gifWidth").asInt()).isEqualTo(320);
        assertThat(get(author, INBOX).at("/items/0/excerpt").asString()).isEqualTo("GIF");

        var edited = call(viewer, "PATCH", COMMENTS + sent.get("id").asLong(), Map.of("body", "", "spoiler", true), 200);
        assertThat(edited.get("spoiler").asBoolean()).isTrue();
        assertThat(edited.get("gifId").asString()).isEqualTo("pick");
        assertThat(get(author, INBOX).at("/items/0/excerpt").isNull()).isTrue();
    }

    @Test
    void submissionLimitsAreSharedWithOldRepliesAndReplaysDoNotSpendAnotherSlot() throws Exception {
        String post = POSTS + "/" + publish(author, "limits", recap("Rules"), 201).get("id").asLong();
        var body = Map.of("body", "Hello");
        Member newcomer = member("Newcomer", "new@example.test");
        var refused = call(newcomer, "POST", post + "/comments", body, 403);
        assertThat(refused.get("code").asString()).isEqualTo("COMMUNITY_TERMS_REQUIRED");

        long id = exchange(viewer, "POST", post + "/replies", body, 201, "old").get("id").asLong();
        jdbc.sql("UPDATE community_usage SET used = 10000 WHERE user_id = ? AND action = 'COMMENT'").param(viewer.id()).update();

        assertThat(exchange(viewer, "POST", post + "/replies", body, 201, "old").get("id").asLong()).isEqualTo(id);
        call(viewer, "POST", post + "/comments", body, 429);
        call(viewer, "PATCH", COMMENTS + id, Map.of("body", "Too soon"), 429);
        assertThat(get(viewer, COMMENTS + id).at("/comment/body").asString()).isEqualTo("Hello");
    }

    @Test
    void recentAndDiscussedLocateTheSameAnswerAmongFiveThousandMessages() throws Exception {
        long post = publish(author, "many", recap("Book club"), 201).get("id").asLong();
        String path = POSTS + "/" + post + "/comments";
        long root = call(viewer, "POST", path, Map.of("body", "First"), 201).get("id").asLong();
        long answer = call(author, "POST", path, Map.of("body", "Second", "parentId", root), 201).get("id").asLong();
        jdbc.sql("""
                INSERT INTO social_reply(post_id, author_id, body, legacy_private)
                SELECT ?, ?, 'Other ' || n, false FROM generate_series(1, 4998) n
                """).params(post, author.id()).update();

        var page = get(viewer, path + "?size=200");
        assertThat(page.get("content")).hasSize(50);
        assertThat(page.get("total").asLong()).isEqualTo(5000);
        assertThat(page.get("totalElements").asLong()).isEqualTo(4999);
        assertThat(page.get("totalPages").asInt()).isEqualTo(100);
        assertThat(get(viewer, POSTS + "/" + post).get("replyCount").asLong()).isEqualTo(5000);
        var located = get(viewer, COMMENTS + answer + "?size=50");
        assertThat(located.get("page").asInt()).isEqualTo(99);
        assertThat(located.get("rootId").asLong()).isEqualTo(root);
        assertThat(located.at("/comment/id").asLong()).isEqualTo(answer);

        var last = get(viewer, path + "?size=50&page=99");
        assertThat(last.has("total")).isFalse();
        assertThat(last.at("/content/48/replies/0/id").asLong()).isEqualTo(answer);
        assertThat(get(viewer, path + "?sort=discussed").at("/content/0/id").asLong()).isEqualTo(root);
        assertThat(get(viewer, COMMENTS + answer + "?sort=discussed").get("page").asInt()).isZero();
        assertThat(get(viewer, path + "?page=800").get("content")).isEmpty();
    }
}
