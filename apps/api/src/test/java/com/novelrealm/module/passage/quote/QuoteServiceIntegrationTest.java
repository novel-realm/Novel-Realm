package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * The photo of a quote card goes only once the deletion of its quote commits (#198): each deletion runs in a
 * transaction of its own, against the PostgreSQL container and the test uploads.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class QuoteServiceIntegrationTest {

    private static final Path UPLOADS = Path.of("build/test-uploads");
    private static final QuoteListRequest EVERY_QUOTE = new QuoteListRequest(null, null, null, 0, 0, 20, null);
    private static final String DESIGN = """
            {"schema": 2, "look": {"template": "PAGE", "tint": "AUTO"}, "ratio": "PORTRAIT",
             "picture": {"source": "PHOTO", "zoom": 1}, "signature": {"chapterTitle": true, "author": true, "reader": false}}
            """;

    @Autowired private JdbcClient jdbc;
    @Autowired private QuoteService quotes;
    @Autowired private QuoteChangeService changes;
    @Autowired private QuoteCollectionService collection;
    @Autowired private TransactionTemplate transaction;

    private String email;
    private long member;
    private long novel;
    private long chapter;
    private long quote;
    private Path photo;

    @BeforeEach
    void createQuoteWithPhoto() throws IOException {
        String pseudo = "quote-" + UUID.randomUUID().toString().substring(0, 8);
        email = pseudo + "@probe.test";
        member = jdbc.sql("""
                INSERT INTO users(pseudo, email, provider, created_at, updated_at)
                VALUES (?, ?, 'LOCAL', now(), now()) RETURNING id
                """).params(pseudo, email).query(Long.class).single();
        novel = jdbc.sql("""
                WITH novel AS (
                    INSERT INTO novels(title, author, created_at, updated_at)
                    VALUES ('Tides', 'Iris Vey', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """).query(Long.class).single();
        chapter = jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                SELECT novel_id, id, 1, 'The dyke', now(), '/c/1'
                FROM novel_editions WHERE novel_id = ? RETURNING id
                """).param(novel).query(Long.class).single();
        quote = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset,
                    kind, quoted_text, created_at)
                VALUES (?, ?, 0, 'hash', 0, 7, 'QUOTE', 'The sea', now()) RETURNING id
                """).params(chapter, member).query(Long.class).single();

        String url = "/uploads/quote-cards/u" + member + "-" + UUID.randomUUID() + ".jpg";
        photo = UPLOADS.resolve(url.substring("/uploads/".length()));
        Files.createDirectories(photo.getParent());
        Files.write(photo, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        jdbc.sql("INSERT INTO quote_card(quote_id, design, photo_url) VALUES (?, '{}', ?)").params(quote, url).update();
    }

    @AfterEach
    void removeQuoteAndPhoto() throws IOException {
        Works.remove(jdbc, List.of(novel));
        jdbc.sql("DELETE FROM users WHERE id = ?").param(member).update();
        Files.deleteIfExists(photo);
    }

    @Test
    void aQuoteOfTheChapterComesWithItsCardAndItsPostUntilItIsDeleted() {
        jdbc.sql("UPDATE quote_card SET design = ? WHERE quote_id = ?").params(DESIGN, quote).update();
        long post = jdbc.sql("""
                INSERT INTO social_post(author_id, kind, novel_id, chapter_id, quote_id) VALUES (?, 'QUOTE', ?, ?, ?)
                RETURNING id
                """).params(member, novel, chapter, quote).query(Long.class).single();

        assertThat(collection.listInChapter(email, chapter)).singleElement().satisfies(kept -> {
            assertThat(kept.quote()).isEqualTo(collection.list(email, EVERY_QUOTE).getContent().getFirst());
            assertThat(kept.quote().publishedPostId()).isEqualTo(post);
            assertThat(kept.quote().card()).isNotNull();
        });

        changes.delete(email, quote);

        assertThat(collection.listInChapter(email, chapter)).isEmpty();
    }

    @Test
    void aLookbackLongerThanTheHistoryOfTheLibraryIncludesEveryQuote() {
        var history = new QuoteListRequest(null, null, null, Integer.MAX_VALUE, 0, 20, null);

        assertThat(collection.list(email, history)).extracting(QuoteResponse::id).containsExactly(quote);
    }

    @Test
    void repeatedNovelFiltersFollowMergesWithoutOpeningAnUnknownSelection() {
        long absorbed = -novel;
        long older = absorbed - 1;
        jdbc.sql("""
                INSERT INTO work_merge(kept_novel_id, absorbed_novel_id, absorbed_title)
                VALUES (?, ?, 'Old'), (?, ?, 'Older')
                """).params(novel, absorbed, absorbed, older).update();

        try {
            var selection = new QuoteListRequest(null, "sea", null, 0, 0, 20, List.of(older, absorbed));
            var unknown = new QuoteListRequest(null, null, null, 0, 0, 20, List.of(older - 1));

            assertThat(collection.list(email, selection)).extracting(QuoteResponse::id).containsExactly(quote);
            assertThat(collection.list(email, unknown)).isEmpty();
        } finally {
            jdbc.sql("DELETE FROM work_merge WHERE absorbed_novel_id IN (?, ?)").params(absorbed, older).update();
        }
    }

    @Test
    void concurrentSavesOfOneSelectionKeepOneQuote() throws Exception {
        int calls = 6;
        ExecutorService pool = Executors.newFixedThreadPool(calls);
        CountDownLatch start = new CountDownLatch(1);
        List<Boolean> created = new ArrayList<>();
        CreateQuoteRequest selection = new CreateQuoteRequest(0, 4, 7, null, "ret", BlockHashes.of("Secret line"),
                null, null, null);

        try {
            List<CompletableFuture<Boolean>> saves = IntStream.range(0, calls)
                    .mapToObj(attempt -> CompletableFuture.supplyAsync(() -> {
                        await(start);

                        return quotes.create(email, chapter, null, selection).created();
                    }, pool))
                    .toList();
            start.countDown();

            for (CompletableFuture<Boolean> save : saves) {
                created.add(save.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(created).containsOnlyOnce(true);
        assertThat(jdbc.sql("SELECT count(*) FROM passage_annotation WHERE chapter_id = ? AND start_offset = 4")
                .param(chapter).query(Long.class).single()).isOne();
    }

    @Test
    void aSaveSentAgainUnderItsKeyIsStillTheOneThatCreatedTheQuoteAndNeverBringsItBack() {
        var selection = new CreateQuoteRequest(0, 4, 7, null, "ret", BlockHashes.of("Secret line"), null, null, null);
        var saved = quotes.create(email, chapter, "first", selection);
        var again = quotes.create(email, chapter, "first", selection);
        var later = quotes.create(email, chapter, "later", selection);

        assertThat(List.of(saved, again, later)).extracting(creation -> creation.quote().id())
                .containsOnly(saved.quote().id());
        assertThat(List.of(saved, again, later)).extracting(QuoteService.QuoteCreation::created)
                .containsExactly(true, true, false);

        changes.delete(email, saved.quote().id());

        assertThatThrownBy(() -> quotes.create(email, chapter, "first", selection))
                .isInstanceOfSatisfying(ApiException.class,
                        gone -> assertThat(gone.code()).isEqualTo(ErrorKind.Platform.RESOURCE_GONE));
        assertThat(collection.listInChapter(email, chapter)).extracting(kept -> kept.quote().id())
                .containsExactly(quote);
        assertThat(quotes.create(email, chapter, "later", selection).created()).isTrue();
    }

    @Test
    void aRolledBackQuoteDeletionKeepsTheCardPhoto() {
        transaction.executeWithoutResult(status -> {
            changes.delete(email, quote);
            status.setRollbackOnly();
        });

        assertThat(cards()).isOne();
        assertThat(photo).as("the photo the card still names").exists();
    }

    @Test
    void aCommittedQuoteDeletionDeletesTheCardPhoto() {
        changes.delete(email, quote);

        assertThat(cards()).isZero();
        assertThat(photo).doesNotExist();
    }

    /**
     * A photo saved while the quote is being deleted: the save holds the reader and the card, the deletion waits for
     * it, and must then delete the photo the save committed rather than the one it replaced.
     */
    @Test
    void aQuoteDeletedDuringAPhotoSaveLeavesNoPhoto() throws Exception {
        String replacement = "/uploads/quote-cards/u" + member + "-" + UUID.randomUUID() + ".jpg";
        Path saved = UPLOADS.resolve(replacement.substring("/uploads/".length()));
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch deletionWaits = new CountDownLatch(1);

        CompletableFuture<Void> save = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            jdbc.sql("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE").param(member).query(Long.class).single();
            write(saved);
            jdbc.sql("UPDATE quote_card SET photo_url = ? WHERE quote_id = ?").params(replacement, quote).update();
            holding.countDown();
            await(deletionWaits);
        }));

        holding.await(10, TimeUnit.SECONDS);
        CompletableFuture<Void> deletion = CompletableFuture.runAsync(() -> changes.delete(email, quote));
        waitForABlockedStatement();
        deletionWaits.countDown();
        save.get(10, TimeUnit.SECONDS);
        deletion.get(10, TimeUnit.SECONDS);

        assertThat(cards()).isZero();
        assertThat(saved).as("the photo the save committed").doesNotExist();
    }

    private void waitForABlockedStatement() throws InterruptedException {
        for (int attempt = 0; attempt < 100 && blockedStatements() == 0; attempt++) {
            Thread.sleep(50);
        }
    }

    private long blockedStatements() {
        return jdbc.sql("SELECT count(*) FROM pg_locks WHERE NOT granted").query(Long.class).single();
    }

    private static void write(Path file) {
        try {
            Files.write(file, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private long cards() {
        return jdbc.sql("SELECT count(*) FROM quote_card WHERE quote_id = ?").param(quote).query(Long.class).single();
    }
}
