package com.novelrealm.module.social.publication;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.passage.quote.QuoteAnchorResponse;
import com.novelrealm.module.passage.quote.QuoteService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.platform.web.ApiException;

@Service
class PublishedQuoteService {

    private final SocialAccessService access;
    private final SocialFeedService feed;
    private final QuoteService quotes;

    PublishedQuoteService(SocialAccessService access, SocialFeedService feed, QuoteService quotes) {
        this.access = access;
        this.feed = feed;
        this.quotes = quotes;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    QuoteAnchorResponse anchor(String email, long postId, boolean reveal) {
        var post = feed.post(access.viewer(email), postId, reveal);
        var content = post.content();

        if (content == null) {
            throw new ApiException(SocialErrorKind.POST_PASSAGE_HIDDEN);
        }

        if (content.quoteId() == null) {
            throw SocialAccessService.unavailable();
        }

        return quotes.resolveAnchor(post.author().id(), content.quoteId(), reveal || post.mine() || !post.spoiler());
    }
}
