package com.novelrealm.module.social.publication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest(properties = "app.admin-emails=moderator@example.test")
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class SocialPublicationControllerIntegrationTest {

    private static final String POSTS = "/api/social/posts";
    private static final String COMMUNITY = "/api/social/feed?scope=community";
    private static final String FOLLOWING = "/api/social/feed?scope=following";
    private static final JsonMapper JSON = JsonMapper.shared();
    // A novel ongoing or completed at its site, as Mihon numbers its status.
    private static final int ONGOING = 1;
    private static final int COMPLETED = 2;

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private Member author;
    private Member viewer;
    private long novel;

    @BeforeEach
    void prepare() {
        author = member("Author");
        viewer = member("Viewer");
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Marées', 'Writer', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", users).update();
        Works.remove(jdbc, List.of(novel));
    }

    @Test
    void aNoteNeedsTheRulesAndSomeWordsAndShowsInTheAuthorsOwnFeed() throws Exception {
        publish(author, "early", Map.of("text", "Hello"), 403);
        call(author, "PUT", "/api/me/community-terms", null, 204);
        assertThat(get(author, "/api/social/composer").get("termsAccepted").asBoolean()).isTrue();
        publish(author, "empty", Map.of("text", "   "), 400);

        JsonNode note = publish(author, "note", Map.of("text", "  Quoi de neuf  "), 201);

        assertThat(note.get("kind").asString()).isEqualTo("NOTE");
        assertThat(note.get("book").isNull()).isTrue();
        assertThat(note.at("/content/text").asString()).isEqualTo("Quoi de neuf");
        assertThat(get(author, FOLLOWING).at("/items/0/id").asLong()).isEqualTo(note.get("id").asLong());
        assertThat(get(viewer, COMMUNITY).at("/items/0/content/text").asString()).isEqualTo("Quoi de neuf");
        assertThat(get(viewer, FOLLOWING).get("items").size()).isZero();
    }

    @Test
    void oversizedPostsIdentifyTheFieldAndItsLimit() throws Exception {
        var error = publish(author, "long-post", Map.of("text", "x".repeat(1001)), 400);

        assertThat(error.at("/code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(error.at("/args")).isEqualTo(JSON.createObjectNode());
        assertThat(error.at("/violations/0/code").asString()).isEqualTo("POST_TOO_LONG");
        assertThat(error.at("/violations/0/args/max").asString()).isEqualTo("1000");
    }

    @Test
    void imagesAreReencodedBoundToOnePostAndVeiledByTheirShape() throws Exception {
        call(author, "PUT", "/api/me/community-terms", null, 204);
        assertThat(get(author, "/api/social/composer").get("imagesAllowed").asBoolean()).isTrue();
        JsonNode image = upload(author, png(3000, 1500), 201);

        assertThat(image.get("width").asInt()).isEqualTo(2048);
        assertThat(image.get("height").asInt()).isEqualTo(1024);
        assertThat(Files.readAllBytes(stored(image))).startsWith((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);

        long chapter = chapter(5);
        var draft = Map.of("chapterId", chapter, "media", List.of(Map.of("id", image.get("id").asLong(), "alt", "Mer")));
        long post = publish(author, "image", draft, 201).get("id").asLong();
        new MemberRows(jdbc).read(viewer.id(), chapter(1));
        JsonNode veiled = get(viewer, POSTS + "/" + post);

        assertThat(veiled.at("/book/novelId").asLong()).isEqualTo(novel);
        assertThat(veiled.at("/veil/shape").asString()).isEqualTo("IMAGES");
        assertThat(veiled.at("/veil/ratio").floatValue()).isEqualTo(1.91f);
        assertThat(veiled.toString()).doesNotContain(image.get("url").asString(), "Mer");
        assertThat(call(viewer, "POST", POSTS + "/" + post + "/reveal", null, 200).at("/content/media/0/alt").asString())
                .isEqualTo("Mer");
        publish(author, "again", Map.of("media", List.of(Map.of("id", image.get("id").asLong()))), 400);
    }

    @Test
    void aGalleryKeepsTheOriginalImageOrderAndSurvivesADeletedFile() throws Exception {
        call(author, "PUT", "/api/me/community-terms", null, 204);
        var first = upload(author, png(16, 10), 201);
        var second = upload(author, png(12, 12), 201);
        var missing = upload(author, png(8, 8), 201);
        var media = List.of(Map.of("id", first.get("id").asLong(), "alt", "Wide"),
                Map.of("id", missing.get("id").asLong(), "alt", "Missing"),
                Map.of("id", second.get("id").asLong(), "alt", "Square"));
        long post = publish(author, "photos", Map.of("media", media), 201).get("id").asLong();
        String path = POSTS + "/" + post + "/reports";
        Files.delete(stored(missing));
        call(viewer, "POST", path, Map.of("reasonCode", "OTHER"), 204);
        Files.delete(stored(first));
        call(member("Second"), "POST", path, Map.of("reasonCode", "SPAM"), 204);

        assertThat(jdbc.sql("""
                SELECT a.source FROM report_attachment a JOIN social_report r ON r.id = a.report_id
                WHERE r.post_id = ? AND r.evidence->'attachments'->>a.position::int = a.source
                ORDER BY r.id, a.position
                """).param(post).query(String.class).list()).containsExactly(
                        first.get("url").asString(), second.get("url").asString(),
                        first.get("url").asString(), second.get("url").asString());
    }

    @Test
    void theQueueGroupsReportsAndDoesNotResolveLaterEvidence() throws Exception {
        var moderator = member("Moderator", "moderator@example.test");
        long review = jdbc.sql("""
                INSERT INTO review(user_id, novel_id, rating, body, created_at, updated_at)
                VALUES (?, ?, 4, 'Original', now(), now()) RETURNING id
                """).params(author.id(), novel).query(Long.class).single();
        String path = "/api/community/REVIEW/" + review + "/reports";
        String queue = "/api/admin/reports";
        call(author, "POST", path, Map.of("reasonCode", "SPAM"), 400);
        call(viewer, "POST", path, Map.of("reasonCode", "IMPERSONATION"), 400);
        call(viewer, "POST", path, Map.of("reasonCode", "SPOILER"), 204);
        call(viewer, "POST", path, Map.of("reasonCode", "SPOILER"), 204);
        long first = get(moderator, queue + "?kind=REVIEW").at("/items/0/id").asLong();
        call(viewer, "GET", queue + "/" + first + "/submissions", null, 403);
        jdbc.sql("UPDATE review SET body = 'Edited' WHERE id = ?").param(review).update();
        call(member("Second"), "POST", path, Map.of("reasonCode", "SPAM"), 204);

        var grouped = get(moderator, queue + "?reason=SPOILER&kind=REVIEW").at("/items/0");
        assertThat(grouped.get("total").asLong()).isEqualTo(2);
        assertThat(grouped.get("counts").asString()).contains("SPAM", "SPOILER");
        jdbc.sql("DELETE FROM review WHERE id = ?").param(review).update();
        var rows = get(moderator, queue + "/" + grouped.get("id").asLong() + "/submissions");
        assertThat(rows.at("/items/0/snapshot").asString()).contains("Edited");
        assertThat(rows.at("/items/1/snapshot").asString()).contains("Original");
        call(moderator, "PUT", queue + "/" + first + "/reviewed", null, 204);
        assertThat(get(moderator, queue + "?kind=REVIEW").at("/items/0/total").asLong()).isOne();
        assertThat(get(moderator, queue + "?kind=REVIEW&reviewed=true").at("/items/0/id").asLong()).isEqualTo(first);
    }

    @Test
    void readersCanReportPublicCommentsButNeverPrivatePassages() throws Exception {
        long chapter = chapter(4);
        long comment = jdbc.sql("""
                INSERT INTO chapter_comment(chapter_id, user_id, body, created_at, updated_at)
                VALUES (?, ?, 'Thread', now(), now()) RETURNING id
                """).params(chapter, author.id()).query(Long.class).single();
        long passage = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset,
                    kind, body, created_at) VALUES (?, ?, 0, 'abc', 0, 2, 'COMMENT', 'Passage', now()) RETURNING id
                """).params(chapter, author.id()).query(Long.class).single();
        var body = Map.of("reasonCode", "SPAM");
        String path = "/api/community/PASSAGE_COMMENT/" + passage + "/reports";
        call(viewer, "POST", path, body, 404);
        jdbc.sql("UPDATE passage_annotation SET is_private = false WHERE id = ?").param(passage).update();
        call(viewer, "POST", path, body, 204);
        call(viewer, "POST", "/api/community/CHAPTER_COMMENT/" + comment + "/reports", body, 204);
        assertThat(jdbc.sql("SELECT evidence->>'body' FROM social_report WHERE reporter_id = ?")
                .param(viewer.id()).query(String.class).list()).containsExactlyInAnyOrder("Thread", "Passage");
    }

    @Test
    void hiddenReportedAndTakenDownPostsLeaveTheFeed() throws Exception {
        var moderator = member("Moderator", "moderator@example.test");
        call(author, "PUT", "/api/me/community-terms", null, 204);
        long post = publish(author, "note", Map.of("text", "Ch. 9 reveals it", "novelId", novel), 201).get("id").asLong();

        call(viewer, "PUT", POSTS + "/" + post + "/hidden", null, 204);
        assertThat(get(viewer, COMMUNITY).get("items").size()).isZero();
        call(viewer, "DELETE", POSTS + "/" + post + "/hidden", null, 204);
        call(viewer, "POST", POSTS + "/" + post + "/reports", Map.of("reasonCode", "SPOILER"), 204);
        assertThat(get(viewer, COMMUNITY).get("items").size()).isZero();
        assertThat(get(moderator, "/api/admin/social/reports").at("/items/0/reasonCode").asString()).isEqualTo("SPOILER");

        call(moderator, "PUT", "/api/admin/social/posts/" + post + "/chapter", Map.of("chapterId", chapter(9)), 204);
        assertThat(get(moderator, "/api/admin/social/reports").get("items").size()).isZero();
        assertThat(get(author, POSTS + "/" + post).at("/book/chapterNumber").asInt()).isEqualTo(9);
        call(moderator, "PUT", "/api/admin/social/posts/" + post + "/hidden", null, 204);
        call(moderator, "GET", POSTS + "/" + post, null, 404);
        assertThat(get(author, POSTS + "/" + post).get("takenDown").asBoolean()).isTrue();
        call(viewer, "POST", POSTS + "/" + post + "/reports", Map.of(), 400);
    }

    @Test
    void aMemberMayBurstUntilTheConfiguredWindowIsFull() throws Exception {
        call(author, "PUT", "/api/me/community-terms", null, 204);
        jdbc.sql("INSERT INTO community_usage VALUES (?, 'POST', now() + interval '1 minute', 60)")
                .param(author.id()).update();

        var error = publish(author, "twenty-first", Map.of("text", "One more"), 429);
        assertThat(error.at("/code").asString()).isEqualTo("TOO_MANY_REQUESTS");
        assertThat(jdbc.sql("SELECT used FROM community_usage WHERE user_id = ? AND action = 'POST'").param(author.id()).query(Integer.class).single()).isEqualTo(60);

        jdbc.sql("UPDATE community_usage SET resets_at = now() - interval '1 second' WHERE user_id = ?").param(author.id()).update();

        assertThat(publish(author, "tomorrow", Map.of("text", "One more"), 201).get("kind").asString()).isEqualTo("NOTE");
    }

    @Test
    void theComposerSuggestsTheLastChapterAndTheNovelFinished() throws Exception {
        long first = chapter(1);
        long last = chapter(2);
        MemberRows rows = new MemberRows(jdbc);
        rows.library(viewer.id(), rows.edition(novel), Instant.now(), COMPLETED);
        rows.read(viewer.id(), first);
        rows.read(viewer.id(), last);
        JsonNode context = get(viewer, "/api/social/composer");

        assertThat(context.at("/chapter/chapterId").asLong()).isEqualTo(last);
        assertThat(context.at("/chapter/chapterRef/address").asString()).isEqualTo("/c/2");
        assertThat(context.at("/finished/novelId").asLong()).isEqualTo(novel);
        assertThat(context.at("/finished/novelRef/address").asString()).isEqualTo("novel-" + novel);
        assertThat(context.get("imagesAllowed").asBoolean()).isTrue();
    }

    @Test
    void aNovelItsSiteHasNotCompletedIsNotSuggestedAsFinished() throws Exception {
        long last = chapter(1);
        MemberRows rows = new MemberRows(jdbc);
        rows.library(viewer.id(), rows.edition(novel), Instant.now(), ONGOING);
        rows.read(viewer.id(), last);
        JsonNode context = get(viewer, "/api/social/composer");

        assertThat(context.at("/chapter/chapterId").asLong()).isEqualTo(last);
        assertThat(context.at("/finished/novelId").isMissingNode()).isTrue();
    }

    @Test
    void aWorkMergedFromALongerSourceIsFinishedAtTheLastChapterOfTheEditionTheMemberReads() throws Exception {
        long last = chapter(1);
        jdbc.sql("""
                WITH merged AS (
                    INSERT INTO novel_editions (novel_id, source, address, language, merged_at)
                    VALUES (?, 'romans', '/roman/' || ?, 'fr', now()) RETURNING id, novel_id)
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, number, 'Title', now(), '/c/' || number FROM merged, generate_series(1, 3) AS number
                """).params(novel, novel).update();
        MemberRows rows = new MemberRows(jdbc);
        rows.library(viewer.id(), rows.edition(novel), Instant.now(), COMPLETED);
        rows.read(viewer.id(), last);

        assertThat(get(viewer, "/api/social/composer").at("/finished/novelId").asLong()).isEqualTo(novel);
    }

    private Path stored(JsonNode image) {
        return Path.of("build/test-uploads").resolve(image.get("url").asString().substring("/uploads/".length()));
    }

    private static byte[] png(int width, int height) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", bytes);

        return bytes.toByteArray();
    }

    private Member member(String name) {
        String pseudo = name + UUID.randomUUID().toString().substring(0, 8);

        return member(pseudo, pseudo + "@example.test");
    }

    private Member member(String pseudo, String email) {
        long id = jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single();
        users.add(id);

        return new Member(id, email);
    }

    private long chapter(int number) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, ?, 'Title', now(), '/c/' || ?
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).params(number, number, novel).query(Long.class).single();
    }

    private JsonNode get(Member member, String path) throws Exception {
        return call(member, "GET", path, null, 200);
    }

    private JsonNode publish(Member member, String key, Object body, int expected) throws Exception {
        return perform(json(request(HttpMethod.POST, POSTS), body).header("Idempotency-Key", key), member, expected);
    }

    private JsonNode upload(Member member, byte[] image, int expected) throws Exception {
        var file = new MockMultipartFile("image", "picture.png", "image/png", image);

        return perform(multipart("/api/social/media").file(file), member, expected);
    }

    private JsonNode call(Member member, String method, String path, @Nullable Object body, int expected) throws Exception {
        return perform(json(request(HttpMethod.valueOf(method), path), body), member, expected);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, @Nullable Object body) {
        return body == null ? builder : builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));
    }

    private JsonNode perform(AbstractMockHttpServletRequestBuilder<?> builder, Member member, int expected) throws Exception {
        var result = mvc.perform(builder.with(user(member.email()))).andExpect(status().is(expected)).andReturn();

        if (expected == 429) assertThat(result.getResponse().getHeader("Retry-After")).matches("[1-9][0-9]*");

        String response = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

        return response.isEmpty() ? JSON.nullNode() : JSON.readTree(response);
    }

    private record Member(long id, String email) {}
}
