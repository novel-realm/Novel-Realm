package com.novelrealm.module.passage.quote;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quote.QuoteRepository.QuotedRange;
import com.novelrealm.module.passage.quote.QuoteResponse.QuotePlace;
import com.novelrealm.module.passage.quotecard.QuoteCardService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * The quotes a reader keeps. The server holds no text of the chapters: a quote keeps the text the app selected in the
 * chapter the member read, with the anchor of its first block and the hash of its range, and stands where it was kept.
 * The text is frozen when kept, so the collection never depends on the chapter.
 */
@Service
public class QuoteService {

    private final QuoteRepository quoteRepository;
    private final ChapterLookupService chapterCatalog;
    private final NovelCatalogService novelCatalog;
    private final UserDirectoryService userDirectory;
    private final QuoteCardService quoteCards;
    private final LocatorService locators;
    private final CreationReceiptService receipts;
    private final ApplicationEventPublisher events;

    QuoteService(
            QuoteRepository quoteRepository,
            ChapterLookupService chapterCatalog,
            NovelCatalogService novelCatalog,
            UserDirectoryService userDirectory,
            QuoteCardService quoteCards,
            LocatorService locators,
            CreationReceiptService receipts,
            ApplicationEventPublisher events) {
        this.quoteRepository = quoteRepository;
        this.chapterCatalog = chapterCatalog;
        this.novelCatalog = novelCatalog;
        this.userDirectory = userDirectory;
        this.quoteCards = quoteCards;
        this.locators = locators;
        this.receipts = receipts;
        this.events = events;
    }

    /** A direct message retains its excerpt and anchor after closure. Only a published card survives. */
    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        quoteRepository.deleteUnpublishedCards(event.userId());
        quoteRepository.deletePrivateAnnotations(event.userId());
    }

    /**
     * Keeps the quote, or returns the one the reader already kept over the same words at the same range. The range alone
     * is not enough: a correction at the source can put other words at the same offsets. A save sent again under its
     * key answers as the first time, created, or says the quote is gone once the reader deleted it.
     *
     * @throws ApiException when the app sent no hash of the first block, or the selection is empty, backwards or not
     *         quotable
     */
    @Transactional
    QuoteCreation create(String email, Long chapterId, @Nullable String key, CreateQuoteRequest request) {
        Long userId = userDirectory.requireIdByEmail(email);
        ChapterResponse chapter = chapterCatalog.requireChapter(chapterId);
        Anchor first = request.anchor().anchorIn(chapterId);
        Quotation quotation = QuoteSelectionValidator.sentQuotation(request);
        NovelResponse novel = novelCatalog.requireNovel(chapter.novelId());
        var place = new QuotePlace(chapter, novel, locators.locate(List.of(chapter), ChapterResponse::novelId,
                ChapterResponse::id));

        // Two saves of one selection at once would both find no quote and both insert: the second waits here.
        userDirectory.lockWriter(userId);
        boolean sentAgain = key != null && receipts.recorded(userId, Operation.QUOTE, key);
        Optional<PassageAnnotationEntity> kept = sentAgain ? Optional.empty()
                : findSame(userId, chapterId, first.blockIndex(), quotation);

        if (kept.isPresent()) {
            return new QuoteCreation(response(kept.get(), place), false);
        }

        return receipts.once(new Submission(userId, Operation.QUOTE, key, chapterId, request),
                () -> new QuoteCreation(QuoteResponse.from(
                        quoteRepository.save(PassageAnnotationEntity.quote(userId, first, quotation)), place), true),
                id -> new QuoteCreation(response(requireCreated(userId, id), place), true),
                creation -> creation.quote().id());
    }

    private PassageAnnotationEntity requireCreated(long userId, long quoteId) {
        return quoteRepository.findByIdAndUserIdAndKind(quoteId, userId, PassageAnnotationKind.QUOTE)
                .orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));
    }

    private QuoteResponse response(PassageAnnotationEntity quote, QuotePlace place) {
        var card = quoteCards.cards(List.of(quote.getId())).get(quote.getId());

        return QuoteResponse.from(quote, place, publication(quote.getUserId(), quote), card);
    }

    private Optional<PassageAnnotationEntity> findSame(long userId, Long chapterId, int block, Quotation quotation) {
        QuotedRange range = new QuotedRange(userId, chapterId, block, quotation.startOffset(), quotation.endOffset());
        Integer lastBlock = endBlock(quotation.span());

        return quoteRepository.findSameRange(range).stream()
                .filter(quote -> Objects.equals(endBlock(quote.getQuoteSpan()), lastBlock))
                .filter(quote -> quotation.text().equals(quote.getQuotedText()))
                .findFirst();
    }

    private static @Nullable Integer endBlock(@Nullable QuoteSpan span) {
        return span == null ? null : span.endBlockIndex();
    }

    private @Nullable Long publication(long userId, PassageAnnotationEntity quote) {
        return quoteRepository.findPublications(userId, List.of(quote.getId())).stream()
                .map(QuoteRepository.PublishedQuoteProjection::getPostId)
                .findFirst()
                .orElse(null);
    }

    /** The anchor of the quote as stored, for the app to place on its own blocks. */
    @Transactional(readOnly = true)
    QuoteAnchorResponse resolveAnchor(String email, Long quoteId) {
        return resolveAnchor(userDirectory.requireIdByEmail(email), quoteId, true);
    }

    /** The caller must authorize access to the publication before resolving its owner's private quote. */
    @Transactional(readOnly = true)
    public QuoteAnchorResponse resolveAnchor(long owner, long quoteId, boolean showTitle) {
        return anchor(findOwn(owner, quoteId), showTitle);
    }

    /** A sender can share an excerpt only from their own collection. */
    @Transactional(readOnly = true)
    public QuoteShareProjection forSharing(long sender, long quoteId) {
        var quote = findOwn(sender, quoteId);

        return new QuoteShareProjection(anchor(quote, true), quote.getQuotedText());
    }

    public record QuoteShareProjection(QuoteAnchorResponse anchor, String text) {}

    private QuoteAnchorResponse anchor(PassageAnnotationEntity quote, boolean showTitle) {
        ChapterResponse chapter = chapterCatalog.requireChapter(quote.getChapterId());

        return QuoteAnchorResponse.of(chapter, quote,
                locators.locate(List.of(chapter), ChapterResponse::novelId, ChapterResponse::id), showTitle);
    }

    /** Marks one of the reader's quotes as a spoiler, or takes the mark back; the same call twice changes nothing. */
    @Transactional
    void markSpoiler(String email, Long quoteId, boolean spoiler) {
        long reader = userDirectory.requireIdByEmail(email);
        userDirectory.lockWriter(reader);
        PassageAnnotationEntity quote = findOwn(reader, quoteId);
        quoteCards.requireChangeable(reader, quoteId);

        if (quote.isSpoiler() != spoiler) {
            quote.markSpoiler(spoiler);
            events.publishEvent(new QuoteDeletedEvent.MarkChanged(quoteId));
        }
    }

    /**
     * The quote goes with its card; the photo of the card is a file, deleted once the deletion commits. The reader is
     * locked before the card is read, as a photo save does, so that a save in progress commits first and the deletion
     * deletes the photo it stored.
     */
    @Transactional
    void delete(String email, Long quoteId) {
        long reader = userDirectory.requireIdByEmail(email);
        userDirectory.lockWriter(reader);
        PassageAnnotationEntity quote = findOwn(reader, quoteId);

        events.publishEvent(new QuoteDeletedEvent(reader, quote.getId()));
        quoteCards.forget(quote.getId());
        quoteRepository.delete(quote);
    }

    /** The quote a reader asked to keep, and whether it was {@code created} now or kept already. */
    record QuoteCreation(QuoteResponse quote, boolean created) {
    }

    private PassageAnnotationEntity findOwn(long userId, Long quoteId) {
        return quoteRepository.findByIdAndUserIdAndKind(quoteId, userId, PassageAnnotationKind.QUOTE)
                .orElseThrow(() -> new ApiException(PassageErrorKind.QUOTE_NOT_FOUND));
    }
}
