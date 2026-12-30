package com.novelrealm.module.catalog.curation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;

import com.novelrealm.module.sync.link.MemberReadingGateTest.MemberRows;

class WorkMergeGateTest extends WorkMergeFixtureGateTest {

    // A novel completed at its site, as Mihon numbers its status.
    private static final int COMPLETED = 2;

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
        jdbc.sql("UPDATE novels SET author = 'Zogarth' WHERE id = ?").param(kept).update();
        jdbc.sql("INSERT INTO review (user_id, novel_id, rating, created_at, updated_at) VALUES (?, ?, 4, now(), now())")
                .params(readerId, absorbed).update();

        merge(ADMIN, kept, absorbed, 200);

        JsonNode summary = read(get("/api/novels/" + absorbed + "/reviews/summary"));

        assertThat(summary.get("count").asLong()).isOne();
        assertThat(summary.path("novelAuthor").asString()).isEqualTo("Zogarth");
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

        assertThat(absorbedPage.get("novelId").asLong()).isEqualTo(kept);
        assertThat(absorbedPage.get("editionId").asLong()).isEqualTo(absorbedEdition);
        assertThat(absorbedPage.get("readerCount").asLong()).isOne();
        assertThat(lookup("merge-" + kept).get("readerCount").asLong()).isOne();
    }

    /** Deleting a quote leaves the copy its post holds, which names the novel of the day it left. */
    @Test
    void aPublishedQuoteDeletedSinceCountsForTheKeptWork() throws Exception {
        long kept = work("Kept");
        long absorbed = work("Absorbed");
        long chapter = chapters(absorbed, 1).getFirst();
        long readerId = users.getLast();
        long quote = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind,
                    quoted_text, created_at)
                VALUES (?, ?, 0, 'hash', 0, 5, 'QUOTE', 'Words', now()) RETURNING id
                """).params(chapter, readerId).query(Long.class).single();
        jdbc.sql("INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id) VALUES (?, 'QUOTE', ?, ?, ?)")
                .params(readerId, absorbed, chapter, quote).update();
        jdbc.sql("DELETE FROM passage_annotation WHERE id = ?").param(quote).update();

        merge(ADMIN, kept, absorbed, 200);

        assertThat(count("SELECT count(*) FROM insight_mark WHERE novel_id = ?", kept)).isOne();
        jdbc.sql("DELETE FROM social_post WHERE author_id = ?").param(readerId).update();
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

    private static String code(JsonNode error) {
        return error.get("code").asString();
    }

    private static List<Long> concat(List<Long> first, List<Long> second) {
        List<Long> all = new ArrayList<>(first);
        all.addAll(second);

        return all;
    }
}
