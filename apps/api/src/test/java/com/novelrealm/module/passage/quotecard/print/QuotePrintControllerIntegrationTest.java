package com.novelrealm.module.passage.quotecard.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;

class QuotePrintControllerIntegrationTest extends QuotePrintControllerUploadTest {

    @Test
    void concurrentPhonesKeepOnePrintAndASecondSaveDoesNotReplaceThePublishedImage() throws Exception {
        var first = uploadFromTwoPhones();

        checkStoredPrint(first);

        var post = json(owner, POSTS, Map.of("quoteId", quote), 201);
        String path = POSTS + "/" + post.get("id").asLong();

        assertThat(upload(RECIPE.replace("\"chapter\":true", "\"chapter\":true,\"chapterTitle\":false"), true)).isEqualTo(first);
        var second = upload(RECIPE.replace("sea", "rain"), true);

        assertThat(second.get("id")).isNotEqualTo(first.get("id"));
        assertThat(exchange(get("/api/me/quotes"), owner, 200).at("/content/0/print")).isEqualTo(second);

        String gallery = "/api/members/" + users.getFirst() + "/posts?kind=QUOTE";
        assertThat(exchange(get(gallery), stranger, 200).at("/items/0/content/print")).isEqualTo(shared(second));
        assertThat(exchange(get(path), stranger, 200).at("/content/print")).isEqualTo(shared(first));
        json(owner, POSTS, Map.of("quoteId", quote, "printId", second.get("id").asLong()), 409);

        checkRemoval(path, first, second);
    }

    private JsonNode uploadFromTwoPhones() throws Exception {
        Callable<JsonNode> task = () -> upload(RECIPE, true);
        JsonNode first;

        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(task, task));
            first = results.getFirst().get();

            assertThat(results.getLast().get()).isEqualTo(first);
        }

        return first;
    }

    private void checkStoredPrint(JsonNode first) throws IOException {
        assertThat(first.at("/recipe/look/ground").asString()).isEqualTo("sea");
        assertThat(first.at("/recipe/words/marks/0/pen").asString()).isEqualTo("new-pen");
        assertThat(first.at("/width").asInt()).isEqualTo(1080);
        assertThat(first.at("/height").asInt()).isEqualTo(1350);

        assertThat(Files.readAllBytes(stored(first.get("photoUrl").asString()))).startsWith((byte) 0xff, (byte) 0xd8);

        assertThat(jdbc.sql("SELECT used FROM community_usage WHERE user_id = ? AND action = 'IMAGE'")
                .param(users.getFirst()).query(Integer.class).single()).isOne();
    }

    private void checkRemoval(String path, JsonNode first, JsonNode second) throws Exception {
        exchange(delete("/api/quotes/" + quote), owner, 204);

        assertThat(exchange(get(path), stranger, 200).at("/content/print")).isEqualTo(shared(first));
        assertThat(stored(first.get("imageUrl").asString())).exists();
        assertThat(stored(second.get("imageUrl").asString())).doesNotExist();

        exchange(delete(path), owner, 204);
        expire();

        assertThat(stored(first.get("imageUrl").asString())).doesNotExist();
    }

    @Test
    void anUploadWaitingForDeletionCannotRecreateTheCard(@Autowired TransactionTemplate transactions) throws Exception {
        var request = form(RECIPE, image("jpg", 1080, 1350), true);

        try (var pool = Executors.newSingleThreadExecutor()) {
            var upload = transactions.execute(status -> {
                jdbc.sql("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE").param(users.getFirst()).query(Long.class).single();
                jdbc.sql("DELETE FROM passage_annotation WHERE id = ?").param(quote).update();
                var waiting = pool.submit(() -> exchange(request, owner, 404));

                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);

                while (!jdbc.sql("""
                        SELECT EXISTS (SELECT FROM pg_locks WHERE NOT granted
                            AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                        """).query(Boolean.class).single()) {
                    assertThat(System.nanoTime()).isLessThan(deadline);
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
                }

                return waiting;
            });

            assertThat(upload.get(10, TimeUnit.SECONDS).get("code").asString()).isEqualTo("QUOTE_NOT_FOUND");
        }

        assertThat(jdbc.sql("SELECT id FROM quote_print WHERE source_id = ?").param(quote).query(Long.class).list()).isEmpty();
    }

    @Test
    void profilePinsAndRevealsUseTheLiveCardWithTheSameAudienceAsTheGrid() throws Exception {
        var original = upload(RECIPE, true);
        var post = json(owner, POSTS, Map.of("quoteId", quote), 201);
        String path = POSTS + "/" + post.get("id").asLong();
        String tile = path + "/profile-quote";
        var current = upload(RECIPE.replace("sea", "forest"), true);

        assertThat(exchange(get(tile), stranger, 200).at("/content/print")).isEqualTo(shared(current));
        assertThat(exchange(get(tile + "?preview=true"), owner, 200).at("/content/print")).isEqualTo(shared(current));

        exchange(get(tile + "?preview=true"), stranger, 404);
        jdbc.sql("UPDATE social_preference SET private_profile = true WHERE user_id = ?").param(users.getFirst()).update();
        exchange(get(tile + "?reveal=true"), stranger, 404);
        assertThat(exchange(get(tile + "?reveal=true"), owner, 200).at("/content/print")).isEqualTo(current);

        exchange(delete("/api/quotes/" + quote), owner, 204);
        assertThat(exchange(get(tile), owner, 200).at("/content/print")).isEqualTo(original);
        exchange(delete(path), owner, 204);
        exchange(get(tile), owner, 404);
    }

    @Test
    void aReportKeepsTheCardOfTheFeedAndTheOneOfTheProfile() throws Exception {
        var published = upload(RECIPE, true);
        String path = POSTS + "/" + json(owner, POSTS, Map.of("quoteId", quote), 201).get("id").asLong();
        var live = upload(RECIPE.replace("sea", "field"), true);

        json(stranger, path + "/reports", Map.of("reasonCode", "HARASSMENT"), 204);

        assertThat(jdbc.sql("""
                SELECT a.source FROM report_attachment a JOIN social_report r ON r.id = a.report_id
                WHERE r.member_id = ? ORDER BY a.position
                """).param(users.getFirst()).query(String.class).list())
                .containsExactly(published.get("imageUrl").asString(), live.get("imageUrl").asString());
    }

    @Test
    void onlyTheOwnerCanPrintAnExistingQuoteAndSelectOneOfItsOwnPrints() throws Exception {
        var jpeg = image("jpg", 1080, 1080);
        exchange(form(RECIPE, jpeg, true), stranger, 404);
        var square = exchange(form(RECIPE.replace("4:5", "1:1"), jpeg, false), owner, 200);
        var story = exchange(form(RECIPE.replace("4:5", "9:16"), image("jpg", 1080, 1920), true), owner, 200);
        long other = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset,
                    kind, quoted_text, created_at)
                SELECT chapter_id, ?, 1, 'other', 0, 4, 'QUOTE', 'Book', now() FROM passage_annotation WHERE id = ? RETURNING id
                """).params(users.getLast(), quote).query(Long.class).single();

        json(stranger, POSTS, Map.of("quoteId", other, "printId", story.get("id").asLong()), 404);
        json(stranger, POSTS, Map.of("quoteId", quote), 404);
        var posted = json(owner, POSTS, Map.of("quoteId", quote, "printId", square.get("id").asLong()), 201);
        assertThat(posted.at("/content/print")).isEqualTo(square);
        assertThat(posted.at("/content/print/height").asInt()).isEqualTo(1080);
        assertThat(story.get("height").asInt()).isEqualTo(1920);

        exchange(delete("/api/quotes/" + quote), owner, 204);
        exchange(form(RECIPE, jpeg, true), owner, 404);
    }

    @Test
    void validationUsesTheBytesOfTheImageAndBoundsTheRecipeAndItsRanges() throws Exception {
        var jpeg = image("jpg", 1080, 1350);
        var wrongHeight = exchange(form(RECIPE, image("jpg", 1080, 1300), true), owner, 400);
        var wrongType = exchange(form(RECIPE, image("png", 1080, 1350), true), owner, 400);
        var invalid = exchange(form(RECIPE.replace("new-pen", "x".repeat(65)), jpeg, true), owner, 400);

        assertThat(wrongHeight.get("code").asString()).isEqualTo("QUOTE_PRINT_IMAGE");
        assertThat(wrongType.get("code").asString()).isEqualTo("UPLOAD_UNSUPPORTED_FORMAT");
        assertThat(invalid.get("code").asString()).isEqualTo("VALIDATION_FAILED");

        exchange(form(RECIPE + " ".repeat(12288), jpeg, true), owner, 400);
        exchange(form(RECIPE.replace("0.8", "4.1"), jpeg, true), owner, 400);
        exchange(form(RECIPE.replace("\"end\":4", "\"end\":11"), jpeg, true), owner, 400);
        exchange(form(RECIPE, image("jpg", 920, 1080), true), owner, 400);
        assertThat(jdbc.sql("SELECT id FROM quote_print WHERE quote_id = ?").param(quote).query(Long.class).list()).isEmpty();
    }
}
