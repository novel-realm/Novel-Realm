package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFlag;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPreference;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;

/**
 * The sync reads and writes a kind of rows with a few statements whatever their number: the statements a batch costs
 * are counted on the connections of the test, for 50 rows and for 500, and for each page of a pull of 12,000 chapters.
 * The times are logged, for the report of the lot, and bound only loosely, the machines of the tests varying.
 */
@Import(SyncServicePerformanceTest.CountedStatements.class)
class SyncServicePerformanceTest extends SyncServiceFixtureTest {

    private static final Logger log = LoggerFactory.getLogger(SyncServicePerformanceTest.class);
    private static final AtomicInteger STATEMENTS = new AtomicInteger();
    private static final int NOVELS = 300;
    private static final int CHAPTERS_PER_NOVEL = 40;
    private static final int STATEMENTS_PER_PAGE = 30;

    @Test
    void aBatchOf500RowsCostsTheStatementsOfABatchOf50() {
        Device phone = new Device(PHONE);
        phone.send(new Batch());

        int small = statementsOf(() -> phone.send(batchOf("/small", 10, 4)));
        long started = System.nanoTime();
        int large = statementsOf(() -> phone.send(batchOf("/large", 100, 4)));
        long applyMillis = (System.nanoTime() - started) / 1_000_000;
        int again = statementsOf(() -> phone.send(batchOf("/large", 100, 4)));

        log.info("Sync performance: a batch of 500 new rows applied and answered in {} ms, {} statements; 50 rows: {}",
                applyMillis, large, small);
        assertThat(large).isEqualTo(small);
        assertThat(again).isLessThanOrEqualTo(large);
        assertThat(applyMillis).isLessThan(10_000);
    }

    @Test
    void aFirstPullOf12000ChaptersComesPageByPageInFirstPullOrder() {
        Device phone = new Device(PHONE);
        phone.send(new Batch().category(new SyncCategoryPush(UUID.randomUUID(), new SyncText("Lu", 1), null,
                null, null)).preference(new SyncPreference("reader.fontSize", "16", 1)));
        phone.send(batchOf("/a", 125, CHAPTERS_PER_NOVEL));
        phone.send(batchOf("/b", 125, CHAPTERS_PER_NOVEL));
        phone.send(batchOf("/c", 50, CHAPTERS_PER_NOVEL));
        Device tablet = new Device(TABLET);
        List<SyncResponse> pages = new ArrayList<>();
        List<Integer> statements = new ArrayList<>();

        long started = System.nanoTime();

        do {
            statements.add(statementsOf(() -> pages.add(tablet.send(new Batch()))));
        } while (pages.getLast().more());

        long pullMillis = (System.nanoTime() - started) / 1_000_000;
        log.info("Sync performance: a first pull of {} novels and {} chapters in {} pages, {} ms, statements {}",
                NOVELS, NOVELS * CHAPTERS_PER_NOVEL, pages.size(), pullMillis, statements);
        assertThat(pages.getFirst().categories()).hasSize(1);
        assertThat(pages.getFirst().preferences()).hasSize(1);
        assertFirstPullOrder(pages);
        assertThat(statements).allSatisfy(count -> assertThat(count).isLessThanOrEqualTo(STATEMENTS_PER_PAGE));
        assertThat(pullMillis).isLessThan(30_000);
    }

    /** Every page within its limits, every novel before any chapter, and each row once. */
    private static void assertFirstPullOrder(List<SyncResponse> pages) {
        Set<String> novels = new HashSet<>();
        Set<String> chapters = new HashSet<>();

        for (SyncResponse page : pages) {
            int pageChapters = page.novels().stream().mapToInt(novel -> novel.chapters().size()).sum();
            page.novels().forEach(novel -> novels.add(novel.url()));
            page.novels().forEach(novel -> novel.chapters().forEach(chapter -> chapters.add(chapter.url())));

            assertThat(page.novels()).hasSizeLessThanOrEqualTo(200);
            assertThat(pageChapters).isLessThanOrEqualTo(5_000);
            assertThat(pageChapters == 0 || novels.size() == NOVELS).isTrue();
        }

        assertThat(pages.getLast().more()).isFalse();
        assertThat(pages.subList(0, pages.size() - 1)).allSatisfy(page -> assertThat(page.more()).isTrue());
        assertThat(novels).hasSize(NOVELS);
        assertThat(chapters).hasSize(NOVELS * CHAPTERS_PER_NOVEL);
        assertThat(pages).flatExtracting(SyncResponse::novels).extracting(SyncNovelPull::url)
                .filteredOn(url -> url.equals("/a/0")).hasSizeGreaterThan(1);
    }

    private static Batch batchOf(String prefix, int novels, int chaptersPerNovel) {
        Batch batch = new Batch();
        long now = System.currentTimeMillis();

        for (int novel = 0; novel < novels; novel++) {
            String url = prefix + "/" + novel;
            SyncChapterPush[] chapters = IntStream.range(0, chaptersPerNovel)
                    .mapToObj(chapter -> new SyncChapterPush(url + "/" + chapter, "Chapter " + chapter, chapter,
                            new SyncFlag(true, now), null, null, null, null, 1_000, null))
                    .toArray(SyncChapterPush[]::new);
            SyncNovelPush pushed = withChapters(withFavorite(novel(url), now, now), chapters);
            batch.novel(pushed);
        }

        return batch;
    }

    private static int statementsOf(Runnable sync) {
        int before = STATEMENTS.get();
        sync.run();

        return STATEMENTS.get() - before;
    }

    /** Counts the statements prepared on the connections of the data source. */
    @TestConfiguration(proxyBeanMethods = false)
    static class CountedStatements {

        @Bean
        static BeanPostProcessor countingDataSource() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    return bean instanceof DataSource source ? counted(source) : bean;
                }
            };
        }

        private static DataSource counted(DataSource source) {
            return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                    new Class<?>[] {DataSource.class}, (proxy, method, args) -> {
                        Object result = invoke(source, method, args);

                        return result instanceof Connection connection ? counted(connection) : result;
                    });
        }

        private static Connection counted(Connection connection) {
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                        if (method.getName().startsWith("prepare") || method.getName().equals("createStatement")) {
                            STATEMENTS.incrementAndGet();
                        }

                        return invoke(connection, method, args);
                    });
        }

        private static Object invoke(Object target, Method method, Object[] args)
                throws Throwable {
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException failure) {
                throw failure.getCause();
            }
        }
    }
}
