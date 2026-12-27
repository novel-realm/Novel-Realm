package com.novelrealm.module.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.merge.WorkMergeLogService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;

class ReviewServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long NOVEL_ID = 7L;
    private static final long REVIEW_ID = 11L;
    private static final UserCardProjection AUTHOR =
            new UserCardProjection(3L, "reader", "/uploads/avatars/reader.png");

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final NovelCatalogService novelCatalog = mock(NovelCatalogService.class);
    private final WorkMergeLogService mergeLog = mock(WorkMergeLogService.class);
    private final CommunityPolicyService policy = org.mockito.Mockito.mock(CommunityPolicyService.class);
    private final CommunityReportService reports = mock(CommunityReportService.class);
    private final ReviewService service = new ReviewService(policy, reviewRepository, userDirectory,
            reports, novelCatalog, mergeLog, mock(ApplicationEventPublisher.class));

    @Test
    void createsAReviewWithABlankTextAsNoText() {
        when(userDirectory.requireCardByEmail(EMAIL)).thenReturn(AUTHOR);
        when(novelCatalog.lockCurrentWork(NOVEL_ID)).thenReturn(Optional.of(NOVEL_ID));
        when(reviewRepository.findByUserIdAndNovelId(AUTHOR.id(), NOVEL_ID)).thenReturn(Optional.empty());
        ArgumentCaptor<ReviewEntity> saved = ArgumentCaptor.forClass(ReviewEntity.class);
        when(reviewRepository.saveAndFlush(saved.capture())).thenAnswer(call -> stored(call.getArgument(0)));

        ReviewResponse response = service.upsert(EMAIL, NOVEL_ID, new UpsertReviewRequest(4, "   "));

        assertThat(saved.getValue().getUserId()).isEqualTo(AUTHOR.id());
        assertThat(saved.getValue().getNovelId()).isEqualTo(NOVEL_ID);
        assertThat(response.body()).isNull();
        assertThat(response.rating()).isEqualTo(4);
        assertThat(response.pseudo()).isEqualTo(AUTHOR.pseudo());
    }

    @Test
    void revisesTheExistingReviewOfTheReaderRatherThanAddingOne() {
        ReviewEntity existing = stored(new ReviewEntity(AUTHOR.id(), NOVEL_ID, (short) 2, "Meh"));
        when(userDirectory.requireCardByEmail(EMAIL)).thenReturn(AUTHOR);
        when(novelCatalog.lockCurrentWork(NOVEL_ID)).thenReturn(Optional.of(NOVEL_ID));
        when(reviewRepository.findByUserIdAndNovelId(AUTHOR.id(), NOVEL_ID)).thenReturn(Optional.of(existing));
        when(reviewRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        ReviewResponse response = service.upsert(EMAIL, NOVEL_ID, new UpsertReviewRequest(5, "  Better now  "));

        assertThat(existing.getRating()).isEqualTo((short) 5);
        assertThat(response.body()).isEqualTo("Better now");
    }

    @Test
    void refusesToShowAReviewTheReaderNeverWrote() {
        when(userDirectory.requireCardByEmail(EMAIL)).thenReturn(AUTHOR);
        when(mergeLog.currentWorkOf(NOVEL_ID)).thenReturn(NOVEL_ID);
        when(reviewRepository.findByUserIdAndNovelId(AUTHOR.id(), NOVEL_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOwn(EMAIL, NOVEL_ID)).isInstanceOf(ReviewNotFoundException.class);
    }

    @Test
    void refusesToDeleteAReviewTheReaderNeverWrote() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(AUTHOR.id());
        when(novelCatalog.lockCurrentWork(NOVEL_ID)).thenReturn(Optional.of(NOVEL_ID));
        when(reviewRepository.findByUserIdAndNovelId(AUTHOR.id(), NOVEL_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteOwn(EMAIL, NOVEL_ID, null)).isInstanceOf(ReviewNotFoundException.class);
        verify(reviewRepository, never()).delete(any());
    }

    @Test
    void listsTheNewestReviewsFirstInABoundedPageWithTheirAuthors() {
        PageRequest bounded = PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(novelCatalog.requireCurrentNovel(NOVEL_ID)).thenReturn(novel(NOVEL_ID));
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(AUTHOR.id());
        when(userDirectory.hiddenFrom(AUTHOR.id())).thenReturn(new HiddenMembersProjection(Set.of(9L)));
        ReviewEntity review = stored(new ReviewEntity(AUTHOR.id(), NOVEL_ID, (short) 3, null));
        when(reports.reportedBy(AUTHOR.id(), Target.REVIEW)).thenReturn(List.of(12L));
        when(reviewRepository.findByNovelIdAndUserIdNotInAndIdNotIn(NOVEL_ID, Set.of(9L), List.of(12L), bounded))
                .thenReturn(new PageImpl<>(List.of(review), bounded, 1));
        when(userDirectory.cardsByIds(Set.of(AUTHOR.id()))).thenReturn(Map.of(AUTHOR.id(), AUTHOR));

        Page<ReviewResponse> page = service.listForNovel(EMAIL, NOVEL_ID, -1, 500);

        assertThat(page.getContent()).singleElement().satisfies(response -> {
            assertThat(response.pseudo()).isEqualTo(AUTHOR.pseudo());
            assertThat(response.rating()).isEqualTo(3);
        });
    }

    @Test
    void distributesTheRatingsOfTheWorkAMergeMovedTheNovelIntoOverTheFiveStarsFromTheHighest() {
        when(novelCatalog.requireCurrentNovel(3L)).thenReturn(novel(NOVEL_ID));
        when(reviewRepository.countByRating(NOVEL_ID)).thenReturn(List.of(bucket(5, 2), bucket(1, 1)));

        ReviewSummaryResponse response = service.summarizeWithDistribution(3L);

        assertThat(response.distribution()).containsExactly(
                Map.entry(5, 2L), Map.entry(4, 0L), Map.entry(3, 0L), Map.entry(2, 0L), Map.entry(1, 1L));
        assertThat(response.count()).isEqualTo(3);
        assertThat(response.average()).isEqualTo(11.0 / 3);
        assertThat(response.reviewTextVisible()).isTrue();
    }

    @Test
    void aRatingChangedAfterTheDistributionWasReadCannotContradictItsAverage() {
        when(novelCatalog.requireCurrentNovel(NOVEL_ID)).thenReturn(novel(NOVEL_ID));
        when(reviewRepository.countByRating(NOVEL_ID)).thenReturn(List.of(bucket(5, 1))).thenReturn(List.of(bucket(1, 1)));

        var response = service.summarizeWithDistribution(NOVEL_ID);

        assertThat(response.distribution().get(5)).isOne();
        assertThat(response.average()).isEqualTo(5.0);
        verify(reviewRepository).countByRating(NOVEL_ID);
    }

    @Test
    void aNovelWithoutRatingsHasAZeroAverageAndCount() {
        when(novelCatalog.requireCurrentNovel(NOVEL_ID)).thenReturn(novel(NOVEL_ID));

        var response = service.summarizeWithDistribution(NOVEL_ID);

        assertThat(response.count()).isZero();
        assertThat(response.average()).isZero();
        assertThat(response.distribution().values()).containsExactly(0L, 0L, 0L, 0L, 0L);
    }

    private static NovelResponse novel(long id) {
        return new NovelResponse(id, "Saga", "Author", null, Instant.EPOCH);
    }

    private static ReviewRepository.RatingBucket bucket(int rating, long count) {
        return new ReviewRepository.RatingBucket() {
            @Override
            public int getRating() {
                return rating;
            }

            @Override
            public long getCount() {
                return count;
            }
        };
    }

    /** The review with the id the database gives it on insert. */
    private static ReviewEntity stored(ReviewEntity review) {
        ReflectionTestUtils.setField(review, "id", REVIEW_ID);

        return review;
    }
}
