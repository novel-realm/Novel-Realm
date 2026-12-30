package com.novelrealm.module.passage.quote;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterNotFoundException;
import com.novelrealm.module.passage.anchor.QuoteCatalogService.QuotePlace;
import com.novelrealm.module.passage.anchor.QuoteCatalogService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.quote.QuoteRepository.ChapterQuoteCountProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.PublishedQuoteProjection;
import com.novelrealm.module.passage.quote.QuoteRepository.QuoteSearch;
import com.novelrealm.module.passage.quotecard.print.CurrentCardService;
import com.novelrealm.module.passage.quotecard.print.QuoteCardProjection;
import com.novelrealm.platform.web.PageResponse;

/**
 * The collection of quotes of a reader. Every filter and the order apply in the database, never to the page received:
 * sorting twenty rows already chosen would sort those twenty only.
 */
@Service
class QuoteCollectionService {

    private final QuoteRepository quoteRepository;
    private final UserDirectoryService userDirectory;
    private final CurrentCardService quoteCards;
    private final QuoteCatalogService catalog;

    QuoteCollectionService(QuoteRepository quoteRepository, UserDirectoryService userDirectory, CurrentCardService quoteCards,
            QuoteCatalogService catalog) {
        this.quoteRepository = quoteRepository;
        this.userDirectory = userDirectory;
        this.quoteCards = quoteCards;
        this.catalog = catalog;
    }

    QuotePlace place(long chapter) {
        return catalog.place(chapter);
    }

    QuoteResponse response(PassageAnnotationEntity quote, QuotePlace place) {
        var ids = List.of(quote.getId());
        var post = publications(quote.getUserId(), ids).get(quote.getId());

        return QuoteResponse.from(quote, place, post, quoteCards.cards(ids).get(quote.getId()));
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
        catalog.requireChapter(chapterId);

        List<PassageAnnotationEntity> quotes = quoteRepository.findInChapter(userId, chapterId);
        Function<PassageAnnotationEntity, QuoteResponse> toResponse = toResponse(userId, quotes);

        return quotes.stream().map(quote -> ChapterQuoteResponse.of(quote, toResponse.apply(quote))).toList();
    }

    /** Reads the books, the publications and the cards of these quotes once for all of them, never one per quote. */
    private Function<PassageAnnotationEntity, QuoteResponse> toResponse(
            Long userId, List<PassageAnnotationEntity> quotes) {
        var places = catalog.places(quotes.stream().map(PassageAnnotationEntity::getChapterId).collect(Collectors.toSet()));
        List<Long> quoteIds = quotes.stream().map(PassageAnnotationEntity::getId).toList();
        Map<Long, Long> publications = publications(userId, quoteIds);
        Map<Long, QuoteCardProjection> cards = quoteCards.cards(quoteIds);

        return quote -> QuoteResponse.from(quote, Objects.requireNonNull(places.get(quote.getChapterId())),
                publications.get(quote.getId()), cards.get(quote.getId()));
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
        var counts = quoteRepository.countQuotesByChapter(userId).stream()
                .collect(Collectors.toMap(ChapterQuoteCountProjection::getChapterId, ChapterQuoteCountProjection::getCount));

        return catalog.counts(counts).stream().map(count -> new NovelQuoteCountResponse(count.novel().id(),
                        count.novel().title(), count.count(), count.located().novel(count.novel().id())))
                .sorted(Comparator.comparingLong(NovelQuoteCountResponse::count).reversed()
                        .thenComparing(NovelQuoteCountResponse::novelId))
                .toList();
    }

    private Page<PassageAnnotationEntity> findQuotes(Long userId, QuoteListRequest request, Pageable pageable) {
        var novels = new LinkedHashSet<>(Objects.requireNonNullElse(request.novelIds(), List.<Long>of()));

        if (request.novelId() != null) {
            novels.add(request.novelId());
        }

        var search = new QuoteSearch(userId, catalog.currentWorkIds(novels), request.likePattern(), request.since());

        return quoteRepository.findQuotes(search, pageable);
    }

    /** The order asked for, the id breaking ties: quotes of the same second would otherwise move between pages. */
    private static Sort order(QuoteListRequest request) {
        Sort.Direction direction = request.oldestFirst() ? Sort.Direction.ASC : Sort.Direction.DESC;

        return Sort.by(direction, "created_at", "id");
    }
}
