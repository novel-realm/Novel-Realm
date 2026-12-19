package com.novelrealm.module.catalog.curation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.edition.EditionService;
import com.novelrealm.module.catalog.merge.WorkMergeLogService;
import com.novelrealm.module.catalog.merge.WorkMergeResponse;
import com.novelrealm.module.catalog.merge.WorksMergedEvent;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelNotFoundException;
import com.novelrealm.platform.web.ApiException;

class WorkMergeServiceTest {

    private static final String ADMIN = "admin@example.com";
    private static final long ADMIN_ID = 2L;
    private static final long KEPT = 4L;
    private static final long ABSORBED = 9L;
    private static final long OTHER = 11L;
    private static final WorkMergeRequest REQUEST = new WorkMergeRequest(KEPT, ABSORBED);
    private static final WorkMergeResponse DONE =
            new WorkMergeResponse(KEPT, ABSORBED, "Saga", ADMIN_ID, Instant.parse("2026-12-14T10:00:00Z"));

    private final NovelCatalogService novels = mock(NovelCatalogService.class);
    private final EditionService editions = mock(EditionService.class);
    private final ChapterLookupService chapters = mock(ChapterLookupService.class);
    private final WorkMergeLogService mergeLog = mock(WorkMergeLogService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final WorkMergeService service =
            new WorkMergeService(novels, editions, chapters, mergeLog, userDirectory, events);

    @Test
    void movesTheEditionsThenTheChaptersThenWhatTheModulesHoldBeforeTheAbsorbedRowGoesAndTheLogKeepsIt() {
        when(novels.lockForMerge(KEPT, ABSORBED)).thenReturn(Optional.of("Saga"));
        when(userDirectory.requireIdByEmail(ADMIN)).thenReturn(ADMIN_ID);
        when(mergeLog.record(KEPT, ABSORBED, "Saga", ADMIN_ID)).thenReturn(DONE);

        assertThat(service.merge(ADMIN, REQUEST)).isEqualTo(DONE);

        InOrder order = inOrder(userDirectory, novels, editions, chapters, events, mergeLog);
        order.verify(userDirectory).lockWriter(ADMIN_ID);
        order.verify(novels).lockForMerge(KEPT, ABSORBED);
        order.verify(editions).moveEditions(ABSORBED, KEPT);
        order.verify(chapters).moveToWork(ABSORBED, KEPT);
        order.verify(events).publishEvent(new WorksMergedEvent(KEPT, ABSORBED));
        order.verify(novels).absorb(ABSORBED);
        order.verify(mergeLog).record(KEPT, ABSORBED, "Saga", ADMIN_ID);
    }

    @Test
    void aMergeAskedAgainAnswersTheMergeItsLogKeeps() {
        when(novels.lockForMerge(KEPT, ABSORBED)).thenReturn(Optional.empty());
        when(mergeLog.mergeThatAbsorbed(ABSORBED)).thenReturn(Optional.of(DONE));

        assertThat(service.merge(ADMIN, REQUEST)).isEqualTo(DONE);

        verify(novels, never()).absorb(anyLong());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void refusesAWorkIntoItselfBeforeLockingAnything() {
        assertThat(codeOf(new WorkMergeRequest(KEPT, KEPT))).isEqualTo("WORK_MERGE_SAME_WORK");

        verify(novels, never()).lockForMerge(anyLong(), anyLong());
    }

    @Test
    void refusesAWorkAMergeAbsorbedIntoAnother() {
        when(novels.lockForMerge(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(mergeLog.mergeThatAbsorbed(ABSORBED)).thenReturn(Optional.of(DONE));

        assertThat(codeOf(new WorkMergeRequest(OTHER, ABSORBED))).isEqualTo("WORK_ABSORBED");
        assertThat(codeOf(new WorkMergeRequest(ABSORBED, OTHER))).isEqualTo("WORK_ABSORBED");
    }

    @Test
    void aWorkThatDoesNotExistIsNotFound() {
        when(novels.lockForMerge(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(mergeLog.mergeThatAbsorbed(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.merge(ADMIN, REQUEST)).isInstanceOf(NovelNotFoundException.class);

        verify(editions, never()).moveEditions(anyLong(), anyLong());
    }

    private String codeOf(WorkMergeRequest request) {
        Throwable refusal = catchThrowable(() -> service.merge(ADMIN, request));

        assertThat(refusal).isInstanceOf(WorkMergeRefusedException.class);

        return ((ApiException) refusal).code().name();
    }
}
