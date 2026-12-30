package com.novelrealm.module.passage.quote;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.passage.annotation.OwnedQuoteService;
import com.novelrealm.module.passage.quotecard.print.QuotePrintCleanupService;

@Service
@Transactional
class QuoteChangeService {

    private final QuoteRepository quotes;
    private final OwnedQuoteService owned;
    private final QuotePrintCleanupService cleanup;
    private final ApplicationEventPublisher events;

    QuoteChangeService(QuoteRepository quotes, OwnedQuoteService owned, QuotePrintCleanupService cleanup,
            ApplicationEventPublisher events) {
        this.quotes = quotes;
        this.owned = owned;
        this.cleanup = cleanup;
        this.events = events;
    }

    @EventListener
    void onAccountDeleted(AccountDeletedEvent event) {
        quotes.deletePrivateAnnotations(event.userId());
        cleanup.closeAccount(event.userId());
    }

    void markSpoiler(String email, long quoteId, boolean spoiler) {
        var quote = owned.lock(email, quoteId);
        owned.requireChangeable(quote.getUserId(), quoteId);

        if (quote.isSpoiler() != spoiler) {
            quote.markSpoiler(spoiler);
            events.publishEvent(new QuoteMarkChangedEvent(quoteId));
        }
    }

    void delete(String email, long quoteId) {
        var quote = owned.lock(email, quoteId);
        quotes.delete(quote);
        quotes.flush();

        cleanup.prune(quote.getUserId());
    }
}
