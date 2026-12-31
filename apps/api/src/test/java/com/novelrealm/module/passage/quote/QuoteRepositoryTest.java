package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.quote.QuoteRepository.ChapterQuoteCountProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.QuoteSearch;

@DataJpaTest
@Import(PostgresContainerConfiguration.class)
class QuoteRepositoryTest {

    private static final String EVERY_TEXT = "%";
    private static final PageRequest NEWEST_FIRST =
            PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "created_at", "id"));
    private static final Instant LAST_WEEK = Instant.parse("2026-11-26T00:00:00Z");

    @Autowired
    private TestEntityManager entities;

    @Autowired
    private QuoteRepository quotes;

    private long reader;
    private long novel;
    private long chapter;
    private long otherChapter;

    @BeforeEach
    void seed() {
        reader = user("reader");
        novel = novel("novel");
        chapter = chapter(novel, 1);
        otherChapter = chapter(novel("other"), 1);
    }

    @Test
    void listsTheQuotesOfTheReaderSinceTheDateTheNewestFirst() {
        quote(reader, chapter, "Old words", "2026-11-01T00:00:00Z");
        long recent = quote(reader, chapter, "Recent words", "2026-12-01T00:00:00Z");
        long newest = quote(reader, otherChapter, "Newest words", "2026-12-02T00:00:00Z");
        quote(user("other"), chapter, "Someone else", "2026-12-02T00:00:00Z");

        Page<PassageAnnotationEntity> page = quotes.findQuotes(search(List.of(), EVERY_TEXT, LAST_WEEK), NEWEST_FIRST);

        assertThat(page.getContent()).extracting(PassageAnnotationEntity::getId).containsExactly(newest, recent);
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void keepsTheQuotesWhoseTextMatchesAnEscapedPattern() {
        long percent = quote(reader, chapter, "Full 100% sure", "2026-12-01T00:00:00Z");
        quote(reader, chapter, "Full 100 times sure", "2026-12-01T00:00:01Z");

        Page<PassageAnnotationEntity> page =
                quotes.findQuotes(search(List.of(), "%100!%%", Instant.EPOCH), NEWEST_FIRST);

        assertThat(page.getContent()).extracting(PassageAnnotationEntity::getId).containsExactly(percent);
    }

    @Test
    void searchesWithEitherApostropheAndWithOrWithoutAccentsBeforePaging() {
        long first = quote(reader, chapter, "Écoutez, j’ai suivi", "2026-12-01T00:00:00Z");
        long second = quote(reader, otherChapter, "Ecoutez, j'ai suivi", "2026-12-02T00:00:00Z");
        var one = PageRequest.of(0, 1, NEWEST_FIRST.getSort());

        for (String term : List.of("ECOUTEZ", "E\u0301coutez", "j'ai", "j’ai")) {
            var request = new QuoteListRequest(null, term, null, 0, 0, 1, null);
            var query = search(List.of(), request.likePattern(), Instant.EPOCH);
            var page = quotes.findQuotes(query, one);

            assertThat(page.getTotalElements()).as(term).isEqualTo(2);
            assertThat(page.getContent()).extracting(PassageAnnotationEntity::getId).containsExactly(second);
            assertThat(quotes.findQuotes(query, page.nextPageable()).getContent())
                    .extracting(PassageAnnotationEntity::getId).containsExactly(first);
        }
    }

    @Test
    void keepsTheQuotesOfTheGivenNovelsOnly() {
        long kept = quote(reader, chapter, "Kept", "2026-12-01T00:00:00Z");
        quote(reader, otherChapter, "Left out", "2026-12-01T00:00:00Z");

        Page<PassageAnnotationEntity> page = quotes.findQuotes(
                search(List.of(novel), EVERY_TEXT, Instant.EPOCH), NEWEST_FIRST);

        assertThat(page.getContent()).extracting(PassageAnnotationEntity::getId).containsExactly(kept);
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void searchesTitlesAndWordsAcrossSelectedNovelsBeforeCountingAndPaging() {
        long second = novel("second");
        long firstQuote = quote(reader, chapter, "Opening", "2026-12-01T00:00:00Z");
        long secondQuote = quote(reader, chapter(second, 1), "Novel ending", "2026-12-01T00:00:00Z");
        quote(reader, otherChapter, "Novel elsewhere", "2026-12-02T00:00:00Z");
        quote(user("another"), chapter, "Private", "2026-12-03T00:00:00Z");

        QuoteSearch query = search(List.of(novel, second), "%novel%", Instant.EPOCH);
        Page<PassageAnnotationEntity> page = quotes.findQuotes(query, PageRequest.of(0, 1, NEWEST_FIRST.getSort()));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(PassageAnnotationEntity::getId).containsExactly(secondQuote);
        assertThat(quotes.findQuotes(query, page.nextPageable()).getContent())
                .extracting(PassageAnnotationEntity::getId).containsExactly(firstQuote);
    }

    @Test
    void countsTheQuotesOfTheReaderPerChapter() {
        quote(reader, chapter, "One", "2026-12-01T00:00:00Z");
        quote(reader, chapter, "Two", "2026-12-01T00:00:00Z");
        quote(reader, otherChapter, "Three", "2026-12-01T00:00:00Z");
        entities.persist(PassageAnnotationEntity.reaction(reader, new Anchor(chapter, 0, "hash", null, null), "🔥"));

        List<ChapterQuoteCountProjection> counts = quotes.countQuotesByChapter(reader);

        assertThat(counts).extracting(ChapterQuoteCountProjection::getChapterId, ChapterQuoteCountProjection::getCount)
                .containsExactlyInAnyOrder(
                        tuple(chapter, 2L),
                        tuple(otherChapter, 1L));
    }

    @Test
    void listsWhatTheReaderQuotedInTheChapterInReadingOrder() {
        long last = quoteAt(reader, chapter, 2, 0);
        long second = quoteAt(reader, chapter, 0, 12);
        long first = quoteAt(reader, chapter, 0, 3);
        long deleted = quoteAt(reader, chapter, 1, 0);
        quoteAt(reader, otherChapter, 0, 0);
        quoteAt(user("other"), chapter, 0, 0);
        entities.persist(PassageAnnotationEntity.reaction(reader, new Anchor(chapter, 0, "hash", null, null), "🔥"));
        quotes.deleteById(deleted);

        assertThat(quotes.findInChapter(reader, chapter)).extracting(PassageAnnotationEntity::getId)
                .containsExactly(first, second, last);
    }

    private QuoteSearch search(List<Long> novelIds, String pattern, Instant since) {
        return new QuoteSearch(reader, novelIds, pattern, since);
    }

    @Test
    void loadsBothKindsOfAnchorAndTheirFrozenTextFromThePrivateCollection() {
        String text = "One\n\nTwo";
        long single = quote(reader, chapter, "Before", "2026-12-01T00:00:00Z");
        QuoteSpan span = new QuoteSpan(2, "span-hash");
        Long multiple = Objects.requireNonNull(entities.persistAndGetId(
                PassageAnnotationEntity.quote(reader, new Anchor(chapter, 1, "first", null, null), new Quotation(0, 3, text, span)),
                Long.class));
        entities.flush();
        entities.clear();

        assertThat(quotes.findById(single).orElseThrow().getQuoteSpan()).isNull();
        PassageAnnotationEntity saved = quotes.findById(multiple).orElseThrow();
        assertThat(saved.getQuoteSpan()).isEqualTo(span);
        assertThat(saved.getQuotedText()).isEqualTo(text);
    }

    private long quoteAt(long userId, long chapterId, int block, int start) {
        return entities.persistAndFlush(PassageAnnotationEntity.quote(userId,
                new Anchor(chapterId, block, "hash", null, null), new Quotation(start, start + 4, "Text", null))).getId();
    }

    private long quote(long userId, long chapterId, String text, String createdAt) {
        PassageAnnotationEntity quote = entities.persistAndFlush(PassageAnnotationEntity.quote(
                userId, new Anchor(chapterId, 0, "hash", null, null), new Quotation(0, text.length(), text, null)));
        entities.getEntityManager()
                .createNativeQuery("UPDATE passage_annotation SET created_at = :createdAt WHERE id = :id")
                .setParameter("createdAt", Instant.parse(createdAt))
                .setParameter("id", quote.getId())
                .executeUpdate();
        entities.clear();

        return quote.getId();
    }

    private long user(String pseudo) {
        return insert("""
                INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                VALUES (:name, :name || '@example.com', 'LOCAL', now(), now()) RETURNING id
                """, pseudo);
    }

    private long novel(String slug) {
        return insert("""
                WITH novel AS (
                    INSERT INTO novels (title, author, created_at, updated_at)
                    VALUES ('Title ' || :name, 'Author', now(), now()) RETURNING id)
                INSERT INTO novel_editions (novel_id, source, address, language)
                SELECT id, 'legacy', 'novel-' || id, 'en' FROM novel RETURNING novel_id
                """, slug);
    }

    private long chapter(long novelId, int number) {
        return ((Number) entities.getEntityManager().createNativeQuery("""
                        INSERT INTO chapters (novel_id, edition_id, chapter_number, title, created_at, address)
                        SELECT novel_id, id, :number, 'Chapter', now(), '/c/' || :number
                        FROM novel_editions WHERE novel_id = :novelId RETURNING id
                        """)
                .setParameter("novelId", novelId)
                .setParameter("number", number)
                .getSingleResult()).longValue();
    }

    private long insert(String sql, String name) {
        return ((Number) entities.getEntityManager().createNativeQuery(sql)
                .setParameter("name", name)
                .getSingleResult()).longValue();
    }
}
