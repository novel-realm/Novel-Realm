package com.novelrealm.module.insight.novel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.LongStream;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.NovelReaderResponse;
import com.novelrealm.module.insight.novel.NovelInsightDetailResponse.ReadingStepResponse;
import com.novelrealm.module.insight.novel.NovelReaderService.NovelReader;

class NovelReaderServiceTest {

    @Test
    void aLongNovelIsCutInEightRangesAtMost() {
        assertThat(NovelReaderService.steps(readersAt(2500), 2600)).extracting(ReadingStepResponse::toChapter)
                .containsExactly(10L, 50L, 100L, 200L, 500L, 1000L, 2000L, 2600L);
    }

    @Test
    void aShortNovelIsCutFinerAndEndsAtItsLastChapter() {
        assertThat(NovelReaderService.steps(readersAt(30), 30)).extracting(ReadingStepResponse::fromChapter,
                ReadingStepResponse::toChapter).containsExactly(range(1, 5), range(6, 10), range(11, 20), range(21, 30));
    }

    @Test
    void theRangesPastTheFurthestReaderAreLeftOutAndTheEmptyOnesBeforeAreKept() {
        List<ReadingStepResponse> steps = NovelReaderService.steps(readersAt(1, 5, 11), 1000);

        assertThat(steps).extracting(ReadingStepResponse::toChapter).containsExactly(10L, 50L);
        assertThat(NovelReaderService.steps(readersAt(60), 1000)).extracting(ReadingStepResponse::members)
                .containsExactly(0L, 0L, 1L);
    }

    @Test
    void aReaderPastTheChaptersTheCatalogueHoldsStretchesTheLastRange() {
        assertThat(NovelReaderService.steps(readersAt(9), 7)).extracting(ReadingStepResponse::fromChapter,
                ReadingStepResponse::toChapter).containsExactly(range(1, 5), range(6, 9));
    }

    @Test
    void aNovelWithoutAKnownChapterReadHasNoRange() {
        assertThat(NovelReaderService.steps(readersAt(0), 100)).isEmpty();
        assertThat(NovelReaderService.steps(List.of(), 0)).isEmpty();
    }

    private static Tuple range(long from, long to) {
        return Tuple.tuple(from, to);
    }

    private static List<NovelReader> readersAt(long... chapters) {
        return LongStream.of(chapters).mapToObj(chapter -> new NovelReader(
                new NovelReaderResponse(chapter, "Reader", "chikari", chapter, 0, 0, 0, true, null), false, true)).toList();
    }
}
