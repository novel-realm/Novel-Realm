package com.novelrealm.module.passage.quotecard.print;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;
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
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;

@SpringBootTest(properties = "app.upload-dir=build/test-uploads")
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
public abstract class QuotePrintControllerFixtureTest {

    protected static final JsonMapper JSON = JsonMapper.shared();
    private static final Path UPLOADS = Path.of("build/test-uploads");
    private static final String QUOTED = "La mer montait sur la digue.";

    @Autowired protected JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    protected final List<Long> users = new ArrayList<>();
    protected String owner;
    protected String stranger;
    private long novel;
    protected long quote;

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
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
        Works.remove(jdbc, List.of(novel));
    }

    protected JsonNode exchange(AbstractMockHttpServletRequestBuilder<?> builder, String email, int expected) throws Exception {
        String response = mvc.perform(builder.with(user(email))).andExpect(status().is(expected)).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    protected static Path stored(String url) {
        return UPLOADS.resolve(url.substring("/uploads/".length()));
    }

    protected JsonNode json(String email, String path, Object body, int status) throws Exception {
        var post = request(HttpMethod.POST, path).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));

        return exchange(post, email, status);
    }

    protected static byte[] image(String format, int width, int height) throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, bytes);

        return bytes.toByteArray();
    }

    protected static final String LOOK = """
            {"style":"unseen", "ground":"sea", "tint":"#F3BE40", "ink":"pale", "accent":"key",
             "mark":"auto", "frameColor":"auto", "blur":30, "glow":"floor", "matter":"snow", "matterStrength":42,
             "frame":"line", "voice":"new-font", "bold":true, "italic":false, "capitals":false, "size":0.8,
             "align":"wide", "place":"bottom", "decor":"rule", "signature":"left", "selfMarks":false}
            """;

    private String member() {
        String pseudo = "Card" + UUID.randomUUID().toString().substring(0, 8);
        String email = pseudo + "@example.test";
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(id).update();

        return email;
    }
}
