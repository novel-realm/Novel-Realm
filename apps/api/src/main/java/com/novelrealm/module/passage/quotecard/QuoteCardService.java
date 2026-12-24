package com.novelrealm.module.passage.quotecard;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.module.passage.quotecard.QuoteCardRequest.CardPictureSource;
import com.novelrealm.platform.storage.FileStorageService;
import com.novelrealm.platform.web.ApiException;

/**
 * The cards of the quotes: only the quote's reader designs its card, the last save wins, and the card lives as long as
 * its quote. Every member reads it, so that a published card prints everywhere as its author made it.
 */
@Service
public class QuoteCardService {

    static final String DIRECTORY = "quote-cards";
    static final int MAXIMUM_MEGABYTES = 8;

    private final QuoteCardRepository cards;
    private final PassageAnnotationRepository annotations;
    private final UserDirectoryService userDirectory;
    private final FileStorageService storage;
    private final CommunityPolicyService policy;

    QuoteCardService(QuoteCardRepository cards, PassageAnnotationRepository annotations,
            UserDirectoryService userDirectory, FileStorageService storage, CommunityPolicyService policy) {
        this.cards = cards;
        this.annotations = annotations;
        this.userDirectory = userDirectory;
        this.storage = storage;
        this.policy = policy;
    }

    /** Keeps the design; a card back on the cover deletes the photo it drew on. */
    @Transactional
    QuoteCardResponse save(String email, long quoteId, QuoteCardRequest design) {
        PassageAnnotationEntity quote = requireOwn(email, quoteId);
        QuoteCardValidator.check(design, quote.getQuotedText());
        userDirectory.lockWriter(quote.getUserId());
        requireChangeable(quote.getUserId(), quoteId);

        QuoteCardEntity card = cards.findById(quoteId).orElseGet(() -> new QuoteCardEntity(quoteId));
        String dropped = card.redesign(QuoteCardResponse.JSON.writeValueAsString(design),
                design.picture().source() == CardPictureSource.PHOTO);
        QuoteCardEntity saved = cards.save(card);

        if (dropped != null) {
            storage.deleteAfterCommit(dropped);
        }

        return Objects.requireNonNull(saved.response());
    }

    /**
     * Stores the photo of the card as a fresh JPEG, which drops its metadata and location, and deletes the old one
     * after the commit. The reader is locked before the card is read, so that two saves of one card each delete the
     * photo the other replaced.
     */
    @Transactional
    QuoteCardResponse savePhoto(String email, long quoteId, MultipartFile image) {
        long owner = requireOwn(email, quoteId).getUserId();
        userDirectory.lockWriter(owner);
        requireChangeable(owner, quoteId);
        QuoteCardEntity card = cards.findById(quoteId)
                .orElseThrow(() -> new ApiException(PassageErrorKind.QUOTE_CARD_PHOTO_FIRST));

        var encoded = storage.readEncodedImage(image, MAXIMUM_MEGABYTES);
        String previous = card.rephotograph(storage.storeBytes(encoded.jpeg(), owner, DIRECTORY, "jpg"));
        QuoteCardEntity saved = cards.save(card);

        if (previous != null) {
            storage.deleteAfterCommit(previous);
        }

        return Objects.requireNonNull(saved.response());
    }

    /**
     * A published quote is read by others, so a suspended member leaves it as it is.
     *
     * @throws ApiException {@code ACCOUNT_SUSPENDED}
     */
    @Transactional(readOnly = true)
    public void requireChangeable(long owner, long quoteId) {
        if (cards.published(quoteId)) {
            policy.requireNotSuspended(owner);
        }
    }

    /** Deletes the photo of a quote about to go, once its deletion commits; its card goes with the quote, by cascade. */
    @Transactional(readOnly = true)
    public void forget(long quoteId) {
        cards.findById(quoteId).map(QuoteCardEntity::getPhotoUrl).ifPresent(storage::deleteAfterCommit);
    }

    /** The cards of these quotes, by quote id; a quote without a card is absent. */
    @Transactional(readOnly = true)
    public Map<Long, QuoteCardResponse> cards(Collection<Long> quoteIds) {
        if (quoteIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, QuoteCardResponse> found = new HashMap<>();

        for (QuoteCardEntity card : cards.findAllByQuoteIdIn(quoteIds)) {
            QuoteCardResponse response = card.response();

            if (response != null) {
                found.put(card.getQuoteId(), response);
            }
        }

        return found;
    }

    private PassageAnnotationEntity requireOwn(String email, long quoteId) {
        long owner = userDirectory.requireIdByEmail(email);

        return annotations.findById(quoteId)
                .filter(quote -> quote.getKind() == PassageAnnotationKind.QUOTE && quote.getUserId() == owner)
                .orElseThrow(() -> new ApiException(PassageErrorKind.QUOTE_NOT_FOUND));
    }
}
