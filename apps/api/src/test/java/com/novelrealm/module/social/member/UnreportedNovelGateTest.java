package com.novelrealm.module.social.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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

/**
 * A novel of a source of a repository a member syncs without a sheet, as those of a personal server always are: no
 * other member reads its title, its cover, its source or its address anywhere.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class UnreportedNovelGateTest {

    private static final String SOURCE = "keiyoushi:komga-home";
    private static final String ADDRESS = "/api/v1/series/0A1B";
    private static final String TITLE = "Diary kept at home";
    private static final String COVER = "https://home.example/thumbnail.jpg";
    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private Member owner;
    private Member visitor;
    private long shelf;

    @BeforeEach
    void syncANovelOnASharedShelf() throws Exception {
        owner = member("Owner");
        visitor = member("Visitor");
        UUID category = UUID.randomUUID();
        long now = System.currentTimeMillis();

        sync(category, now);
        shelf = jdbc.sql("SELECT id FROM member_category WHERE uuid = ?").param(category).query(Long.class).single();

        call(owner, "PATCH", "/api/me/social-preferences", Map.of("shareLibrary", true, "showStats", true,
                "showComments", true, "sharedShelfIds", List.of(shelf)), 200);
        call(visitor, "PUT", "/api/me/following/" + owner.id(), null, 200);
        call(owner, "PUT", "/api/me/following/" + visitor.id(), null, 200);
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", List.of(owner.id(), visitor.id())).update();
        Works.removeByTitle(jdbc, TITLE);
    }

    @Test
    void noOtherMemberReadsItAnywhere() throws Exception {
        String profile = "/api/members/" + owner.id();

        for (String path : List.of(profile + "/profile", profile + "/shelves/" + shelf + "/novels", profile + "/stats",
                profile + "/posts", profile + "/comments", profile + "/suggestions", "/api/members/suggestions",
                "/api/members/search?q=" + owner.pseudo(), "/api/users/" + owner.id(),
                "/api/users/search?q=" + owner.pseudo(), "/api/social/feed", "/api/social/notifications",
                "/api/notifications", "/api/messaging/candidates", "/api/messaging/conversations")) {
            assertThat(get(visitor, path).toString()).as(path)
                    .doesNotContain(TITLE).doesNotContain(COVER).doesNotContain(SOURCE).doesNotContain(ADDRESS);
        }
    }

    @Test
    void theSharedShelfNeitherListsNorCountsItAndTheStatsOnlyAddItsTime() throws Exception {
        for (JsonNode seen : List.of(get(visitor, profile()), get(owner, profile()))) {
            assertThat(seen.at("/sharedShelves/0/novelCount").asLong()).isZero();
            assertThat(seen.at("/sharedShelves/0/coverUrls").size()).isZero();
        }

        JsonNode stats = get(visitor, "/api/members/" + owner.id() + "/stats");

        assertThat(get(visitor, novels()).get("items").size()).isZero();
        assertThat(stats.get("chaptersRead").asLong()).isEqualTo(1);
        assertThat(stats.get("readingTimeMs").asLong()).isEqualTo(60_000);
        assertThat(stats.get("topNovels").size()).isZero();
    }

    @Test
    void theSharedShelfShowsItOnceAMemberReportsItsSheet() throws Exception {
        call(visitor, "POST", "/api/sheets", Map.of("source", SOURCE, "address", ADDRESS, "language", "en",
                "title", TITLE, "chapters", List.of()), 201);

        JsonNode shown = get(visitor, novels()).at("/items/0");

        assertThat(shown.get("title").asString()).isEqualTo(TITLE);
        assertThat(shown.at("/novelRef/source").asString()).isEqualTo(SOURCE);
        assertThat(shown.at("/novelRef/address").asString()).isEqualTo(ADDRESS);
        assertThat(get(visitor, profile()).at("/sharedShelves/0/novelCount").asLong()).isEqualTo(1);
    }

    private String profile() {
        return "/api/members/" + owner.id() + "/profile";
    }

    private String novels() {
        return "/api/members/" + owner.id() + "/shelves/" + shelf + "/novels";
    }

    private void sync(UUID category, long now) throws Exception {
        Map<String, Object> chapter = Map.of("url", ADDRESS + "/books/1", "name", "One", "number", 1,
                "read", Map.of("value", true, "at", now), "finished", Map.of("value", now, "at", now),
                "history", Map.of("readAt", now, "at", now), "durationAdd", 60_000);
        Map<String, Object> novel = Map.of("source", SOURCE, "url", ADDRESS,
                "snapshot", Map.of("title", TITLE, "cover", COVER), "favorite", Map.of("addedAt", now, "at", now),
                "categories", List.of(Map.of("uuid", category, "member", true, "at", now)),
                "chapters", List.of(chapter));
        Map<String, Object> batch = new HashMap<>(Map.of("accountId", owner.id(), "deviceId", UUID.randomUUID(),
                "batchId", UUID.randomUUID(), "clock", now, "novels", List.of(novel), "historyClears", List.of(),
                "preferences", List.of(),
                "categories", List.of(Map.of("uuid", category, "name", Map.of("value", "Home", "at", now)))));

        JsonNode answer = call(owner, "POST", "/api/sync", batch, 200);

        assertThat(answer.at("/novels/0/source").asString()).isEqualTo(SOURCE);
        assertThat(answer.at("/novels/0/snapshot/cover").asString()).isEqualTo(COVER);
    }

    private Member member(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) "
                + "RETURNING id").params(pseudo, email).query(Long.class).single();

        return new Member(id, pseudo, email);
    }

    private JsonNode get(Member member, String path) throws Exception {
        return call(member, "GET", path, null, 200);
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

    private record Member(long id, String pseudo, String email) {}
}
