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
import com.novelrealm.platform.stream.InboxClient;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;
import com.novelrealm.platform.web.PageResponse;

/**
 * The reviews of the novels: a reader has one review per novel, which {@link #upsert} creates or revises. An absorbed id
 * addresses the surviving work for both reads and writes.
 */
@Service
class ReviewService {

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
        PageRequest request = PageResponse.boundedRequest(page, size).withSort(NEWEST_FIRST);
        Page<ReviewEntity> reviews = reviewRepository.findByNovelIdAndUserIdNotInAndIdNotIn(workId,
                userDirectory.hiddenFrom(readerId).asParameter(), reports.reportedBy(readerId, Target.REVIEW), request);

        Set<Long> authorIds = reviews.stream().map(ReviewEntity::getUserId).collect(Collectors.toSet());
        Map<Long, UserCardProjection> authors = userDirectory.cardsByIds(authorIds);

        return reviews.map(review -> {
            var shown = ReviewResponse.from(review, Objects.requireNonNull(authors.get(review.getUserId())), null);

            return shown.body() != null && InboxClient.ignoresMark(review.isSpoiler(), review.getUserId().equals(readerId))
                    ? shown.saying(InboxClient.spoilerLine()) : shown;
        });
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
        boolean unchanged = existing.filter(row -> row.matches(rating, body, request.spoiler())).isPresent();
        checkTarget(request.expectedReviewId(), existing, unchanged);

        if (!unchanged) {
            policy.record(author.id(), CommunityPolicyService.Action.REVIEW);
        }

        existing.ifPresent(review -> review.revise(rating, body));
        ReviewEntity review = existing.orElseGet(() -> new ReviewEntity(author.id(), workId, rating, body));
        boolean marked = review.isSpoiler();

        review.markSpoiler(request.spoiler());

        // The flush runs the update callback now, so that the response carries the new update time.
        ReviewEntity saved = reviewRepository.saveAndFlush(review);

        if (existing.isEmpty()) {
            events.publishEvent(new ReviewActivityEvent.Created(saved.getId()));
        } else if (saved.isSpoiler() != marked) {
            events.publishEvent(new ReviewActivityEvent.MarkChanged(saved.getId()));
        }

        return ownReview(saved, author);
    }

    /** A legacy editor cannot identify which review survived a merge. Keep its writes on the original work. */
    private Optional<Long> lockTarget(Long novelId, @Nullable Long expectedId) {
        return novelCatalog.lockCurrentWork(novelId).filter(id -> expectedId != null || id.equals(novelId));
    }

    /** A first save can be retried after a lost response. An old editor must never replace a different review. */
    private static void checkTarget(@Nullable Long expectedId, Optional<ReviewEntity> existing, boolean unchanged) {
        if (expectedId == null || expectedId.equals(existing.map(ReviewEntity::getId).orElse(0L))) {
            return;
        }

        if (expectedId == 0 && unchanged) {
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

        events.publishEvent(new ReviewActivityEvent.Withdrawn(userId, review.getId()));
        reviewRepository.delete(review);
    }

    @Transactional(readOnly = true)
    ReviewSummaryResponse summarizeWithDistribution(Long novelId) {
        var work = novelCatalog.requireCurrentNovel(novelId);
        Map<Integer, Long> counts = reviewRepository.countByRating(work.id()).stream()
                .collect(Collectors.toMap(
                        ReviewRepository.RatingBucket::getRating,
                        ReviewRepository.RatingBucket::getCount));

        Map<Integer, Long> distribution = new LinkedHashMap<>();

        long total = 0;
        long stars = 0;

        for (int rating = UpsertReviewRequest.HIGHEST_RATING; rating >= UpsertReviewRequest.LOWEST_RATING; rating--) {
            long count = counts.getOrDefault(rating, 0L);
            distribution.put(rating, count);
            total += count;
            stars += rating * count;
        }

        double average = total == 0 ? 0 : (double) stars / total;

        return new ReviewSummaryResponse(average, total, distribution, true, work.author());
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
