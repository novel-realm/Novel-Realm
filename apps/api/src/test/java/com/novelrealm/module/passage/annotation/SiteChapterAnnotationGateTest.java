package com.novelrealm.module.passage.annotation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;

/**
 * A chapter the app reads on its site, which the server holds no text of: reactions, comments and quotes hang on the
 * anchor the app sends, and every read places them where they were written.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class SiteChapterAnnotationGateTest {

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String LINE = BlockHashes.of("She drew her blade.");
    private static final String BEFORE = BlockHashes.of("The night fell.");
    private static final String AFTER = BlockHashes.of("Steel rang.");
    private static final String ANCHOR = """
            "blockIndex": 7, "textHash": "%s", "prevHash": "%s", "nextHash": "%s"
            """.formatted(LINE, BEFORE, AFTER).strip();

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private String reader;
    private long readerId;
    private long otherId;
    private long novel;
    private long chapter;

    @BeforeEach
    void prepare() {
        String pseudo = "site" + UUID.randomUUID().toString().substring(0, 8);
        reader = pseudo + "@site.test";
        readerId = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) "
                        + "RETURNING id")
                .params(pseudo, reader).query(Long.class).single();
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(readerId).update();
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels (title, author, created_at, updated_at)
                    VALUES ('Saga', 'Author', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'romans', '/roman/' || id, 'fr' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, source_number, address, title, created_at)
                SELECT novel_id, id, 1, 1, address || '/1', 'One', now()
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id = ?").param(readerId).update();

        if (otherId != 0) {
            jdbc.sql("DELETE FROM users WHERE id = ?").param(otherId).update();
        }
    }

    @Test
    void aReactionHangsOnTheAnchorTheAppSentAndTheSameAnchorTakesItBack() throws Exception {
        JsonNode reacted = call(put("/api/chapters/%d/passages/reactions".formatted(chapter)),
                "{%s, \"emoji\": \"🔥\"}".formatted(ANCHOR), 200);

        assertThat(reacted.get("myReactions").valueStream().map(JsonNode::asString)).containsExactly("🔥");
        assertThat(call(get("/api/chapters/%d/activity".formatted(chapter)), null, 200).at("/blocks/0/blockIndex")
                .asInt()).isEqualTo(7);

        JsonNode undone = call(put("/api/chapters/%d/passages/reactions".formatted(chapter)),
                "{%s, \"emoji\": \"🔥\"}".formatted(ANCHOR), 200);

        assertThat(undone.get("myReactions").isEmpty()).isTrue();
        assertThat(count("SELECT count(*) FROM passage_annotation WHERE chapter_id = ?")).isZero();
    }

    @Test
    void aCommentKeepsTheExcerptTheAppSentAndShowsInItsThreadAndAmongTheMembersComments() throws Exception {
        JsonNode comment = call(post("/api/chapters/%d/passages/comments".formatted(chapter)),
                "{%s, \"body\": \"What a scene\", \"excerpt\": \"She drew her blade.\"}".formatted(ANCHOR), 201);

        JsonNode thread = call(get("/api/chapters/%d/passages/7/comments?hash=%s&prev=%s&next=%s"
                .formatted(chapter, LINE, BEFORE, AFTER)), null, 200);
        JsonNode mine = call(get("/api/users/me/comments"), null, 200).at("/content/0");

        assertThat(thread.valueStream().map(item -> item.get("id").asLong())).containsExactly(comment.get("id").asLong());
        assertThat(mine.get("blockIndex").asInt()).isEqualTo(7);
        assertThat(mine.get("passageExcerpt").asString()).isEqualTo("She drew her blade.");
        call(get("/api/chapters/%d/passages/7/comments".formatted(chapter)), null, 400);
    }

    @Test
    void aCommentWithoutAnExcerptStandsWhereItWasWrittenAmongTheMembersComments() throws Exception {
        call(post("/api/chapters/%d/passages/comments".formatted(chapter)),
                "{%s, \"body\": \"What a scene\"}".formatted(ANCHOR), 201);

        JsonNode mine = call(get("/api/users/me/comments"), null, 200).at("/content/0");
        JsonNode shown = call(get("/api/members/%d/comments".formatted(readerId)), null, 200).at("/items/0");

        assertThat(mine.get("blockIndex").asInt()).isEqualTo(7);
        assertThat(mine.get("passageExcerpt").isNull()).isTrue();
        assertThat(shown.get("blockIndex").asInt()).isEqualTo(7);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void deletingTheRootKeepsAnotherReadersReplyAndItsVoteUntilTheyDeleteIt(boolean passage) throws Exception {
        String other = "reply" + reader;
        otherId = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) "
                        + "RETURNING id")
                .params("reply" + readerId, other).query(Long.class).single();
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(otherId).update();
        String path = "/api/chapters/" + chapter;
        String write = path + (passage ? "/passages/comments" : "/comments");
        String read = passage ? path + "/passages/7/comments?hash=%s&prev=%s&next=%s".formatted(LINE, BEFORE, AFTER)
                : write;
        String remove = passage ? "/api/passages/annotations/" : "/api/comments/";
        String location = passage ? ANCHOR + ", " : "";
        String rows = passage ? "" : "/content";

        String rootBody = passage ? "{%s, \"body\":\"Root\", \"spoiler\":true}".formatted(ANCHOR) : "{\"body\":\"Root\"}";
        long root = call(post(write), rootBody, 201).get("id").asLong();
        long reply = callAs(other, post(write), "{%s\"body\":\"Reply\",\"parentId\":%d}".formatted(location, root),
                201).get("id").asLong();
        String vote = (passage ? "/api/passages/comments/" : "/api/comments/") + reply + "/vote";
        call(put(vote), "{\"value\":1}", 200);
        call(delete(remove + root), null, 204);

        JsonNode remaining = call(get(read), null, 200).at(rows + "/0");
        assertThat(remaining.get("deleted").asBoolean()).isTrue();
        assertThat(remaining.get("pseudo").isNull()).isTrue();
        assertThat(remaining.get("avatarUrl").isNull()).isTrue();

        if (passage) {
            assertThat(remaining.get("userId").asLong()).isZero();
            assertThat(remaining.get("body").asString()).isEmpty();
            assertThat(remaining.get("spoiler").asBoolean()).isTrue();
            assertThat(remaining.at("/replies/0/spoiler").asBoolean()).isFalse();
            call(get(remove + root + "/anchor"), null, 404);
        } else {
            assertThat(remaining.get("userId").isNull()).isTrue();
            assertThat(remaining.get("body").isNull()).isTrue();
        }

        assertThat(remaining.at("/replies/0/body").asString()).isEqualTo("Reply");
        assertThat(remaining.at("/replies/0/likes").asLong()).isOne();
        assertThat(call(get("/api/users/me/comments"), null, 200).at("/content").isEmpty()).isTrue();
        assertThat(call(get("/api/members/%d/comments".formatted(readerId)), null, 200).at("/items").isEmpty()).isTrue();

        callAs(other, delete(remove + reply), null, 204);
        assertThat(call(get(read), null, 200).at(rows).isEmpty()).isTrue();
    }

    @Test
    void aQuoteKeepsTheTextTheAppSelectedAndStandsWhereItWasKept() throws Exception {
        String selection = "{%s, \"startOffset\": 4, \"endOffset\": 19, \"text\": \"drew her blade.\"}"
                .formatted(ANCHOR);

        JsonNode quote = call(post("/api/chapters/%d/quotes".formatted(chapter)), selection, 201);
        JsonNode again = call(post("/api/chapters/%d/quotes".formatted(chapter)), selection, 200);
        JsonNode anchor = call(get("/api/quotes/%d/anchor".formatted(quote.get("id").asLong())), null, 200);

        assertThat(quote.get("quotedText").asString()).isEqualTo("drew her blade.");
        assertThat(again.get("id").asLong()).isEqualTo(quote.get("id").asLong());
        assertThat(anchor.get("alive").asBoolean()).isTrue();
        assertThat(anchor.get("blockIndex").asInt()).isEqualTo(7);
        assertThat(anchor.get("prevHash").asString()).isEqualTo(BEFORE);
    }

    private JsonNode call(MockHttpServletRequestBuilder request, @Nullable String body, int expected) throws Exception {
        return callAs(reader, request, body, expected);
    }

    private JsonNode callAs(String email, MockHttpServletRequestBuilder request, @Nullable String body, int expected)
            throws Exception {
        MockHttpServletRequestBuilder sent = request.with(csrf()).with(user(email));

        if (body != null) {
            sent.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        String answer = mvc.perform(sent).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        return answer.isEmpty() ? JSON.nullNode() : JSON.readTree(answer);
    }

    private long count(String query) {
        return jdbc.sql(query).param(chapter).query(Long.class).single();
    }
}
