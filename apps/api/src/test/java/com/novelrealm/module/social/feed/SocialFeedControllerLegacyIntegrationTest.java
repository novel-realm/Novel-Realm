package com.novelrealm.module.social.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class SocialFeedControllerLegacyIntegrationTest extends SocialFeedControllerPublicationFixtureTest {

    @Test
    void onlyAnInboxThatKnowsPostMentionsCanReadOrClearThem() throws Exception {
        var draft = Map.of("text", "Hi @" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()));
        publish(author, "post", draft, 201);
        complete();

        assertThat(android(INBOX, false).get("items")).isEmpty();
        assertThat(android(INBOX + "/unread-count", false).get("count").asInt()).isZero();
        mvc.perform(request(HttpMethod.PUT, INBOX + "/read-all").with(user(viewer.email()))
                .header(HttpHeaders.USER_AGENT, "okhttp/5.0.0")).andExpect(status().isNoContent());
        assertThat(android(INBOX, true).at("/items/0/kind").asString()).isEqualTo("POST_MENTION");
        assertThat(android(INBOX + "/unread-count", true).get("count").asInt()).isOne();
    }

    @Test
    void olderPhonesOnlyCountAndClearTheLinesTheyCanShow() throws Exception {
        subscribe(viewer, "POSTS");
        call(neighbor, "PUT", viewer.follow(), null, 200);
        publish(author, "post", recap("Hello"), 201);
        complete();

        var modern = android(INBOX, true);
        assertThat(modern.get("unreadCount").asInt()).isEqualTo(2);
        assertThat(modern.at("/items/0/kind").asString()).isEqualTo("FOLLOWED_POST");
        var classic = android(INBOX + "?limit=1", false);
        assertThat(classic.get("unreadCount").asInt()).isOne();
        assertThat(classic.at("/items/0/kind").asString()).isEqualTo("NEW_FOLLOWER");
        assertThat(classic.get("nextCursor").isNull()).isTrue();
        assertThat(android(INBOX + "/unread-count", false).get("count").asInt()).isOne();
        assertThat(android(INBOX + "/alerts?after=0", false)).hasSize(1);
        assertThat(android(INBOX + "/active?keys=" + modern.at("/items/0/id").asString(), false)).isEmpty();

        String post = INBOX + "/" + modern.at("/items/0/id").asString();
        mvc.perform(request(HttpMethod.GET, post).with(user(viewer.email()))
                .header(HttpHeaders.USER_AGENT, "okhttp/5.0.0").header("X-Inbox", "1")).andExpect(status().isNotFound());
        mvc.perform(request(HttpMethod.PUT, post + "/read").with(user(viewer.email()))
                .header(HttpHeaders.USER_AGENT, "okhttp/5.0.0")).andExpect(status().isNotFound());
        mvc.perform(request(HttpMethod.PUT, INBOX + "/read-all").with(user(viewer.email()))
                .header(HttpHeaders.USER_AGENT, "okhttp/5.0.0")).andExpect(status().isNoContent());

        assertThat(android(INBOX + "/unread-count", false).get("count").asInt()).isZero();
        assertThat(android(INBOX + "/unread-count", true).get("count").asInt()).isOne();
    }

    @Test
    @Transactional
    void anOldDiscussionDoesNotReadNewerRepliesOnOtherPosts() throws Exception {
        long post = publish(author, "older", recap("First"), 201).get("id").asLong();
        long other = publish(author, "newer", recap("Second"), 201).get("id").asLong();
        jdbc.sql("""
                INSERT INTO social_reply(post_id, author_id, body, legacy_private)
                SELECT CASE WHEN n <= 500 THEN ? ELSE ? END, ?, 'Reply ' || n, false FROM generate_series(1, 10000) n
                """).params(post, other, author.id()).update();
        jdbc.sql("ANALYZE social_reply").update();

        long before = repliesRead();
        var page = android(POSTS + "/" + post + "/replies?limit=2", false);

        assertThat(page.at("/items/0/body").asString()).isEqualTo("Reply 500");
        assertThat(page.at("/items/1/body").asString()).isEqualTo("Reply 499");
        assertThat(repliesRead() - before).isLessThan(2000L);
    }

    private long repliesRead() {
        return jdbc.sql("SELECT seq_tup_read + idx_tup_fetch FROM pg_stat_xact_user_tables WHERE relname = 'social_reply'")
                .query(Long.class).single();
    }

    private JsonNode android(String path, boolean supportsInboxV2) throws Exception {
        var builder = request(HttpMethod.GET, path).with(user(viewer.email())).header(HttpHeaders.USER_AGENT, "okhttp/5.0.0");

        if (supportsInboxV2) {
            builder.header("X-Inbox", "2");
        }

        var result = mvc.perform(builder).andExpect(status().isOk()).andReturn();

        return JsonMapper.shared().readTree(result.getResponse().getContentAsByteArray());
    }
}
