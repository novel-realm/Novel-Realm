package com.novelrealm.module.social.publication;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.social.feed.SocialPostResponse;

@RestController
@RequestMapping("/api/social/posts")
class SocialPublicationController {

    private final SocialPublicationService publications;
    private final PublishedQuoteService quotes;

    SocialPublicationController(SocialPublicationService publications, PublishedQuoteService quotes) {
        this.publications = publications;
        this.quotes = quotes;
    }

    @GetMapping("/{id}/anchor")
    QuoteAnchorResponse anchor(@PathVariable long id, @RequestParam(defaultValue = "false") boolean reveal, Authentication auth) {
        return quotes.anchor(auth.getName(), id, reveal);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SocialPostResponse publish(@RequestHeader("Idempotency-Key") String key, @Valid @RequestBody CreateSocialPostRequest request,
            Authentication auth) {
        return publications.publish(auth.getName(), key, request);
    }

    @PatchMapping("/{id}")
    SocialPostResponse updateSocialPost(@PathVariable long id, @Valid @RequestBody UpdateSocialPostRequest request,
            Authentication auth) {
        return publications.edit(auth.getName(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@PathVariable long id, Authentication auth) {
        publications.delete(auth.getName(), id);
    }
}
