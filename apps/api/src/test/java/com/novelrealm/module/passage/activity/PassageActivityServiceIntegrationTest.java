package com.novelrealm.module.passage.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.edition.CatalogueRetentionGateTest.Works;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.passage.annotation.PassageAnchorService;

/**
 * Toggles that commit, each in a transaction of its own as in production: the test runs outside the rolled-back
 * transaction of a {@code @DataJpaTest}, and removes the reader and the novel it created.
 */
@DataJpaTest
@Import({PostgresContainerConfiguration.class, CommunityPolicyService.class, PassageActivityService.class, PassageAnchorService.class,
        UserDirectoryService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PassageActivityServiceIntegrationTest {

    private static final String FIRE = "🔥";
    private static final String HEART = "❤️";
    /** The heart without its emoji presentation selector, as the validator let it be stored before. */
    private static final String BARE_HEART = "\u2764";
    /** The first and the last blocks hold the same text, as a repeated scene separator does. */
    private static final String TWIN = BlockHashes.of("Twin line");
    private static final String OTHER = BlockHashes.of("Other line");
    /** Odd, so that toggles run one after the other leave the emoji on the block. */
    private static final int TOGGLES = 7;

    @MockitoBean
    private CommunityReportService reports;

    @Autowired
    private PassageActivityService service;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private ChapterLookupService chapterCatalog;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private final String email = "reactor-" + suffix + "@probe.test";
    private JdbcClient jdbc;
    private long chapterId;

    @BeforeEach
    void createReaderAndChapter() {
        jdbc = JdbcClient.create(dataSource);
        jdbc.sql("""
                        INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                        VALUES (:pseudo, :email, 'LOCAL', now(), now())
                        """)
                .param("pseudo", "reactor-" + suffix)
                .param("email", email)
                .update();
        chapterId = jdbc.sql("""
                        WITH novel AS (
                            INSERT INTO novels (title, author, created_at, updated_at)
                            VALUES (:title, 'Author', now(), now()) RETURNING id),
                        edition AS (
                            INSERT INTO novel_editions (novel_id, source, address, language)
                            SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id, id)
                        INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                        SELECT novel_id, id, 1, 'Chapter', now(), '/c/1' FROM edition RETURNING id
                        """)
                .param("title", "reactions-" + suffix)
                .query(Long.class)
                .single();
        when(chapterCatalog.exists(chapterId)).thenReturn(true);
    }

    @AfterEach
    void removeReaderAndNovel() {
        jdbc.sql("DELETE FROM users WHERE email = :email").param("email", email).update();
        Works.removeByTitle(jdbc, "reactions-" + suffix);
    }

    @Test
    void aReactionOnABlockLeavesTheReactionOnItsTwinAlone() {
        service.react(email, chapterId, reaction(0, FIRE));
        service.react(email, chapterId, reaction(2, FIRE));

        ChapterActivityResponse activity = service.activity(email, chapterId);

        List<EmojiTallyResponse> oneFire = List.of(new EmojiTallyResponse(FIRE, 1));
        assertThat(activity.blocks()).containsExactly(
                new BlockActivityResponse(0, 0, oneFire, List.of(FIRE)),
                new BlockActivityResponse(2, 0, oneFire, List.of(FIRE)));
    }

    @Test
    void aToggleRemovesTheBareFormOfTheEmojiStoredBeforeTheEmojisWereQualified() {
        jdbc.sql("""
                        INSERT INTO passage_annotation (chapter_id, user_id, block_index, text_hash, next_hash,
                            start_offset, end_offset, kind, emoji, created_at)
                        SELECT :chapter, id, 0, :hash, :next, 0, 0, 'REACTION', :emoji, now()
                        FROM users WHERE email = :email
                        """)
                .param("chapter", chapterId)
                .param("hash", TWIN)
                .param("next", OTHER)
                .param("emoji", BARE_HEART)
                .param("email", email)
                .update();

        assertThat(service.activity(email, chapterId).blocks()).containsExactly(
                new BlockActivityResponse(0, 0, List.of(new EmojiTallyResponse(HEART, 1)), List.of(HEART)));
        assertThat(service.react(email, chapterId, reaction(0, HEART)).reactions()).isEmpty();
        assertThat(service.activity(email, chapterId).blocks()).isEmpty();
    }

    @Test
    void togglesOfOneReaderAtOnceRunOneAfterTheOther() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(TOGGLES);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Void> toggle = () -> {
            start.await();
            service.react(email, chapterId, reaction(0, FIRE));

            return null;
        };

        try {
            List<Future<Void>> toggles = IntStream.range(0, TOGGLES).mapToObj(attempt -> pool.submit(toggle)).toList();
            start.countDown();

            for (Future<Void> attempt : toggles) {
                attempt.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(service.react(email, chapterId, reaction(0, FIRE)).reactions()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM passage_annotation WHERE chapter_id = :chapter")
                .param("chapter", chapterId)
                .query(Long.class)
                .single()).isZero();
    }

    /** A reaction on a block of the chapter "Twin line", "Other line", "Twin line", as the app anchors it. */
    private static ReactToPassageRequest reaction(int blockIndex, String emoji) {
        return blockIndex == 0
                ? new ReactToPassageRequest(blockIndex, emoji, TWIN, null, OTHER, null)
                : new ReactToPassageRequest(blockIndex, emoji, TWIN, OTHER, null, null);
    }
}
