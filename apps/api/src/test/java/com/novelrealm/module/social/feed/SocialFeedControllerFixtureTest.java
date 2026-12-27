package com.novelrealm.module.social.feed;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

@SpringBootTest(properties = "app.admin-emails=safety@example.test")
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
public abstract class SocialFeedControllerFixtureTest {

    protected static final String PREFERENCES = "/api/me/social-preferences";
    protected static final String INBOX = "/api/social/notifications";
    protected static final String POSTS = "/api/social/posts";
    protected static final String COMMUNITY = "/api/social/feed?scope=community";
    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired protected JdbcClient jdbc;
    @Autowired MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    protected Member author;
    protected Member viewer;
    protected Member neighbor;
    protected long novel;
    protected long chapter;

    @BeforeEach
    void prepare() {
        author = member("Author");
        viewer = member("Viewer");
        neighbor = member("Neighbor");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, cover_image_url, created_at, updated_at)
                    VALUES ('Book', 'Writer', '/cover-spoiler.jpg', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        chapter = chapter(1);
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) SELECT unnest(?::bigint[]), now()")
                .param(new Long[] {author.id(), viewer.id(), neighbor.id()}).update();
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
        Works.remove(jdbc, List.of(novel));
    }

    private Member member(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);

        return member(pseudo, pseudo + "@example.test");
    }

    protected Member member(String pseudo, String email) {
        long id = jdbc.sql("INSERT INTO users(pseudo, email, bio, created_at, updated_at) VALUES (?, ?, 'Biography', now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);

        return new Member(id, email, pseudo);
    }

    protected long chapter(int number) {
        return jdbc.sql("""
                INSERT INTO chapters(novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, ?, 'Title', now(), '/c/' || ? FROM novel_editions WHERE novel_id = ?
                RETURNING id
                """).params(number, number, novel).query(Long.class).single();
    }

    protected long privateQuote(long place) {
        return jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind, quoted_text, created_at)
                VALUES (?, ?, 0, 'hash', 0, 14, 'QUOTE', 'Secret passage', now()) RETURNING id
                """).params(place, author.id()).query(Long.class).single();
    }

    Map<String, Object> recap(String body) {
        return Map.of("novelId", novel, "text", body);
    }

    protected String publishReview(String body) throws Exception {
        String reviews = "/api/novels/" + novel + "/reviews";
        long review = call(author, "PUT", reviews, Map.of("body", body, "rating", 4), 200).get("id").asLong();

        return POSTS + "/" + publish(author, "review", Map.of("reviewId", review), 201).get("id").asLong();
    }

    protected JsonNode get(Member member, String path) throws Exception {
        return call(member, "GET", path, null, 200);
    }

    protected JsonNode publish(Member member, String key, Object body, int expected) throws Exception {
        return exchange(member, "POST", POSTS, body, expected, key);
    }

    protected JsonNode call(Member member, String method, String path, @Nullable Object body, int expected) throws Exception {
        return exchange(member, method, path, body, expected, null);
    }

    JsonNode exchange(Member member, String method, String path, @Nullable Object body, int expected,
            @Nullable String key) throws Exception {
        var builder = request(HttpMethod.valueOf(method), path).with(user(member.email()));

        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));
        }

        if (key != null) {
            builder.header("Idempotency-Key", key);
        }

        String response = mvc.perform(builder).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    protected record Member(long id, String email, String pseudo) {

        String profile() {
            return "/api/members/" + id + "/profile";
        }

        public String follow() {
            return "/api/me/following/" + id;
        }

        String accept() {
            return "/api/me/follow-requests/" + id + "/accept";
        }
    }
}
