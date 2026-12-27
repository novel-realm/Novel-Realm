package com.novelrealm.module.catalog.locator;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

import com.novelrealm.PostgresContainerConfiguration;

/**
 * The locators on PostgreSQL, through a data source that counts the statements: a page names many works and chapters,
 * and its locators cost one statement per kind, never one per row.
 */
@DataJpaTest
@Import(PostgresContainerConfiguration.class)
public class LocatorServiceTest {

    private static final int PAGE = 30;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private DataSource dataSource;

    private int statements;
    private LocatorService locators;

    @BeforeEach
    void countedLocators() {
        locators = new LocatorService(new LocatorRepository(JdbcClient.create(counted(dataSource))));
    }

    @Test
    void aWorkIsLocatedAtItsOwnEditionAndAnIdAMergeAbsorbedAtTheWorkThatHoldsItsEditionsNow() {
        long kept = work("Kept");
        long own = edition(kept, "/fiction/kept", null);
        edition(kept, "/fiction/brought", "now()");
        long absorbed = work("Absorbed");
        jdbc.sql("DELETE FROM novels WHERE id = ?").param(absorbed).update();
        jdbc.sql("INSERT INTO work_merge (kept_novel_id, absorbed_novel_id, absorbed_title) VALUES (?, ?, 'Absorbed')")
                .params(kept, absorbed).update();

        LocatorProjection located = locators.locate(List.of(kept, absorbed, -1L), id -> id);

        assertThat(located.novel(kept)).isEqualTo(
                new NovelRefResponse(kept, own, "royalroad", "/fiction/kept", "en", "Kept", "https://cdn.example/c.jpg"));
        assertThat(located.novel(absorbed)).isEqualTo(located.novel(kept));
        assertThat(located.novel(-1L)).isNull();
        assertThat(located.novel(null)).isNull();
    }

    @Test
    void aChapterIsLocatedInTheEditionThatHoldsItAndAnUnknownOneFallsBackToTheWork() {
        long work = work("Saga");
        long own = edition(work, "/fiction/saga", null);
        long brought = edition(work, "/fiction/saga-fr", "now()");
        long chapter = chapter(work, brought, 1, "/chapter/one");
        long unknown = -1L;
        List<Book> books = List.of(new Book(work, chapter), new Book(work, unknown));

        LocatorProjection located = locators.locate(books, Book::novelId, Book::chapterId);

        assertThat(located.novel(work, chapter)).extracting(NovelRefResponse::editionId).isEqualTo(brought);
        assertThat(located.chapter(chapter)).isEqualTo(
                new ChapterRefResponse(chapter, "/chapter/one", new BigDecimal("1.00"), 1, "Chapter 1"));
        assertThat(located.chapter(unknown)).isNull();
        assertThat(located.novel(work, unknown)).extracting(NovelRefResponse::editionId).isEqualTo(own);
    }

    @Test
    void aPageOfManyWorksAndChaptersIsLocatedInOneStatementPerKind() {
        List<Book> page = new ArrayList<>();

        IntStream.range(0, PAGE).forEach(index -> {
            long work = work("Work " + index);
            long edition = edition(work, "/fiction/" + index, null);
            page.add(new Book(work, chapter(work, edition, 1, "/chapter/" + index)));
            page.add(new Book(work("Other " + index), null));
        });

        edition(Objects.requireNonNull(page.get(1).novelId()), "/fiction/other", null);
        statements = 0;

        LocatorProjection located = locators.locate(page, Book::novelId, Book::chapterId);

        assertThat(statements).isEqualTo(2);
        assertThat(page).filteredOn(book -> book.chapterId() != null)
                .allSatisfy(book -> assertThat(located.chapter(book.chapterId())).isNotNull());
        assertThat(located.novel(page.get(1).novelId())).isNotNull();
    }

    @Test
    void aPageThatNamesNoBookReadsNothing() {
        statements = 0;

        LocatorProjection located = locators.locate(List.of(new Book(null, null)), Book::novelId, Book::chapterId);

        assertThat(located).isSameAs(LocatorProjection.NONE);
        assertThat(statements).isZero();
    }

    @Test
    void anEditionIsLocatedInTheWorkThatHoldsItNowInOneStatementAndNoneAsksNothing() {
        long kept = work("Kept");
        long brought = edition(kept, "/fiction/brought", "now()");
        statements = 0;

        Map<Long, NovelRefResponse> located = locators.editions(List.of(brought, -1L));

        assertThat(located).containsOnlyKeys(brought);
        assertThat(located.get(brought)).isEqualTo(new NovelRefResponse(kept, brought, "royalroad", "/fiction/brought",
                "en", "Kept", "https://cdn.example/c.jpg"));
        assertThat(statements).isOne();
        assertThat(locators.editions(List.of())).isEmpty();
        assertThat(statements).isOne();
    }

    private long work(String title) {
        return jdbc.sql("""
                INSERT INTO novels (title, author, cover_image_url, created_at, updated_at)
                VALUES (?, 'Author', 'https://cdn.example/c.jpg', now(), now()) RETURNING id
                """).param(title).query(Long.class).single();
    }

    private long edition(long work, String address, @Nullable String mergedAt) {
        return jdbc.sql("""
                INSERT INTO novel_editions (novel_id, source, address, language, merged_at)
                VALUES (?, 'royalroad', ?, 'en', %s) RETURNING id
                """.formatted(mergedAt == null ? "NULL" : mergedAt)).params(work, address).query(Long.class).single();
    }

    private long chapter(long work, long edition, int number, String address) {
        return jdbc.sql("""
                INSERT INTO chapters (novel_id, edition_id, chapter_number, title, source_number, address, created_at)
                VALUES (?, ?, ?, 'Chapter ' || ?, ?, ?, now()) RETURNING id
                """).params(Arrays.asList(work, edition, number, number, number, address)).query(Long.class)
                .single();
    }

    /** A data source on the test's transaction whose connections count the statements they prepare. */
    private DataSource counted(DataSource target) {
        DataSource transactional = new TransactionAwareDataSourceProxy(target);

        return proxy(DataSource.class, (method, args) -> {
            Object result = invoke(transactional, method, args);

            return result instanceof Connection connection ? countedConnection(connection) : result;
        });
    }

    private Connection countedConnection(Connection connection) {
        return proxy(Connection.class, (method, args) -> {
            if (method.getName().startsWith("prepare") || "createStatement".equals(method.getName())) {
                statements++;
            }

            return invoke(connection, method, args);
        });
    }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> call.on(method, args)));
    }

    private static @Nullable Object invoke(Object target, Method method, Object @Nullable [] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    private interface Call {
        @Nullable Object on(Method method, Object @Nullable [] args) throws Throwable;
    }

    private record Book(@Nullable Long novelId, @Nullable Long chapterId) {}

    /**
     * A {@link LocatorService} over locators a unit test declares, which counts the lookups it answers: an assembler that
     * locates a page in one batch asks once per kind, whatever the size of the page.
     */
    public static final class FixedLocators {

        private final Map<Long, LocatorProjection.NovelPlace> novels = new HashMap<>();
        private final Map<Long, LocatorProjection.ChapterPlace> chapters = new HashMap<>();
        private int lookups;

        private final LocatorService service = new LocatorService(
                new LocatorRepository(JdbcClient.create(new SimpleDriverDataSource())) {

                    @Override
                    Map<Long, LocatorProjection.NovelPlace> novels(Collection<Long> novelIds) {
                        lookups++;

                        return pick(novels, novelIds);
                    }

                    @Override
                    Map<Long, LocatorProjection.ChapterPlace> chapters(Collection<Long> chapterIds) {
                        lookups++;

                        return pick(chapters, chapterIds);
                    }
                });

        public LocatorService service() {
            return service;
        }

        /** The default edition of the work, which the service answers for it. */
        public NovelRefResponse novel(long novelId, long editionId) {
            NovelRefResponse novel = edition(novelId, editionId);
            novels.put(novelId, new LocatorProjection.NovelPlace(novel, "Writer"));

            return novel;
        }

        /** The chapter, in the edition the service answers for it. */
        public ChapterRefResponse chapter(long chapterId, long novelId, long editionId) {
            ChapterRefResponse chapter = new ChapterRefResponse(chapterId, "/chapter/" + chapterId,
                    BigDecimal.valueOf(chapterId), (int) chapterId, "Chapter " + chapterId);
            var book = new LocatorProjection.NovelPlace(edition(novelId, editionId), "Writer");
            chapters.put(chapterId, new LocatorProjection.ChapterPlace(book, chapter));

            return chapter;
        }

        /** The edition the service answers for the chapter. */
        public NovelRefResponse editionOf(long chapterId) {
            return Objects.requireNonNull(chapters.get(chapterId)).book().novel();
        }

        /** How many lookups the service made, one per kind of a batch. */
        public int lookups() {
            return lookups;
        }

        private static NovelRefResponse edition(long novelId, long editionId) {
            return new NovelRefResponse(novelId, editionId, "royalroad", "/fiction/" + editionId, "en", "Work " + novelId,
                    null);
        }

        private static <T> Map<Long, T> pick(Map<Long, T> known, Collection<Long> ids) {
            return ids.stream().filter(known::containsKey).collect(Collectors.toMap(id -> id, known::get));
        }
    }
}
