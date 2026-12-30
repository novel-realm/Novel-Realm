package com.novelrealm.module.catalog.curation;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;

@SpringBootTest(properties = "app.admin-emails=" + WorkMergeFixtureGateTest.ADMIN)
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
abstract class WorkMergeFixtureGateTest {

    static final String ADMIN = "curator@merge.test";
    private static final String MERGE = "/api/admin/works/merge";
    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired JdbcClient jdbc;
    @Autowired MockMvc mvc;

    final List<Long> users = new ArrayList<>();
    private final List<Long> works = new ArrayList<>();
    String reader;

    @BeforeEach
    void prepare() {
        member(ADMIN);
        reader = UUID.randomUUID().toString().substring(0, 12) + "@merge.test";
        member(reader);
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM work_merge WHERE kept_novel_id IN (:ids)").param("ids", works).update();
        Works.remove(jdbc, works);
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
    }

    JsonNode merge(String admin, long kept, long absorbed, int expected) throws Exception {
        MockHttpServletRequestBuilder request = post(MERGE).with(csrf()).with(user(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"keptNovelId\":%d,\"absorbedNovelId\":%d}".formatted(kept, absorbed));
        String body = mvc.perform(request).andExpect(status().is(expected)).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        return JSON.readTree(body);
    }

    JsonNode read(MockHttpServletRequestBuilder request) throws Exception {
        String body = mvc.perform(request.with(user(reader))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        return JSON.readTree(body);
    }

    JsonNode lookup(String address) throws Exception {
        return read(post("/api/sheets/lookup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entries\":[{\"source\":\"legacy\",\"address\":\"%s\"}]}".formatted(address))).get(0);
    }

    static List<Long> chapterIds(JsonNode edition) {
        return edition.get("chapters").valueStream().map(chapter -> chapter.get("id").asLong()).toList();
    }

    long count(String query, long id) {
        return jdbc.sql(query).param(id).query(Long.class).single();
    }

    private void member(String email) {
        String pseudo = "merge" + UUID.randomUUID().toString().substring(0, 8);

        users.add(jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single());
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(users.getLast()).update();
    }

    long work(String title) {
        long id = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels (title, author, created_at, updated_at)
                    VALUES (:title, 'Author', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'merge-' || id, 'en' FROM novel RETURNING novel_id
                """)
                .param("title", title)
                .query(Long.class).single();
        works.add(id);

        return id;
    }

    List<Long> chapters(long work, int count) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, number, 'Chapter ' || number, now(), '/c/' || number
                FROM novel_editions, generate_series(1, ?) AS number WHERE novel_id = ? ORDER BY number RETURNING id
                """).params(count, work).query((row, number) -> row.getLong("id")).list();
    }
}
