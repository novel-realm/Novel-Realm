package com.novelrealm.module.review;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.merge.WorkMergeLogService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelNotFoundException;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * The reviews of the novels: a reader has one review per novel, which {@link #upsert} creates or revises. An absorbed id
 * addresses the surviving work for both reads and writes.
 */
@Service
class ReviewService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private final CommunityPolicyService policy;
    private final ReviewRepository reviewRepository;
    private final UserDirectoryService userDirectory;
    private final CommunityReportService reports;
    private final NovelCatalogService novelCatalog;
    private final WorkMergeLogService mergeLog;
    private final ApplicationEventPublisher events;

    ReviewService(
            CommunityPolicyService policy,
            ReviewRepository reviewRepository, UserDirectoryService userDirectory, CommunityReportService reports,
            NovelCatalogService novelCatalog, WorkMergeLogService mergeLog, ApplicationEventPublisher events) {
        this.policy = policy;
        this.reviewRepository = reviewRepository;
        this.userDirectory = userDirectory;
        this.reports = reports;
        this.novelCatalog = novelCatalog;
        this.mergeLog = mergeLog;
        this.events = events;
    }

    /** The reader's restrictions and reports apply before pagination. The book's aggregate rating remains common to everyone. */
    @Transactional(readOnly = true)
    Page<ReviewResponse> listForNovel(String email, Long novelId, int page, int size) {
        Long workId = novelCatalog.requireCurrentNovel(novelId).id();
        Long readerId = userDirectory.requireIdByEmail(email);
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), NEWEST_FIRST);
        Page<ReviewEntity> reviews = reviewRepository.findByNovelIdAndUserIdNotInAndIdNotIn(workId,
                userDirectory.hiddenFrom(readerId).asParameter(), reports.reportedBy(readerId, Target.REVIEW), request);

        Set<Long> authorIds = reviews.stream().map(ReviewEntity::getUserId).collect(Collectors.toSet());
        Map<Long, UserCardProjection> authors = userDirectory.cardsByIds(authorIds);

        return reviews.map(
                review -> ReviewResponse.from(review, Objects.requireNonNull(authors.get(review.getUserId())), null));
    }

    @Transactional(readOnly = true)
    ReviewResponse getOwn(String email, Long novelId) {
        UserCardProjection author = userDirectory.requireCardByEmail(email);

        return ownReview(requireReview(author.id(), mergeLog.currentWorkOf(novelId)), author);
    }

    /**
     * A blank text is stored as no text: a review without a comment and one with an empty comment are the same. The
     * author is locked before the read, so that two first reviews at once revise one row instead of racing to insert it.
     */
    @Transactional
    ReviewResponse upsert(String email, Long novelId, UpsertReviewRequest request) {
        UserCardProjection author = userDirectory.requireCardByEmail(email);
        short rating = request.rating().shortValue();
        @Nullable String body = normalizeBody(request.body());
        userDirectory.lockWriter(author.id());

        Long workId = lockTarget(novelId, request.expectedReviewId()).orElseThrow(() -> new NovelNotFoundException(novelId));
        Optional<ReviewEntity> existing = reviewRepository.findByUserIdAndNovelId(author.id(), workId);
        checkTarget(request.expectedReviewId(), existing, rating, body);

        if (existing.isEmpty() || existing.get().getRating() != rating || !Objects.equals(existing.get().getBody(), body)) {
            policy.record(author.id(), CommunityPolicyService.Action.REVIEW);
        }

        existing.ifPresent(review -> review.revise(rating, body));
        ReviewEntity review = existing.orElseGet(() -> new ReviewEntity(author.id(), workId, rating, body));

        // The flush runs the update callback now, so that the response carries the new update time.
        return ownReview(reviewRepository.saveAndFlush(review), author);
    }

    /** A legacy editor cannot identify which review survived a merge. Keep its writes on the original work. */
    private Optional<Long> lockTarget(Long novelId, @Nullable Long expectedId) {
        return novelCatalog.lockCurrentWork(novelId).filter(id -> expectedId != null || id.equals(novelId));
    }

    /** A first save can be retried after a lost response. An old editor must never replace a different review. */
    private static void checkTarget(@Nullable Long expectedId, Optional<ReviewEntity> existing, short rating,
            @Nullable String body) {
        if (expectedId == null || expectedId.equals(existing.map(ReviewEntity::getId).orElse(0L))) {
            return;
        }

        if (expectedId == 0 && existing.filter(row ->
                row.getRating() == rating && Objects.equals(row.getBody(), body)).isPresent()) {
            return;
        }

        throw new ApiException(ErrorKind.Platform.REQUEST_CONFLICT);
    }

    private ReviewResponse ownReview(ReviewEntity review, UserCardProjection author) {
        return ReviewResponse.from(review, author, reviewRepository.publicationId(review.getId(), author.id()).orElse(null));
    }

    /** Locked as {@link #upsert} is, so that neither revises nor deletes a review another call has just deleted. */
    @Transactional
    void deleteOwn(String email, Long novelId, @Nullable Long expectedId) {
        Long userId = userDirectory.requireIdByEmail(email);
        userDirectory.lockWriter(userId);

        Long workId = lockTarget(novelId, expectedId).orElseThrow(() -> new ReviewNotFoundException(novelId));
        ReviewEntity review = requireReview(userId, workId);

        // A delayed removal must never delete a replacement published from another device during the undo window.
        if (expectedId != null && !expectedId.equals(review.getId())) {
            throw new ReviewNotFoundException(novelId);
        }

        events.publishEvent(new ReviewDeletedEvent(userId, review.getId()));
        reviewRepository.delete(review);
    }

    @Transactional(readOnly = true)
    ReviewSummaryResponse summarizeWithDistribution(String email, Long novelId) {
        Long workId = novelCatalog.requireCurrentNovel(novelId).id();
        Map<Integer, Long> counts = reviewRepository.countByRating(workId).stream()
                .collect(Collectors.toMap(
                        ReviewRepository.RatingBucket::getRating,
                        ReviewRepository.RatingBucket::getCount));

        Map<Integer, Long> distribution = new LinkedHashMap<>();

        for (int rating = UpsertReviewRequest.HIGHEST_RATING; rating >= UpsertReviewRequest.LOWEST_RATING; rating--) {
            distribution.put(rating, counts.getOrDefault(rating, 0L));
        }

        ReviewRepository.RatingSummary summary = reviewRepository.summarizeByNovelId(workId);
        boolean visible = reviewRepository.reviewTextVisible(userDirectory.requireIdByEmail(email), workId);

        return new ReviewSummaryResponse(summary.getAverage(), summary.getCount(), distribution, visible);
    }

    private ReviewEntity requireReview(Long userId, Long novelId) {
        return reviewRepository.findByUserIdAndNovelId(userId, novelId)
                .orElseThrow(() -> new ReviewNotFoundException(novelId));
    }

    private static @Nullable String normalizeBody(@Nullable String body) {
        if (body == null || body.isBlank()) {
            return null;
        }

        return body.strip();
    }
}
