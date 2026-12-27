package com.novelrealm.module.account.supervision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import jakarta.persistence.EntityManager;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;

/** What a suspension closes and leaves open, route by route, on the content the member left before it. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
@Transactional
public class SuspendedMemberGateTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager entities;
    @Autowired private MemberSuspensionService suspensions;

    private final Map<String, Long> ids = new HashMap<>();
    private MemberApi api;
    private long member;

    @BeforeEach
    void suspendAMemberWhoWrote() {
        var rows = new Rows(jdbc);
        api = new MemberApi(mvc, jdbc, entities);
        member = rows.member("Suspended", 30);
        long peer = rows.member("Peer", 30);
        long novel = rows.novel("Lantern City", "chikari", 3);
        long chapter = rows.chapter(novel, 1);
        api.acceptTerms(member);
        api.acceptTerms(peer);

        ids.putAll(Map.of("peer", peer, "novel", novel, "chapter", chapter));
        ids.put("comment", rows.comments(member, chapter, "Mine", 3));
        ids.put("peerComment", rows.comments(peer, chapter, "Theirs", 3));
        leaveFeedback(peer, novel);
        publishPosts(peer, novel, chapter);
        openConversations(peer, rows.member("Requester", 30));

        suspensions.suspend(member, ReportReason.HARASSMENT, SuspensionLengthType.SEVEN_DAYS);
    }

    private void leaveFeedback(long peer, long novel) {
        jdbc.sql("""
                INSERT INTO comment_reaction(source_kind, source_id, user_id, emoji, created_at)
                VALUES ('CHAPTER_COMMENT', ?, ?, '🔥', now())
                """).params(id("peerComment"), member).update();
        jdbc.sql("INSERT INTO review(user_id, novel_id, rating, body, created_at, updated_at) VALUES (?, ?, 4, 'Good', now(), now())")
                .params(member, novel).update();
        jdbc.sql("INSERT INTO social_follow(follower_id, followed_id, status) VALUES (?, ?, 'FOLLOWING')")
                .params(member, peer).update();
    }

    private void publishPosts(long peer, long novel, long chapter) {
        ids.put("privateQuote", quote(chapter, 0));
        ids.put("quote", quote(chapter, 1));
        ids.put("quotePost", insert("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id) VALUES (?, 'QUOTE', ?, ?, ?) RETURNING id
                """, member, novel, chapter, id("quote")));
        ids.put("post", insert("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Mine') RETURNING id", member));
        ids.put("peerPost", insert("INSERT INTO social_post(author_id, kind, body) VALUES (?, 'NOTE', 'Theirs') RETURNING id", peer));
        ids.put("reply", insert("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Mine') RETURNING id",
                id("peerPost"), member));
        ids.put("peerReply", insert("INSERT INTO social_reply(post_id, author_id, body) VALUES (?, ?, 'Theirs') RETURNING id",
                id("post"), peer));
    }

    private void openConversations(long peer, long requester) {
        ids.put("requester", requester);
        ids.put("chat", conversation(peer, "ACTIVE"));
        ids.put("request", conversation(requester, "REQUEST"));
        ids.put("message", insert("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body)
                VALUES (?, ?, gen_random_uuid(), repeat('0', 64), 'TEXT', 'Mine') RETURNING id
                """, id("chat"), member));
        jdbc.sql("UPDATE social_preference SET private_profile = true, share_library = true WHERE user_id = ?").param(member).update();
        jdbc.sql("INSERT INTO social_follow(follower_id, followed_id, status) VALUES (?, ?, 'REQUESTED')")
                .params(requester, member).update();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            PATCH  | /api/users/me                                    | {"pseudo": "Someone else"}
            PATCH  | /api/users/me                                    | {"bio": "Something else"}
            POST   | /api/chapters/{chapter}/comments                 | {"body": "Another"}
            PATCH  | /api/comments/{comment}                          | {"body": "Rewritten"}
            PUT    | /api/comments/{peerComment}/reactions            | {"emoji": "👍"}
            PUT    | /api/comments/{peerComment}/vote                 | {"value": -1}
            PUT    | /api/novels/{novel}/reviews                      | {"rating": 1, "body": "Rewritten"}
            PUT    | /api/quotes/{quote}/spoiler                      |
            POST   | /api/social/posts/{peerPost}/replies             | {"body": "Another"}
            PUT    | /api/social/posts/{peerPost}/reaction            |
            DELETE | /api/social/posts/{post}/replies/{peerReply}     |
            POST   | /api/social/posts/{peerPost}/comments            | {"body": "Another"}
            PATCH  | /api/social/comments/{reply}                     | {"body": "Edited"}
            DELETE | /api/social/comments/{peerReply}                 |
            PUT    | /api/me/following/{requester}                    |
            PUT    | /api/me/follow-requests/{requester}/accept       |
            PUT    | /api/me/pinned-post                              | {"postId": {quotePost}}
            PATCH  | /api/me/social-preferences                       | {"privateProfile": false}
            PATCH  | /api/me/social-preferences                       | {"showcaseNovelIds": [{novel}]}
            PATCH  | /api/messaging/conversations/{chat}/messages/{message} | {"text": "Rewritten"}
            PUT    | /api/messaging/conversations/{chat}/messages/{message}/reaction | {"emoji": "👍"}
            PUT    | /api/messaging/conversations/{chat}/typing       | {"typing": true}
            PUT    | /api/messaging/conversations/{request}/accept    |
            """)
    void whatOthersWouldReadIsRefused(String method, String path, @Nullable String body) throws Exception {
        var answer = send(method, path, body);

        assertThat(answer.status()).as(answer.body()).isEqualTo(403);
        assertThat(answer.json().get("code").asString()).isEqualTo("ACCOUNT_SUSPENDED");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            GET    | /api/chapters/{chapter}/comments                 |
            PATCH  | /api/users/me                                    | {"bio": "", "language": "fr"}
            DELETE | /api/users/me/avatar                             |
            DELETE | /api/comments/{comment}                          |
            PUT    | /api/comments/{peerComment}/reactions            | {"emoji": "🔥"}
            POST   | /api/community/CHAPTER_COMMENT/{peerComment}/reports | {"reasonCode": "SPAM"}
            DELETE | /api/novels/{novel}/reviews/me                   |
            PUT    | /api/quotes/{privateQuote}/spoiler               |
            DELETE | /api/quotes/{quote}                              |
            DELETE | /api/social/posts/{post}                         |
            DELETE | /api/social/posts/{peerPost}/replies/{reply}     |
            DELETE | /api/me/following/{peer}                         |
            DELETE | /api/me/follow-requests/{requester}              |
            PATCH  | /api/me/social-preferences                       | {"privateProfile": true, "shareLibrary": false, "spoilers": "ALWAYS"}
            PUT    | /api/me/blocks/{peer}                            |
            DELETE | /api/messaging/conversations/{chat}/messages/{message}/everyone |
            DELETE | /api/messaging/conversations/{request}/request   |
            """)
    void readingReportingAndTakingBackStayOpen(String method, String path, @Nullable String body) throws Exception {
        var answer = send(method, path, body);

        assertThat(answer.status()).as(answer.body()).isBetween(200, 204);
    }

    @Test
    void onlyOnesOwnCommentsAreRemovable() throws Exception {
        var own = api.get(member, filled("/api/social/comments/{reply}"));
        var other = api.get(member, filled("/api/social/comments/{peerReply}"));

        assertThat(own.at("/comment/removable").asBoolean()).isTrue();
        assertThat(other.at("/comment/removable").asBoolean()).isFalse();
    }

    @Test
    void theAccountIsStillItsOwnersToDelete() throws Exception {
        assertThat(api.call(member, "DELETE", "/api/users/me", null).status()).isEqualTo(204);
    }

    private MemberApi.Answer send(String method, String path, @Nullable String body) throws Exception {
        return api.call(member, method, filled(path), body == null ? null : filled(body));
    }

    private String filled(String template) {
        String text = template;

        for (var id : ids.entrySet()) {
            text = text.replace("{" + id.getKey() + "}", id.getValue().toString());
        }

        return text;
    }

    private long id(String name) {
        return Objects.requireNonNull(ids.get(name));
    }

    private long conversation(long peer, String state) {
        long chat = insert("""
                INSERT INTO dm_conversation(direct_low, direct_high, first_sender, started_at)
                VALUES (least(?, ?), greatest(?, ?), ?, now()) RETURNING id
                """, member, peer, member, peer, peer);
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id, state) VALUES (?, ?, ?), (?, ?, 'ACTIVE')")
                .params(chat, member, state, chat, peer).update();

        return chat;
    }

    private long quote(long chapter, int block) {
        return insert("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind,
                    quoted_text, created_at) VALUES (?, ?, ?, 'hash', 0, 5, 'QUOTE', 'Words', now()) RETURNING id
                """, chapter, member, block);
    }

    private long insert(String sql, Object... values) {
        return jdbc.sql(sql).params(values).query(Long.class).single();
    }

    /**
     * Calls the API as a member, inside the transaction of the test: the entities it loaded are forgotten around each
     * call, as another request would find the rows.
     */
    public record MemberApi(MockMvc mvc, JdbcClient jdbc, EntityManager entities) {

        public void acceptTerms(long member) {
            jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(member).update();
        }

        public Answer call(long member, String method, String path, @Nullable String body) throws Exception {
            entities.flush();
            entities.clear();
            String email = jdbc.sql("SELECT email FROM users WHERE id = ?").param(member).query(String.class).single();
            var call = request(HttpMethod.valueOf(method), path).with(user(email));

            if (body != null) {
                call.contentType(MediaType.APPLICATION_JSON).content(body);
            }

            MockHttpServletResponse response = mvc.perform(call).andReturn().getResponse();
            entities.flush();
            entities.clear();

            return new Answer(response.getStatus(), response.getContentAsString(StandardCharsets.UTF_8));
        }

        public JsonNode get(long member, String path) throws Exception {
            var answer = call(member, "GET", path, null);
            assertThat(answer.status()).as(answer.body()).isEqualTo(200);

            return answer.json();
        }

        public record Answer(int status, String body) {

            public JsonNode json() {
                return JsonMapper.shared().readTree(body);
            }
        }
    }
}
