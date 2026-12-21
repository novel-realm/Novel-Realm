package com.novelrealm.module.catalog.curation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

@SpringBootTest(properties = "app.admin-emails=" + WorkMergeGateTest.ADMIN)
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class WorkMergeGateTest {

    static final String ADMIN = "curator@merge.test";
    private static final String MERGE = "/api/admin/works/merge";
    private static final JsonMapper JSON = JsonMapper.shared();
    // A novel completed at its site, as Mihon numbers its status.
    private static final int COMPLETED = 2;

    @Autowired private JdbcClient jdbc;
    @Autowired private MockMvc mvc;

    private final List<Long> users = new ArrayList<>();
    private final List<Long> works = new ArrayList<>();
    private String reader;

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

    @Test
    void theKeptWorkTakesTheEditionsAndChaptersOfTheAbsorbedWorkWhoseIdLeadsToIt() throws Exception {
        long kept = work("Kept");
        long absorbed = work("Absorbed");
        List<Long> keptChapters = chapters(kept, 2);
        List<Long> absorbedChapters = chapters(absorbed, 3);

        JsonNode merge = merge(ADMIN, kept, absorbed, 200);

        assertThat(merge.get("keptNovelId").asLong()).isEqualTo(kept);
        assertThat(merge.get("absorbedTitle").asString()).isEqualTo("Absorbed");
        assertThat(count("SELECT count(*) FROM novels WHERE id = ?", absorbed)).isZero();
        assertThat(count("SELECT count(*) FROM novel_editions WHERE novel_id = ?", kept)).isEqualTo(2);
        assertThat(jdbc.sql("SELECT id FROM chapters WHERE novel_id = ? ORDER BY id").param(kept)
                .query((row, number) -> row.getLong("id")).list())
                .containsExactlyElementsOf(concat(keptChapters, absorbedChapters));
        JsonNode locator = read(get("/api/novels/" + absorbed));
        assertThat(locator.get("novelId").asLong()).isEqualTo(kept);
        assertThat(locator.get("editionId").asLong())
                .isEqualTo(count("SELECT id FROM novel_editions WHERE novel_id = ? AND merged_at IS NULL", kept));
        assertThat(locator.get("title").asString()).isEqualTo("Kept");
        mvc.perform(get("/api/novels/" + (absorbed + 1_000_000)).with(user(reader))).andExpect(status().isNotFound());
    }

    @Test
    void theReviewsAndCommentCountsOfAnAbsorbedIdAreThoseOfTheKeptWork() throws Exception {
        long kept = work("Kept");
        long absorbed = work("Absorbed");
        long readerId = users.getLast();
        jdbc.sql("INSERT INTO review (user_id, novel_id, rating, created_at, updated_at) VALUES (?, ?, 4, now(), now())")
                .params(readerId, absorbed).update();

        merge(ADMIN, kept, absorbed, 200);

        assertThat(read(get("/api/novels/" + absorbed + "/reviews/summary")).get("count").asLong()).isOne();
        assertThat(read(get("/api/novels/" + absorbed + "/reviews/me")).get("rating").asInt()).isEqualTo(4);
        assertThat(read(get("/api/novels/" + absorbed + "/reviews")).get("content").size()).isOne();
        assertThat(read(get("/api/novels/" + absorbed + "/comment-counts")).isObject()).isTrue();
    }

    @Test
    void theOriginalLinkEditsTheSharedReviewThroughTwoMergesAndDeletesOnlyThatReadersReview() throws Exception {
        long first = work("First");
        long next = work("Next");
        long kept = work("Kept");
        long review = read(writeReview(first, 0, 3)).get("id").asLong();
        long postId = jdbc.sql("""
                INSERT INTO social_post (author_id, kind, novel_id, review_id, rating)
                VALUES (?, 'REVIEW', ?, ?, 3) RETURNING id
                """).params(users.getLast(), first, review).query(Long.class).single();
        mvc.perform(writeReview(kept, 0, 2).with(user(ADMIN))).andExpect(status().isOk());

        merge(ADMIN, next, first, 200);
        merge(ADMIN, kept, next, 200);
        JsonNode edited = read(writeReview(first, review, 5));

        assertThat(edited.get("id").asLong()).isEqualTo(review);
        assertThat(edited.get("postId").asLong()).isEqualTo(postId);
        assertThat(read(get("/api/novels/" + kept + "/reviews/me")).get("rating").asInt()).isEqualTo(5);
        mvc.perform(delete("/api/novels/{id}/reviews/me", first).param("reviewId", Long.toString(review))
                .with(csrf()).with(user(reader))).andExpect(status().isNoContent());
        assertThat(read(get("/api/novels/" + next + "/reviews")).at("/content/0/userId").asLong()).isEqualTo(users.getFirst());
        assertThat(count("SELECT count(*) FROM review WHERE novel_id = ?", kept)).isOne();
    }

    @Test
    void neitherAnOldEditNorADelayedDeleteCanReplaceTheReviewKeptByTheMerge() throws Exception {
        long absorbed = work("Absorbed");
        long kept = work("Kept");
        long lost = read(writeReview(absorbed, 0, 2)).get("id").asLong();
        long winner = read(writeReview(kept, 0, 5)).get("id").asLong();

        merge(ADMIN, kept, absorbed, 200);

        mvc.perform(writeReview(absorbed, lost, 1).with(user(reader))).andExpect(status().isConflict());
        mvc.perform(writeReview(absorbed, 0, 3).with(user(reader))).andExpect(status().isConflict());
        mvc.perform(put("/api/novels/{id}/reviews", absorbed).with(csrf()).with(user(reader))
                .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":1}")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/novels/{id}/reviews/me", absorbed).with(csrf()).with(user(reader)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/novels/{id}/reviews/me", absorbed).param("reviewId", Long.toString(lost))
                .with(csrf()).with(user(reader))).andExpect(status().isNotFound());
        JsonNode current = read(get("/api/novels/" + absorbed + "/reviews/me"));
        assertThat(current.get("id").asLong()).isEqualTo(winner);
        assertThat(current.get("rating").asInt()).isEqualTo(5);
    }

    private static MockHttpServletRequestBuilder writeReview(long work, long expected, int rating) {
        return put("/api/novels/{id}/reviews", work).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":%d,\"expectedReviewId\":%d}".formatted(rating, expected));
    }

    @Test
    void theReadingTheMemberSyncedInTheAbsorbedEditionCountsForTheKeptWork() throws Exception {
        long kept = work("Kept");
        long absorbed = work("Absorbed");
        chapters(kept, 2);
        long last = chapters(absorbed, 3).getLast();
        long absorbedEdition = count("SELECT id FROM novel_editions WHERE novel_id = ?", absorbed);
        long readerId = users.getLast();
        MemberRows rows = new MemberRows(jdbc);
        rows.library(readerId, absorbedEdition, Instant.now(), COMPLETED);
        rows.read(readerId, last);

        merge(ADMIN, kept, absorbed, 200);

        JsonNode absorbedPage = lookup("merge-" + absorbed);
        JsonNode composer = read(get("/api/social/composer"));

        assertThat(absorbedPage.get("novelId").asLong()).isEqualTo(kept);
        assertThat(absorbedPage.get("editionId").asLong()).isEqualTo(absorbedEdition);
        assertThat(absorbedPage.get("readerCount").asLong()).isOne();
        assertThat(lookup("merge-" + kept).get("readerCount").asLong()).isOne();
        assertThat(composer.at("/finished/novelId").asLong()).isEqualTo(kept);
        assertThat(composer.at("/finished/novelRef/editionId").asLong())
                .isEqualTo(count("SELECT id FROM novel_editions WHERE novel_id = ? AND merged_at IS NULL", kept));
        assertThat(composer.at("/chapter/novelId").asLong()).isEqualTo(kept);
        assertThat(composer.at("/chapter/chapterRef/chapterId").asLong()).isEqualTo(last);
        assertThat(composer.at("/chapter/novelRef/editionId").asLong()).isEqualTo(absorbedEdition);
    }

    @Test
    void eachEditionOfTheKeptWorkListsItsOwnChaptersUnderTheIdsThePhonesHoldThemBy() throws Exception {
        long kept = work("Kept");
        long absorbed = work("Absorbed");
        List<Long> keptChapters = chapters(kept, 2);
        List<Long> absorbedChapters = chapters(absorbed, 3);
        long keptEdition = count("SELECT id FROM novel_editions WHERE novel_id = ?", kept);
        long absorbedEdition = count("SELECT id FROM novel_editions WHERE novel_id = ?", absorbed);

        merge(ADMIN, kept, absorbed, 200);

        JsonNode listed = read(post("/api/editions/chapters").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"editions\":[{\"editionId\":%d},{\"editionId\":%d}]}"
                        .formatted(keptEdition, absorbedEdition)));

        assertThat(listed.valueStream().map(edition -> edition.get("editionId").asLong()))
                .containsExactly(keptEdition, absorbedEdition);
        assertThat(chapterIds(listed.get(0))).containsExactlyElementsOf(keptChapters);
        assertThat(chapterIds(listed.get(1))).containsExactlyElementsOf(absorbedChapters);
    }

    @Test
    void aMergeAskedAgainAnswersTheSameMergeAndAnAbsorbedWorkTakesNoOther() throws Exception {
        long kept = work("Kept");
        long absorbed = work("Absorbed");
        long other = work("Other");

        JsonNode first = merge(ADMIN, kept, absorbed, 200);

        assertThat(merge(ADMIN, kept, absorbed, 200)).isEqualTo(first);
        assertThat(count("SELECT count(*) FROM work_merge WHERE absorbed_novel_id = ?", absorbed)).isOne();
        assertThat(code(merge(ADMIN, other, absorbed, 409))).isEqualTo("WORK_ABSORBED");
        assertThat(code(merge(ADMIN, absorbed, other, 409))).isEqualTo("WORK_ABSORBED");
        assertThat(code(merge(ADMIN, other, other, 400))).isEqualTo("WORK_MERGE_SAME_WORK");
        assertThat(code(merge(ADMIN, other, -1L, 400))).isEqualTo("VALIDATION_FAILED");
        assertThat(code(merge(ADMIN, other, Long.MAX_VALUE, 404))).isEqualTo("NOVEL_NOT_FOUND");
        assertThat(code(merge(reader, other, kept, 403))).isEqualTo("ADMIN_ONLY");
    }

    private JsonNode merge(String admin, long kept, long absorbed, int expected) throws Exception {
        MockHttpServletRequestBuilder request = post(MERGE).with(csrf()).with(user(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"keptNovelId\":%d,\"absorbedNovelId\":%d}".formatted(kept, absorbed));
        String body = mvc.perform(request).andExpect(status().is(expected)).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        return JSON.readTree(body);
    }

    private JsonNode read(MockHttpServletRequestBuilder request) throws Exception {
        String body = mvc.perform(request.with(user(reader))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        return JSON.readTree(body);
    }

    private JsonNode lookup(String address) throws Exception {
        return read(post("/api/sheets/lookup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entries\":[{\"source\":\"legacy\",\"address\":\"%s\"}]}".formatted(address))).get(0);
    }

    private static List<Long> chapterIds(JsonNode edition) {
        return edition.get("chapters").valueStream().map(chapter -> chapter.get("id").asLong()).toList();
    }

    private static String code(JsonNode error) {
        return error.get("code").asString();
    }

    private long count(String query, long id) {
        return jdbc.sql(query).param(id).query(Long.class).single();
    }

    private void member(String email) {
        String pseudo = "merge" + UUID.randomUUID().toString().substring(0, 8);

        users.add(jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(pseudo, email).query(Long.class).single());
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(users.getLast()).update();
    }

    /** A work and its edition. */
    private long work(String title) {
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

    private List<Long> chapters(long work, int count) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, number, 'Chapter ' || number, now(), '/c/' || number
                FROM novel_editions, generate_series(1, ?) AS number WHERE novel_id = ? ORDER BY number RETURNING id
                """).params(count, work).query((row, number) -> row.getLong("id")).list();
    }

    private static List<Long> concat(List<Long> first, List<Long> second) {
        List<Long> all = new ArrayList<>(first);
        all.addAll(second);

        return all;
    }
}
