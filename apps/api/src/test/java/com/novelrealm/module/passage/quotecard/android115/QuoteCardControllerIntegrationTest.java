package com.novelrealm.module.passage.quotecard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;

@SpringBootTest(properties = "app.upload-dir=build/test-uploads")
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class QuoteCardControllerIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final Path UPLOADS = Path.of("build/test-uploads");
    private static final String QUOTED = "La mer montait sur la digue.";

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private String owner;
    private String stranger;
    private long novel;
    private long quote;

    @BeforeEach
    void prepare() {
        owner = member();
        stranger = member();
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Tides', 'Iris Vey', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        long chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'The dyke', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
        quote = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind,
                    quoted_text, created_at)
                VALUES (?, ?, 0, 'hash', 0, ?, 'QUOTE', ?, now()) RETURNING id
                """).params(chapter, users.getFirst(), QUOTED.length(), QUOTED).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
    }

    @Test
    void theOwnerKeepsTheDesignWhichTheCollectionReturnsAndNobodyElseMayChangeIt() throws Exception {
        JsonNode saved = put(owner, design(Map.of()), 200);
        put(stranger, design(Map.of()), 404);

        assertThat(saved.at("/design/look/template").asString()).isEqualTo("FENETRE");
        assertThat(saved.at("/design/layout/0/layer").asString()).isEqualTo("TITLE");
        JsonNode listed = exchange(request(HttpMethod.GET, "/api/me/quotes"), owner, 200).at("/content/0");
        assertThat(listed.at("/card/design/ratio").asString()).isEqualTo("STORY");
        assertThat(listed.get("novelAuthor").asString()).isEqualTo("Iris Vey");
    }

    @Test
    void aDesignThatDoesNotFitItsQuoteIsRefusedWithItsReason() throws Exception {
        List<Map<String, Integer>> four = List.of(range(0, 2), range(3, 5), range(6, 8), range(9, 11));
        Map<String, Object> zoom = Map.of("source", "COVER", "zoom", 3);
        Map<String, Object> title = Map.of("layer", "TITLE", "x", 0.5, "y", 0.2, "scale", 1);

        assertViolation(put(owner, design(Map.of("marks", four)), 400), "QUOTE_CARD_TOO_MANY_MARKS");
        assertViolation(put(owner, design(Map.of("picture", zoom)), 400), "QUOTE_CARD_INVALID_PICTURE");
        assertError(put(owner, design(Map.of("layout", List.of(title, title))), 400), "QUOTE_CARD_INVALID_LAYOUT");
        assertError(put(owner, design(Map.of("rewrite", "é".repeat(600))), 400), "QUOTE_CARD_LONG_REWRITE");
        assertError(put(owner, design(Map.of("kept", range(4, 400))), 400), "QUOTE_CARD_INVALID_PASSAGE");
    }

    @Test
    void thePhotoIsReencodedReplacedAndDeletedWithTheCoverOrTheQuote() throws Exception {
        photo(409);
        put(owner, design(Map.of("picture", Map.of("source", "PHOTO", "zoom", 1))), 200);

        String first = photo(200).get("photoUrl").asString();
        assertThat(first).startsWith("/uploads/quote-cards/").endsWith(".jpg");
        assertThat(Files.readAllBytes(stored(first))).startsWith((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
        String second = photo(200).get("photoUrl").asString();
        assertThat(stored(first)).doesNotExist();

        assertThat(put(owner, design(Map.of()), 200).get("photoUrl").isNull()).isTrue();
        assertThat(stored(second)).doesNotExist();
        put(owner, design(Map.of("picture", Map.of("source", "PHOTO", "zoom", 1))), 200);
        String third = photo(200).get("photoUrl").asString();
        exchange(request(HttpMethod.DELETE, "/api/quotes/" + quote), owner, 204);
        assertThat(stored(third)).doesNotExist();
    }

    private static void assertViolation(JsonNode response, String code) {
        assertError(response, "VALIDATION_FAILED");
        assertError(response.at("/violations/0"), code);
    }

    private static void assertError(JsonNode response, String code) {
        assertThat(response.at("/code").asString()).isEqualTo(code);
        assertThat(response.at("/args").toString()).isEqualTo("{}");
    }

    private Map<String, Object> design(Map<String, Object> changes) {
        Map<String, Object> design = new HashMap<>(Map.of(
                "schema", 2,
                "look", Map.of("template", "FENETRE", "tint", "AUTO"),
                "ratio", "STORY",
                "picture", Map.of("source", "COVER", "focusX", 0.4, "zoom", 1.2),
                "signature", Map.of("chapterTitle", true, "author", false, "reader", true),
                "kept", range(3, 14),
                "marks", List.of(range(3, 6)),
                "layout", List.of(Map.of("layer", "TITLE", "x", 0.5, "y", 0.1, "scale", 1.4))));
        design.putAll(changes);

        return design;
    }

    private static Map<String, Integer> range(int start, int end) {
        return Map.of("start", start, "end", end);
    }

    private JsonNode put(String email, Object design, int expected) throws Exception {
        var builder = request(HttpMethod.PUT, "/api/quotes/" + quote + "/card")
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(design));

        return exchange(builder, email, expected);
    }

    private JsonNode photo(int expected) throws Exception {
        var image = new MockMultipartFile("image", "photo.png", MediaType.IMAGE_PNG_VALUE, png());
        var builder = multipart(HttpMethod.PUT, "/api/quotes/" + quote + "/card/photo").file(image);

        return exchange(builder, owner, expected);
    }

    private JsonNode exchange(AbstractMockHttpServletRequestBuilder<?> builder, String email, int expected) throws Exception {
        String response = mvc.perform(builder.with(user(email))).andExpect(status().is(expected)).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    private static Path stored(String url) {
        return UPLOADS.resolve(url.substring("/uploads/".length()));
    }

    private static byte[] png() throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "png", bytes);

        return bytes.toByteArray();
    }

    private String member() {
        String pseudo = "Card" + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);

        return email;
    }
}
