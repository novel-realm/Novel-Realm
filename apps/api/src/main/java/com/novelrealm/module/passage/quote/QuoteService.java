package com.novelrealm.module.passage.quote;

import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.quote.QuoteRepository.QuotedRange;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * The quotes a reader keeps. The server holds no text of the chapters: a quote keeps the text the app selected in the
 * chapter the member read, with the anchor of its first block and the hash of its range, and stands where it was kept.
 * The text is frozen when kept, so the collection never depends on the chapter.
 */
@Service
class QuoteService {

    private final QuoteRepository quoteRepository;
    private final UserDirectoryService userDirectory;
    private final CreationReceiptService receipts;
    private final QuoteCollectionService collection;

    QuoteService(QuoteRepository quoteRepository, UserDirectoryService userDirectory, CreationReceiptService receipts,
            QuoteCollectionService collection) {
        this.quoteRepository = quoteRepository;
        this.userDirectory = userDirectory;
        this.receipts = receipts;
        this.collection = collection;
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
        var place = collection.place(chapterId);
        Anchor first = request.anchor().anchorIn(chapterId);
        Quotation quotation = QuoteSelectionValidator.sentQuotation(request);

        // Two saves of one selection at once would both find no quote and both insert: the second waits here.
        userDirectory.lockWriter(userId);
        boolean sentAgain = key != null && receipts.recorded(userId, Operation.QUOTE, key);
        Optional<PassageAnnotationEntity> kept = sentAgain ? Optional.empty()
                : findSame(userId, chapterId, first.blockIndex(), quotation);

        if (kept.isPresent()) {
            return new QuoteCreation(collection.response(kept.get(), place), false);
        }

        return receipts.once(new Submission(userId, Operation.QUOTE, key, chapterId, request),
                () -> new QuoteCreation(QuoteResponse.from(
                        quoteRepository.save(PassageAnnotationEntity.quote(userId, first, quotation)), place), true),
                id -> new QuoteCreation(collection.response(requireCreated(userId, id), place), true),
                creation -> creation.quote().id());
    }

    private PassageAnnotationEntity requireCreated(long userId, long quoteId) {
        return quoteRepository.findByIdAndUserIdAndKind(quoteId, userId, PassageAnnotationKind.QUOTE)
                .orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));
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

    /** The quote a reader asked to keep, and whether it was {@code created} now or kept already. */
    record QuoteCreation(QuoteResponse quote, boolean created) {
    }
}
