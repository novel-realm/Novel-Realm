package com.novelrealm.module.passage.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorServiceTest.FixedLocators;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.passage.anchor.QuoteCatalogService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.quote.QuoteRepository.ChapterQuoteCountProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.PublishedQuoteProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.QuoteSearch;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardLook;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardPicture;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardPictureSource;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardRatio;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardSignature;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardTemplate;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest.CardTint;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardRequest;
import com.novelrealm.module.passage.quotecard.android115.QuoteCardResponse;
import com.novelrealm.module.passage.quotecard.print.CurrentCardService;
import com.novelrealm.module.passage.quotecard.print.QuoteCardProjection;

class QuoteCollectionServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long NOVEL_ID = 7L;
    private static final long OTHER_NOVEL_ID = 8L;
    private static final QuoteCardRequest DESIGN = new QuoteCardRequest(QuoteCardRequest.SCHEMA,
            new CardLook(CardTemplate.PAGE, CardTint.AUTO, null, null, null), CardRatio.PORTRAIT,
            new CardPicture(CardPictureSource.COVER, null, null, 1), new CardSignature(true, true, false),
            null, null, null, null);

    private final QuoteRepository quoteRepository = mock(QuoteRepository.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final NovelCatalogService novelCatalog = mock(NovelCatalogService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CurrentCardService quoteCards = mock(CurrentCardService.class);
    private final FixedLocators locators = new FixedLocators();
    private final QuoteCollectionService service =
            new QuoteCollectionService(quoteRepository, userDirectory, quoteCards,
                    new QuoteCatalogService(chapterCatalog, novelCatalog, locators.service()));

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(chapterCatalog.chaptersByIds(anyCollection())).thenAnswer(call -> {
            Collection<Long> ids = call.getArgument(0);

            return Stream.of(new ChapterResponse(1L, NOVEL_ID, NOVEL_ID, 1, "One", "/c/1", Instant.EPOCH),
                            new ChapterResponse(2L, NOVEL_ID, NOVEL_ID, 2, "Two", "/c/1", Instant.EPOCH),
                            new ChapterResponse(3L, OTHER_NOVEL_ID, OTHER_NOVEL_ID, 1, "Other", "/c/1", Instant.EPOCH))
                    .filter(chapter -> ids.contains(chapter.id()))
                    .collect(Collectors.toMap(ChapterResponse::id, Function.identity()));
        });
        when(novelCatalog.currentWorkIds(anyCollection())).thenAnswer(call -> List.copyOf(call.getArgument(0)));
        when(novelCatalog.novelsByIds(anyCollection())).thenReturn(Map.of(
                NOVEL_ID, novel(NOVEL_ID, "Blades"), OTHER_NOVEL_ID, novel(OTHER_NOVEL_ID, "Seas")));
    }

    @Test
    void searchesTheQuotedTextWithTheWildcardsOfSqlEscapedTheOldestFirst() {
        PassageAnnotationEntity quote = PassageAnnotationEntity.quote(
                READER_ID, new Anchor(1L, 0, "hash", null, null), new Quotation(0, 4, "100%", null));
        ArgumentCaptor<QuoteSearch> search = ArgumentCaptor.forClass(QuoteSearch.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(quoteRepository.findQuotes(search.capture(), pageable.capture()))
                .thenAnswer(call -> new PageImpl<>(List.of(quote), call.getArgument(1), 1));

        Page<QuoteResponse> page = service.list(
                EMAIL, new QuoteListRequest(null, " 100%_! ", "OLDEST", 0, 0, QuoteListRequest.DEFAULT_PAGE_SIZE, null));

        assertThat(search.getValue().pattern()).isEqualTo("%100!%!_!!%");
        assertThat(search.getValue().since()).isEqualTo(Instant.EPOCH);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "created_at", "id"));
        assertThat(pageable.getValue().getPageSize()).isEqualTo(QuoteListRequest.DEFAULT_PAGE_SIZE);
        assertThat(page.getContent()).singleElement().satisfies(response -> {
            assertThat(response.novelTitle()).isEqualTo("Blades");
            assertThat(response.chapterTitle()).isEqualTo("One");
        });
    }

    @Test
    void locatesTheQuotesOfAPageInTheEditionsOfTheirChaptersInOneLookup() {
        var first = locators.chapter(1L, NOVEL_ID, 70L);
        var other = locators.chapter(3L, OTHER_NOVEL_ID, 80L);
        locators.chapter(2L, NOVEL_ID, 70L);
        List<PassageAnnotationEntity> quotes = List.of(quoteIn(1L), quoteIn(3L), quoteIn(1L));
        when(quoteRepository.findQuotes(any(), any()))
                .thenAnswer(call -> new PageImpl<>(quotes, call.getArgument(1), quotes.size()));

        Page<QuoteResponse> page = service.list(EMAIL, new QuoteListRequest(null, null, null, 0, 0, 20, null));

        assertThat(page.getContent()).extracting(QuoteResponse::chapterRef).containsExactly(first, other, first);
        assertThat(page.getContent()).extracting(QuoteResponse::novelRef)
                .containsExactly(locators.editionOf(1L), locators.editionOf(3L), locators.editionOf(1L));
        assertThat(locators.lookups()).isOne();
    }

    @Test
    void givesEachQuoteOfAChapterWithItsPlaceItsPublicationAndItsCardInOneLookup() {
        var chapter = locators.chapter(1L, NOVEL_ID, 70L);
        var card = new QuoteCardResponse(DESIGN, null, Instant.EPOCH);
        when(quoteRepository.findInChapter(READER_ID, 1L)).thenReturn(List.of(
                kept(9L, new Anchor(1L, 0, "first", null, "second"), new Quotation(4, 9, "blade", null)),
                kept(10L, new Anchor(1L, 1, "second", "first", "third"),
                        new Quotation(6, 5, "rang.\n\nSteel", new QuoteSpan(2, "range")))));
        when(quoteRepository.findPublications(READER_ID, List.of(9L, 10L))).thenReturn(List.of(publication(10L, 55L)));
        when(quoteCards.cards(List.of(9L, 10L))).thenReturn(Map.of(9L, new QuoteCardProjection(card, null)));

        List<ChapterQuoteResponse> quotes = service.listInChapter(EMAIL, 1L);

        assertThat(quotes).extracting(ChapterQuoteResponse::blockIndex, ChapterQuoteResponse::startOffset,
                        ChapterQuoteResponse::endOffset, ChapterQuoteResponse::endBlockIndex,
                        ChapterQuoteResponse::textHash, ChapterQuoteResponse::prevHash,
                        ChapterQuoteResponse::nextHash, ChapterQuoteResponse::rangeHash)
                .containsExactly(tuple(0, 4, 9, null, "first", null, "second", null),
                        tuple(1, 6, 5, 2, "second", "first", "third", "range"));
        assertThat(quotes).extracting(ChapterQuoteResponse::quote)
                .extracting(QuoteResponse::id, QuoteResponse::quotedText, QuoteResponse::publishedPostId,
                        QuoteResponse::card, QuoteResponse::chapterRef)
                .containsExactly(tuple(9L, "blade", null, card, chapter),
                        tuple(10L, "rang.\n\nSteel", 55L, null, chapter));
        assertThat(locators.lookups()).isOne();
    }

    @Test
    void answersNoQuoteForAChapterTheReaderQuotedNothingFrom() {
        when(quoteRepository.findInChapter(READER_ID, 1L)).thenReturn(List.of());

        assertThat(service.listInChapter(EMAIL, 1L)).isEmpty();
        assertThat(locators.lookups()).isZero();
    }

    @Test
    void refusesTheQuotesOfAnUnknownChapter() {
        when(chapterCatalog.requireChapter(99L)).thenThrow(new ChapterNotFoundException(99L));

        assertThatThrownBy(() -> service.listInChapter(EMAIL, 99L)).isInstanceOf(ChapterNotFoundException.class);
    }

    @Test
    void keepsTheQuotesOfTheChaptersOfTheNovelAsked() {
        ArgumentCaptor<QuoteSearch> search = ArgumentCaptor.forClass(QuoteSearch.class);
        when(quoteRepository.findQuotes(search.capture(), any())).thenReturn(Page.empty());

        service.list(EMAIL, new QuoteListRequest(NOVEL_ID, null, null, 7, 0, 20, null));

        assertThat(search.getValue().novelIds()).containsExactly(NOVEL_ID);
        assertThat(search.getValue().pattern()).isEqualTo("%");
        assertThat(search.getValue().since()).isAfter(Instant.now().minusSeconds(8 * 24 * 3600));
    }

    @Test
    void keepsTheQuotesOfTheWorkAMergeMovedTheNovelInto() {
        long absorbedId = 9L;
        when(novelCatalog.currentWorkIds(Set.of(absorbedId))).thenReturn(List.of(NOVEL_ID));
        ArgumentCaptor<QuoteSearch> search = ArgumentCaptor.forClass(QuoteSearch.class);
        when(quoteRepository.findQuotes(search.capture(), any())).thenReturn(Page.empty());

        service.list(EMAIL, new QuoteListRequest(absorbedId, null, null, 0, 0, 20, null));

        assertThat(search.getValue().novelIds()).containsExactly(NOVEL_ID);
    }

    @Test
    void combinesSelectedNovelsWithTheSingleWorkWithoutDuplicates() {
        ArgumentCaptor<QuoteSearch> search = ArgumentCaptor.forClass(QuoteSearch.class);
        when(quoteRepository.findQuotes(search.capture(), any())).thenReturn(Page.empty());

        service.list(EMAIL, new QuoteListRequest(NOVEL_ID, null, null, 0, 0, 20, List.of(NOVEL_ID, OTHER_NOVEL_ID)));

        assertThat(search.getValue().novelIds()).containsExactly(NOVEL_ID, OTHER_NOVEL_ID);
    }

    @Test
    void addsTheCountsOfTheChaptersUpByNovelTheMostQuotedFirst() {
        when(quoteRepository.countQuotesByChapter(READER_ID))
                .thenReturn(List.of(count(1L, 1), count(3L, 2), count(2L, 2)));

        List<NovelQuoteCountResponse> counts = service.countsByNovel(EMAIL);

        assertThat(counts).containsExactly(
                new NovelQuoteCountResponse(NOVEL_ID, "Blades", 3, null),
                new NovelQuoteCountResponse(OTHER_NOVEL_ID, "Seas", 2, null));
    }

    @Test
    void locatesEachNovelCountedAtItsDefaultEdition() {
        var blades = locators.novel(NOVEL_ID, 70L);
        var seas = locators.novel(OTHER_NOVEL_ID, 80L);
        when(quoteRepository.countQuotesByChapter(READER_ID)).thenReturn(List.of(count(1L, 1), count(3L, 2)));

        List<NovelQuoteCountResponse> counts = service.countsByNovel(EMAIL);

        assertThat(counts).extracting(NovelQuoteCountResponse::novelRef).containsExactly(seas, blades);
        assertThat(locators.lookups()).isOne();
    }

    private static PassageAnnotationEntity quoteIn(long chapterId) {
        return PassageAnnotationEntity.quote(
                READER_ID, new Anchor(chapterId, 0, "hash", null, null), new Quotation(0, 4, "Text", null));
    }

    private static PassageAnnotationEntity kept(long id, Anchor anchor, Quotation quotation) {
        PassageAnnotationEntity quote = PassageAnnotationEntity.quote(READER_ID, anchor, quotation);
        ReflectionTestUtils.setField(quote, "id", id);

        return quote;
    }

    private static PublishedQuoteProjection publication(long quoteId, long postId) {
        return new PublishedQuoteProjection() {
            @Override
            public Long getQuoteId() {
                return quoteId;
            }

            @Override
            public Long getPostId() {
                return postId;
            }
        };
    }

    private static NovelResponse novel(long id, String title) {
        return new NovelResponse(id, title, "Author", null, Instant.EPOCH);
    }

    private static ChapterQuoteCountProjection count(long chapterId, long count) {
        return new ChapterQuoteCountProjection() {
            @Override
            public Long getChapterId() {
                return chapterId;
            }

            @Override
            public long getCount() {
                return count;
            }
        };
    }
}
