package com.novelrealm.module.review;

import jakarta.validation.Valid;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novelrealm.platform.web.PageResponse;

/** The author of a review is always the signed-in reader: no user id comes from the URL. */
@RestController
@RequestMapping("/api/novels/{novelId}/reviews")
class ReviewController {

    private static final String FIRST_PAGE = "0";
    private static final String DEFAULT_PAGE_SIZE = "10";

    private final ReviewService reviewService;

    ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    ResponseEntity<PageResponse<ReviewResponse>> list(
            @PathVariable Long novelId,
            @RequestParam(defaultValue = FIRST_PAGE) int page,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) int size,
            Authentication authentication) {
        return ResponseEntity.ok(PageResponse.from(reviewService.listForNovel(authentication.getName(), novelId, page, size)));
    }

    @GetMapping("/summary")
    ResponseEntity<ReviewSummaryResponse> summary(@PathVariable Long novelId, Authentication authentication) {
        return ResponseEntity.ok(reviewService.summarizeWithDistribution(authentication.getName(), novelId));
    }

    @GetMapping("/me")
    ResponseEntity<ReviewResponse> myReview(@PathVariable Long novelId, Authentication authentication) {
        return ResponseEntity.ok(reviewService.getOwn(authentication.getName(), novelId));
    }

    @PutMapping
    ResponseEntity<ReviewResponse> upsert(
            @PathVariable Long novelId,
            @Valid @RequestBody UpsertReviewRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(reviewService.upsert(authentication.getName(), novelId, request));
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteMine(@PathVariable Long novelId, @RequestParam(required = false) @Nullable Long reviewId,
            Authentication authentication) {
        reviewService.deleteOwn(authentication.getName(), novelId, reviewId);
    }
}
