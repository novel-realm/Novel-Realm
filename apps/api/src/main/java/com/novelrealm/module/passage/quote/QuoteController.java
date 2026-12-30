package com.novelrealm.module.passage.quote;

import java.util.List;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.passage.anchor.QuoteAnchorService;
import com.novelrealm.platform.web.PageResponse;

/** The quotes of the signed-in reader: no user id travels in a path, so nobody reads the collection of another. */
@RestController
@RequestMapping("/api")
class QuoteController {

    private final QuoteService quoteService;
    private final QuoteCollectionService collectionService;
    private final QuoteAnchorService anchors;
    private final QuoteChangeService changes;

    QuoteController(QuoteService quoteService, QuoteCollectionService collectionService, QuoteAnchorService anchors,
            QuoteChangeService changes) {
        this.anchors = anchors;
        this.changes = changes;
        this.quoteService = quoteService;
        this.collectionService = collectionService;
    }

    /**
     * Idempotent for one reader and one selection: the same words kept twice answer the first quote, with 200. The save
     * sent again under its {@code Idempotency-Key}, after a lost answer, still answers 201.
     */
    @PostMapping("/chapters/{chapterId}/quotes")
    @ApiResponse(responseCode = "201", description = "Kept", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Kept already over the same range", useReturnTypeSchema = true)
    ResponseEntity<QuoteResponse> create(
            @PathVariable Long chapterId,
            @RequestHeader(value = "Idempotency-Key", required = false) @Nullable String key,
            @Valid @RequestBody CreateQuoteRequest request,
            Authentication authentication) {
        QuoteService.QuoteCreation creation = quoteService.create(authentication.getName(), chapterId, key, request);
        HttpStatus status = creation.created() ? HttpStatus.CREATED : HttpStatus.OK;

        return ResponseEntity.status(status).body(creation.quote());
    }

    @GetMapping("/chapters/{chapterId}/quotes")
    ResponseEntity<List<ChapterQuoteResponse>> listInChapter(
            @PathVariable Long chapterId, Authentication authentication) {
        return ResponseEntity.ok(collectionService.listInChapter(authentication.getName(), chapterId));
    }

    @GetMapping("/me/quotes")
    ResponseEntity<PageResponse<QuoteResponse>> list(
            @ModelAttribute QuoteListRequest request, Authentication authentication) {
        return ResponseEntity.ok(PageResponse.from(collectionService.list(authentication.getName(), request)));
    }

    @GetMapping("/me/quotes/counts")
    ResponseEntity<List<NovelQuoteCountResponse>> counts(Authentication authentication) {
        return ResponseEntity.ok(collectionService.countsByNovel(authentication.getName()));
    }

    @GetMapping("/quotes/{quoteId}/anchor")
    ResponseEntity<QuoteAnchorResponse> anchor(@PathVariable Long quoteId, Authentication authentication) {
        return ResponseEntity.ok(anchors.resolveAnchor(authentication.getName(), quoteId));
    }

    /** Marks the quote as a spoiler, which veils its publication as the spoiler gate says. */
    @PutMapping("/quotes/{quoteId}/spoiler")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void markSpoiler(@PathVariable Long quoteId, Authentication authentication) {
        changes.markSpoiler(authentication.getName(), quoteId, true);
    }

    @DeleteMapping("/quotes/{quoteId}/spoiler")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unmarkSpoiler(@PathVariable Long quoteId, Authentication authentication) {
        changes.markSpoiler(authentication.getName(), quoteId, false);
    }

    @DeleteMapping("/quotes/{quoteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long quoteId, Authentication authentication) {
        changes.delete(authentication.getName(), quoteId);
    }
}
