package com.novelrealm.module.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorServiceTest.FixedLocators;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.catalog.novel.NovelResponse;
import com.novelrealm.module.discussion.authored.AuthoredChapterCommentProjection;
import com.novelrealm.module.discussion.authored.AuthoredChapterCommentService;
import com.novelrealm.module.passage.authored.AuthoredPassageCommentProjection;
import com.novelrealm.module.passage.authored.AuthoredPassageCommentService;
import com.novelrealm.platform.web.PageResponse;

class MyCommentsServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long CHAPTER_ID = 4L;
    private static final long NOVEL_ID = 7L;
    private static final String HASH = "0123456789abcdef";
    private static final String EXCERPT = "The start of the block";
    private static final Instant MIDNIGHT = Instant.parse("2026-12-01T00:00:00Z");

    private final AuthoredChapterCommentService chapterComments = mock(AuthoredChapterCommentService.class);
    private final AuthoredPassageCommentService passageComments = mock(AuthoredPassageCommentService.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final NovelCatalogService novelCatalog = mock(NovelCatalogService.class);
    private final MyCommentsService service = new MyCommentsService(
            chapterComments,
            passageComments,
            userDirectory,
            new MyCommentResponseService(chapterCatalog, novelCatalog, new FixedLocators().service()));

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(chapterCatalog.chaptersByIds(anyCollection()))
                .thenReturn(Map.of(CHAPTER_ID, new ChapterResponse(CHAPTER_ID, NOVEL_ID, NOVEL_ID, 3, "Chapter", "/c/1", java.time.Instant.EPOCH)));
        when(novelCatalog.novelsByIds(anyCollection())).thenReturn(Map.of(NOVEL_ID, new NovelResponse(NOVEL_ID, "Blades", "Author", null, Instant.EPOCH)));
    }

    @Test
    void mergesBothKindsOfMessagesTheNewestFirstAndServesTheAskedPage() {
        when(chapterComments.latest(READER_ID, 4))
                .thenReturn(List.of(chapterComment(1L, 4), chapterComment(2L, 1)));
        when(passageComments.latest(READER_ID, 4)).thenReturn(List.of(
                passageComment(10L, 3, EXCERPT), passageComment(11L, 2, null)));
        when(chapterComments.count(READER_ID)).thenReturn(2L);
        when(passageComments.count(READER_ID)).thenReturn(3L);

        PageResponse<MyCommentResponse> page = service.list(EMAIL, 1, 2);

        assertThat(page.content()).extracting(MyCommentResponse::id).containsExactly(11L, 2L);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.content().getFirst().blockIndex()).isEqualTo(1);
        assertThat(page.content().getFirst().passageExcerpt()).isNull();
    }

    @Test
    void quotesTheStartOfThePassageAtThePlaceItWasWritten() {
        when(passageComments.latest(eq(READER_ID), eq(20))).thenReturn(List.of(passageComment(10L, 3, EXCERPT)));

        MyCommentResponse comment = service.list(EMAIL, 0, 20).content().getFirst();

        assertThat(comment.kind()).isEqualTo(MyCommentResponse.Kind.PASSAGE);
        assertThat(comment.blockIndex()).isEqualTo(1);
        assertThat(comment.passageExcerpt()).isEqualTo(EXCERPT);
        assertThat(comment.textHash()).isEqualTo(HASH);
        assertThat(comment.novelTitle()).isEqualTo("Blades");
        assertThat(comment.chapterNumber()).isEqualTo(3);
    }

    private static AuthoredChapterCommentProjection chapterComment(long id, int hoursAfterMidnight) {
        return new AuthoredChapterCommentProjection(id, "Text", null, null, false, false, CHAPTER_ID,
                MIDNIGHT.plusSeconds(hoursAfterMidnight * 3600L));
    }

    private static AuthoredPassageCommentProjection passageComment(long id, int hoursAfterMidnight,
            @Nullable String excerpt) {
        return new AuthoredPassageCommentProjection(id, "Text", null, null, false, false, CHAPTER_ID, 1, HASH,
                null, null, excerpt, MIDNIGHT.plusSeconds(hoursAfterMidnight * 3600L));
    }
}
