package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.module.notification.social.SocialNoticeEvent;
import com.novelrealm.module.social.takedown.ReplyTakedownService;

class PostCommentNoticeGateTest extends SocialFeedControllerPublicationFixtureTest {

    private static final String COMMENTS = "/api/social/comments/";
    private static final Map<String, Object> HEART = Map.of("value", 1, "active", true);

    @Autowired private ReplyTakedownService takedowns;
    @Autowired private SocialInboxService inbox;

    @Test
    @Transactional
    void editingACommentDoesNotReadUnrelatedBellEntries() throws Exception {
        long post = publish(author, "post", recap("Read"), 201).get("id").asLong();
        String path = POSTS + "/" + post + "/comments";
        long reply = call(viewer, "POST", path, Map.of("body", "Start"), 201).get("id").asLong();
        jdbc.sql("""
                INSERT INTO social_notice(user_id, actor_id, post_id, kind, is_read)
                SELECT ?, ?, ?, 'POST_LIKE', true FROM generate_series(1, 2000)
                """).params(author.id(), neighbor.id(), post).update();
        jdbc.sql("ANALYZE social_notice").update();

        long before = noticesScanned();
        call(viewer, "PATCH", COMMENTS + reply, Map.of("body", "Edited"), 200);

        assertThat(noticesScanned() - before).isLessThan(2000L);
        assertThat(notices(author, reply)).containsExactly("POST_REPLY");
    }

    private long noticesScanned() {
        return jdbc.sql("SELECT seq_tup_read FROM pg_stat_xact_user_tables WHERE relname = 'social_notice'")
                .query(Long.class).single();
    }

    @Test
    void thePostAuthorRootAnswerMentionAndFollowersEachHearOnlyTheirStrongestNotice() throws Exception {
        var mentioned = member("Told", "told@example.test");
        var follower = member("Follower", "follower@example.test");
        var host = member("Host", "host@example.test");
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(host.id()).update();
        String path = POSTS + "/" + publish(host, "post", recap("Read"), 201).get("id").asLong() + "/comments";
        long first = call(viewer, "POST", path, Map.of("body", "Start"), 201).get("id").asLong();
        long second = call(neighbor, "POST", path, Map.of("body", "Answer", "parentId", first), 201).get("id").asLong();

        for (var recipient : List.of(host, viewer, neighbor, mentioned, follower)) {
            subscribe(recipient, "POSTS_AND_REPLIES");
        }

        var body = "@" + neighbor.pseudo() + " @Told @Host @" + viewer.pseudo();
        var request = Map.of("body", body, "parentId", second, "spoiler", true,
                "mentionedUserIds", List.of(neighbor.id(), mentioned.id(), host.id(), viewer.id()));
        long id = exchange(author, "POST", path, request, 201, "nested").get("id").asLong();
        exchange(author, "POST", path, request, 201, "nested");
        complete();

        assertThat(notices(host, id)).containsExactly("POST_REPLY");
        assertThat(notices(viewer, id)).containsExactly("POST_COMMENT_REPLY");
        assertThat(notices(neighbor, id)).containsExactly("POST_COMMENT_REPLY");
        assertThat(notices(mentioned, id)).containsExactly("POST_COMMENT_MENTION");
        assertThat(notices(follower, id)).containsExactly("FOLLOWED_REPLY");
        assertThat(notices(author, id)).isEmpty();
        assertThat(get(follower, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(get(mentioned, INBOX).at("/items/0/excerpt").isNull()).isTrue();
        assertThat(get(neighbor, INBOX).toString()).doesNotContain(body);
        assertThat(get(neighbor, "/api/notifications").get("content")).isEmpty();

        call(author, "DELETE", COMMENTS + id, null, 204);

        for (var recipient : List.of(host, viewer, neighbor, mentioned, follower)) {
            assertThat(notices(recipient, id)).isEmpty();
        }
    }

    @Test
    void aMentionOnEditTakesOverTheFollowReceiptAndTheClassicInboxNeverSeesIt() throws Exception {
        subscribe(viewer, "POSTS_AND_REPLIES");
        long post = publish(neighbor, "post", recap("Question"), 201).get("id").asLong();
        long reply = call(author, "POST", POSTS + "/" + post + "/comments", Map.of("body", "Hello"), 201).get("id").asLong();
        complete();
        var before = get(viewer, INBOX).at("/items/0");
        assertThat(before.get("kind").asString()).isEqualTo("FOLLOWED_REPLY");

        var mention = Map.of("body", "@" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()));
        call(author, "PATCH", COMMENTS + reply, mention, 200);
        var after = get(viewer, INBOX).at("/items/0");
        assertThat(notices(viewer, reply)).containsExactly("POST_COMMENT_MENTION");
        assertThat(after.get("id")).isEqualTo(before.get("id"));
        assertThat(after.get("postId").asLong()).isEqualTo(post);
        assertThat(after.get("seq").asLong()).isGreaterThan(before.get("seq").asLong());
        call(author, "PATCH", COMMENTS + reply, mention, 200);
        assertThat(get(viewer, INBOX).at("/items/0/seq")).isEqualTo(after.get("seq"));

        assertThat(android(viewer, false).get("items")).isEmpty();
        assertThat(android(viewer, false).get("unreadCount").asLong()).isZero();
        assertThat(android(viewer, true).get("items")).hasSize(1);
        assertThat(android(neighbor, false).at("/items/0/kind").asString()).isEqualTo("POST_REPLY");
        call(viewer, "PUT", INBOX + "/targets/POST_COMMENT/" + reply + "/read", null, 204);
        assertThat(get(viewer, INBOX).get("unreadCount").asLong()).isZero();

        call(author, "PATCH", COMMENTS + reply, Map.of("body", "Hello"), 200);
        assertThat(notices(viewer, reply)).isEmpty();
    }

    @Test
    void onlyTheHeartOfSomeoneElseTellsTheAuthorOfAComment() throws Exception {
        long id = commentOfTheViewer();
        String vote = COMMENTS + id + "/vote";
        String emoji = COMMENTS + id + "/reactions";

        call(viewer, "PUT", vote, HEART, 200);
        call(author, "PUT", emoji, Map.of("emoji", "🔥", "active", true), 200);
        call(neighbor, "PUT", emoji, Map.of("emoji", "🔥", "active", true), 200);
        call(neighbor, "PUT", vote, Map.of("value", -1, "active", true), 200);
        assertThat(get(viewer, emoji)).hasSize(2);
        assertThat(get(viewer, INBOX).get("unreadCount").asLong()).isZero();
        assertThat(notices(viewer, id)).isEmpty();

        call(neighbor, "PUT", vote, HEART, 200);
        var line = get(viewer, INBOX).at("/items/0");
        assertThat(line.get("kind").asString()).isEqualTo("POST_COMMENT_REACTION");
        assertThat(line.get("actorId").asLong()).isEqualTo(neighbor.id());
        assertThat(line.get("eventCount").asInt()).isOne();

        call(neighbor, "PUT", vote, HEART, 200);
        call(author, "PUT", emoji, Map.of("emoji", "😭", "active", true), 200);
        assertThat(get(viewer, INBOX).at("/items/0")).isEqualTo(line);
        call(neighbor, "PUT", vote, Map.of("value", -1, "active", true), 200);
        assertThat(notices(viewer, id)).isEmpty();
    }

    @Test
    void theHeartsOfACommentShareOneLineWithoutThoseTheAuthorMutes() throws Exception {
        long id = commentOfTheViewer();
        String vote = COMMENTS + id + "/vote";
        call(neighbor, "PUT", vote, HEART, 200);
        var first = get(viewer, INBOX).at("/items/0");
        call(author, "PUT", vote, HEART, 200);
        assertThat(get(viewer, INBOX).at("/items/0/id")).isEqualTo(first.get("id"));
        assertThat(get(viewer, INBOX).at("/items/0/seq").asLong()).isGreaterThan(first.get("seq").asLong());
        assertThat(get(viewer, INBOX).at("/items/0/eventCount").asInt()).isEqualTo(2);
        assertThat(notices(viewer, id)).hasSize(1);

        call(viewer, "PUT", "/api/me/mutes/" + neighbor.id(), null, 204);
        assertThat(get(viewer, COMMENTS + id).at("/comment/likes").asLong()).isOne();
        assertThat(get(viewer, INBOX).at("/items/0/eventCount").asInt()).isOne();
        call(author, "PUT", vote, Map.of("value", 1, "active", false), 200);
        assertThat(notices(viewer, id)).isEmpty();

        call(viewer, "DELETE", "/api/me/mutes/" + neighbor.id(), null, 204);
        assertThat(get(viewer, INBOX).at("/items/0/actorId").asLong()).isEqualTo(neighbor.id());
        call(neighbor, "PUT", vote, Map.of("value", 1, "active", false), 200);
        assertThat(notices(viewer, id)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"mutes", "blocks"})
    void theHeartOfSomeoneTheAuthorMutedOrBlockedTellsNothing(String restriction) throws Exception {
        long id = commentOfTheViewer();
        call(viewer, "PUT", "/api/me/" + restriction + "/" + neighbor.id(), null, 204);

        call(neighbor, "PUT", COMMENTS + id + "/vote", HEART, restriction.equals("blocks") ? 404 : 200);

        assertThat(jdbc.sql("SELECT count(*) FROM social_notice WHERE reply_id = ? AND user_id = ?").params(id, viewer.id())
                .query(Long.class).single()).isZero();
    }

    private long commentOfTheViewer() throws Exception {
        String path = POSTS + "/" + publish(author, "post", recap("Hello"), 201).get("id").asLong() + "/comments";

        return call(viewer, "POST", path, Map.of("body", "Comment"), 201).get("id").asLong();
    }

    @Test
    void theLastReactorCanCloseTheirAccountWithoutTakingOtherPeoplesReactionsWithThem() throws Exception {
        long id = commentOfTheViewer();
        String vote = COMMENTS + id + "/vote";
        call(author, "PUT", vote, Map.of("value", 1), 200);
        call(neighbor, "PUT", vote, Map.of("value", 1), 200);

        call(neighbor, "DELETE", "/api/users/me", null, 204);
        var remaining = get(viewer, INBOX).at("/items/0");
        assertThat(remaining.get("actorId").asLong()).isEqualTo(author.id());
        assertThat(remaining.get("eventCount").asInt()).isOne();

        call(author, "DELETE", "/api/users/me", null, 204);
        assertThat(notices(viewer, id)).isEmpty();
    }

    @Test
    void aHiddenRootWithdrawsItsThreadsLinesWhileADeletedRootLeavesTheAnswersReachable() throws Exception {
        String post = POSTS + "/" + publish(author, "post", recap("Hello"), 201).get("id").asLong();
        long root = call(neighbor, "POST", post + "/comments", Map.of("body", "Open"), 201).get("id").asLong();
        long answer = call(viewer, "POST", post + "/comments", Map.of("parentId", root, "body", "Reply"), 201).get("id").asLong();
        var notice = get(author, INBOX).at("/items/0");
        var push = new SocialNoticeEvent(author.id(), Long.parseLong(notice.get("id").asString().substring(7)),
                notice.get("seq").asLong(), notice.get("kind").asString());
        assertThat(inbox.eligible(push)).isTrue();

        assertThat(notices(neighbor, answer)).containsExactly("POST_COMMENT_REPLY");
        takedowns.hide(root);
        assertThat(notices(neighbor, answer)).isEmpty();

        assertThat(get(author, INBOX).get("items")).isEmpty();
        assertThat(inbox.eligible(push)).isFalse();
        assertThat(get(author, post).get("replyCount").asLong()).isZero();
        assertThat(get(author, post + "/comments").get("total").asLong()).isZero();
        call(author, "GET", COMMENTS + answer, null, 404);
        takedowns.restore(root);
        assertThat(inbox.eligible(push)).isTrue();
        call(neighbor, "DELETE", COMMENTS + root, null, 204);

        assertThat(inbox.eligible(push)).isTrue();
        assertThat(get(author, INBOX).get("items")).hasSize(1);
        assertThat(get(author, COMMENTS + answer).get("rootId").asLong()).isEqualTo(root);
        call(viewer, "DELETE", COMMENTS + answer, null, 204);
        assertThat(inbox.eligible(push)).isFalse();
        assertThat(get(author, post + "/comments").get("content")).isEmpty();
    }

    private List<String> notices(Member member, long id) throws Exception {
        return get(member, INBOX).get("items").valueStream().filter(row -> row.path("replyId").asLong(0) == id)
                .map(row -> row.get("kind").asString()).toList();
    }

    private JsonNode android(Member member, boolean current) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(INBOX)
                .with(user(member.email())).header("User-Agent", "okhttp/4.12.0");

        if (current) {
            request.header("X-Inbox", "2");
        }

        return JsonMapper.shared().readTree(mvc.perform(request).andReturn().getResponse().getContentAsByteArray());
    }
}
