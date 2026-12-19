package com.novelrealm.module.social.member;

import static org.assertj.core.api.Assertions.assertThat;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class MemberProfileControllerIntegrationTest {

    private static final String PREFERENCES = "/api/me/social-preferences";
    private static final String PINNED = "/api/me/pinned-post";
    private static final JsonMapper JSON = JsonMapper.shared();

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private Member owner;
    private Member visitor;
    private long novel;

    @BeforeEach
    void prepare() {
        owner = member("Owner");
        visitor = member("Visitor");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, cover_image_url, created_at, updated_at)
                    VALUES ('Book', 'Writer', '/cover.jpg', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
    }

    @Test
    void theOwnerSeesEveryTabAndMembersOnlyThoseTheOwnerOpened() throws Exception {
        JsonNode own = get(owner, owner.profile());
        assertThat(own.get("tabs").toString()).isEqualTo("[\"QUOTES\",\"COMMENTS\",\"ACTIVITY\",\"STATS\"]");
        assertThat(own.get("ownerOnlyTabs").toString()).isEqualTo("[\"COMMENTS\",\"STATS\"]");
        assertThat(own.get("memberSince").isNull()).isFalse();
        assertThat(own.get("postCount").asLong()).isZero();
        assertThat(get(visitor, owner.profile()).get("tabs").toString()).isEqualTo("[\"QUOTES\",\"ACTIVITY\"]");

        call(owner, "PATCH", PREFERENCES, Map.of("showComments", true), 200);
        assertThat(get(visitor, owner.profile()).get("tabs").toString()).isEqualTo("[\"QUOTES\",\"COMMENTS\",\"ACTIVITY\"]");
        assertThat(get(owner, owner.profile()).get("ownerOnlyTabs").toString()).isEqualTo("[\"STATS\"]");

        JsonNode preview = get(owner, owner.profile() + "?preview=true");
        assertThat(preview.get("tabs")).isEqualTo(get(visitor, owner.profile()).get("tabs"));
        assertThat(preview.get("ownerOnlyTabs").size()).isZero();

        call(owner, "PATCH", PREFERENCES, Map.of("privateProfile", true), 200);
        JsonNode closed = get(visitor, owner.profile());
        assertThat(closed.get("tabs").size()).isZero();
        assertThat(closed.get("memberSince").isNull()).isTrue();
        assertThat(closed.get("postCount").isNull()).isTrue();
    }

    @Test
    void theShowcaseLocatesEachNovelAtItsDefaultEdition() throws Exception {
        jdbc.sql("INSERT INTO social_showcase(user_id, position, novel_id) VALUES (?, 1, ?)").params(owner.id(), novel)
                .update();

        JsonNode showcase = get(visitor, owner.profile()).get("showcase");

        assertThat(showcase.at("/0/id").asLong()).isEqualTo(novel);
        assertThat(showcase.at("/0/novelRef/novelId").asLong()).isEqualTo(novel);
        assertThat(showcase.at("/0/novelRef/address").asString()).isEqualTo("novel-" + novel);
        assertThat(showcase.at("/0/novelRef/source").asString()).isEqualTo("legacy");
    }

    @Test
    void theAccentIsOneOfTheSixColoursAndAnEmptyOneClearsIt() throws Exception {
        assertThat(call(owner, "PATCH", PREFERENCES, Map.of("accent", "emerald"), 200).get("accent").asString())
                .isEqualTo("emerald");
        call(owner, "PATCH", PREFERENCES, Map.of("accent", "pink"), 400);
        assertThat(call(owner, "PATCH", PREFERENCES, Map.of("showStats", true), 200).get("accent").asString())
                .isEqualTo("emerald");
        assertThat(get(visitor, owner.profile()).get("accent").asString()).isEqualTo("emerald");
        assertThat(call(owner, "PATCH", PREFERENCES, Map.of("accent", ""), 200).get("accent").isNull()).isTrue();
    }

    @Test
    void noneKeepsTheAppColoursAndMembersSeeIt() throws Exception {
        assertThat(call(owner, "PATCH", PREFERENCES, Map.of("accent", "none"), 200).get("accent").asString())
                .isEqualTo("none");
        assertThat(get(visitor, owner.profile()).get("accent").asString()).isEqualTo("none");
    }

    @Test
    void onlyTheOwnersOwnPublishedQuoteCanBePinned() throws Exception {
        long mine = quotePost(owner);
        long theirs = quotePost(visitor);

        call(owner, "PUT", PINNED, Map.of("postId", theirs), 404);
        assertThat(call(owner, "PUT", PINNED, Map.of("postId", mine), 200).get("pinnedPostId").asLong()).isEqualTo(mine);
        assertThat(get(visitor, owner.profile()).get("pinnedPostId").asLong()).isEqualTo(mine);
        assertThat(get(visitor, owner.profile()).get("postCount").asLong()).isZero();
        assertThat(get(visitor, "/api/members/" + owner.id() + "/posts?kind=QUOTE").at("/items/0/id").asLong()).isEqualTo(mine);
        assertThat(call(owner, "DELETE", PINNED, null, 200).get("pinnedPostId").isNull()).isTrue();
    }

    private long quotePost(Member author) {
        long chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, (SELECT coalesce(max(chapter_number), 0) + 1 FROM chapters WHERE novel_id = ?),
                'Title', now(),
                '/c/' || (SELECT coalesce(max(chapter_number), 0) + 1 FROM chapters WHERE novel_id = ?)
                FROM novel_editions WHERE novel_id = ?
                RETURNING id
                """).params(novel, novel, novel).query(Long.class).single();
        long quote = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind, quoted_text, created_at)
                VALUES (?, ?, 0, 'hash', 0, 4, 'QUOTE', 'Text', now()) RETURNING id
                """).params(chapter, author.id()).query(Long.class).single();

        return jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id, body) VALUES (?, 'QUOTE', ?, ?, ?, 'Text')
                RETURNING id
                """).params(author.id(), novel, chapter, quote).query(Long.class).single();
    }

    private Member member(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, bio, created_at, updated_at) VALUES (?, ?, 'Biography', now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);

        return new Member(id, email);
    }

    private JsonNode get(Member member, String path) throws Exception {
        return call(member, "GET", path, null, 200);
    }

    private JsonNode call(Member member, String method, String path, @Nullable Object body, int expected) throws Exception {
        var builder = request(HttpMethod.valueOf(method), path).with(user(member.email()));

        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));
        }

        String response = mvc.perform(builder).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    private record Member(long id, String email) {

        String profile() {
            return "/api/members/" + id + "/profile";
        }
    }
}
