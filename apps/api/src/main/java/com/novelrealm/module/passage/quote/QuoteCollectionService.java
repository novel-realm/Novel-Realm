package com.novelrealm.module.passage.quote;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.quote.QuoteRepository.ChapterQuoteCountProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.PublishedQuoteProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.QuoteSearch;
import com.novelrealm.module.passage.quote.QuoteResponse.QuotePlace;
import com.novelrealm.module.passage.quotecard.QuoteCardResponse;
import com.novelrealm.module.passage.quotecard.QuoteCardService;
import com.novelrealm.platform.web.PageResponse;

/**
 * The collection of quotes of a reader. Every filter and the order apply in the database, never to the page received:
 * sorting twenty rows already chosen would sort those twenty only.
 */
@Service
class QuoteCollectionService {

    private static final String EVERY_TEXT = "%";
    private static final String LIKE_ESCAPE = "!";
    private static final List<String> LIKE_WILDCARDS = List.of("%", "_");

    private final QuoteRepository quoteRepository;
    private final ChapterLookupService chapterCatalog;
    private final NovelCatalogService novelCatalog;
    private final UserDirectoryService userDirectory;
    private final QuoteCardService quoteCards;
    private final LocatorService locators;

    QuoteCollectionService(
            QuoteRepository quoteRepository,
            ChapterLookupService chapterCatalog,
            NovelCatalogService novelCatalog,
            UserDirectoryService userDirectory,
            QuoteCardService quoteCards,
            LocatorService locators) {
        this.quoteRepository = quoteRepository;
        this.chapterCatalog = chapterCatalog;
        this.novelCatalog = novelCatalog;
        this.userDirectory = userDirectory;
        this.quoteCards = quoteCards;
        this.locators = locators;
    }

    @Transactional(readOnly = true)
    Page<QuoteResponse> list(String email, QuoteListRequest request) {
        Long userId = userDirectory.requireIdByEmail(email);
        Pageable pageable = PageResponse.boundedRequest(request.page(), request.size()).withSort(order(request));

        Page<PassageAnnotationEntity> quotes = findQuotes(userId, request, pageable);

        return quotes.map(toResponse(userId, quotes.getContent()));
    }

    /**
     * Every quote the reader keeps from the chapter, in reading order, each with its place in the text.
     *
     * @throws ChapterNotFoundException when the chapter does not exist
     */
    @Transactional(readOnly = true)
    List<ChapterQuoteResponse> listInChapter(String email, Long chapterId) {
        Long userId = userDirectory.requireIdByEmail(email);
        chapterCatalog.requireChapter(chapterId);

        List<PassageAnnotationEntity> quotes = quoteRepository.findInChapter(userId, chapterId);
        Function<PassageAnnotationEntity, QuoteResponse> toResponse = toResponse(userId, quotes);

        return quotes.stream().map(quote -> ChapterQuoteResponse.of(quote, toResponse.apply(quote))).toList();
    }

    /** Reads the books, the publications and the cards of these quotes once for all of them, never one per quote. */
    private Function<PassageAnnotationEntity, QuoteResponse> toResponse(
            Long userId, List<PassageAnnotationEntity> quotes) {
        Map<Long, ChapterResponse> chapters = chapterCatalog.chaptersByIds(
                quotes.stream().map(PassageAnnotationEntity::getChapterId).collect(Collectors.toSet()));
        Map<Long, NovelResponse> novels = novelCatalog.novelsByIds(
                chapters.values().stream().map(ChapterResponse::novelId).distinct().toList());
        List<Long> quoteIds = quotes.stream().map(PassageAnnotationEntity::getId).toList();
        Map<Long, Long> publications = publications(userId, quoteIds);
        Map<Long, QuoteCardResponse> cards = quoteCards.cards(quoteIds);
        LocatorProjection located = locators.locate(chapters.values(), ChapterResponse::novelId, ChapterResponse::id);

        return quote -> {
            ChapterResponse chapter = Objects.requireNonNull(chapters.get(quote.getChapterId()));
            var place = new QuotePlace(chapter, Objects.requireNonNull(novels.get(chapter.novelId())), located);

            return QuoteResponse.from(quote, place, publications.get(quote.getId()), cards.get(quote.getId()));
        };
    }

    private Map<Long, Long> publications(Long userId, List<Long> quoteIds) {
        if (quoteIds.isEmpty()) {
            return Map.of();
        }

        return quoteRepository.findPublications(userId, quoteIds).stream()
                .collect(Collectors.toMap(PublishedQuoteProjection::getQuoteId, PublishedQuoteProjection::getPostId));
    }

    /** How many quotes the reader keeps from each novel, the most quoted first. */
    @Transactional(readOnly = true)
    List<NovelQuoteCountResponse> countsByNovel(String email) {
        Long userId = userDirectory.requireIdByEmail(email);
        List<ChapterQuoteCountProjection> countsByChapter = quoteRepository.countQuotesByChapter(userId);
        Map<Long, ChapterResponse> chapters = chapterCatalog.chaptersByIds(
                countsByChapter.stream().map(ChapterQuoteCountProjection::getChapterId).toList());

        Map<Long, Long> countsByNovel = countsByChapter.stream().collect(Collectors.groupingBy(
                count -> Objects.requireNonNull(chapters.get(count.getChapterId())).novelId(),
                Collectors.summingLong(ChapterQuoteCountProjection::getCount)));
        Map<Long, NovelResponse> novels = novelCatalog.novelsByIds(countsByNovel.keySet());
        LocatorProjection located = locators.locate(countsByNovel.keySet(), novelId -> novelId);

        return countsByNovel.entrySet().stream()
                .map(count -> new NovelQuoteCountResponse(
                        count.getKey(), Objects.requireNonNull(novels.get(count.getKey())).title(), count.getValue(),
                        located.novel(count.getKey())))
                .sorted(Comparator.comparingLong(NovelQuoteCountResponse::count).reversed()
                        .thenComparing(NovelQuoteCountResponse::novelId))
                .toList();
    }

    private Page<PassageAnnotationEntity> findQuotes(Long userId, QuoteListRequest request, Pageable pageable) {
        var novels = new LinkedHashSet<>(Objects.requireNonNullElse(request.novelIds(), List.<Long>of()));

        if (request.novelId() != null) {
            novels.add(request.novelId());
        }

        var search = new QuoteSearch(userId, novelCatalog.currentWorkIds(novels), likePattern(request.search()), since(request.days()));

        return quoteRepository.findQuotes(search, pageable);
    }

    /** The order asked for, the id breaking ties: quotes of the same second would otherwise move between pages. */
    private static Sort order(QuoteListRequest request) {
        Sort.Direction direction = request.oldestFirst() ? Sort.Direction.ASC : Sort.Direction.DESC;

        return Sort.by(direction, "created_at", "id");
    }

    private static Instant since(int days) {
        Instant start = days > 0 ? Instant.now().minus(Duration.ofDays(days)) : Instant.EPOCH;

        return start.isBefore(Instant.EPOCH) ? Instant.EPOCH : start;
    }

    /**
     * The {@code like} pattern of a search, every text for a blank one. The wildcards of SQL are escaped, since the
     * reader looks for these characters themselves, with {@code !}, which needs no escaping in Java nor in SQL.
     */
    private static String likePattern(@Nullable String search) {
        if (search == null || search.isBlank()) {
            return EVERY_TEXT;
        }

        String escaped = search.strip().toLowerCase(Locale.ROOT).replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE);

        for (String wildcard : LIKE_WILDCARDS) {
            escaped = escaped.replace(wildcard, LIKE_ESCAPE + wildcard);
        }

        return EVERY_TEXT + escaped + EVERY_TEXT;
    }
}
