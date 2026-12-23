package com.novelrealm.module.passage.anchor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorServiceTest.FixedLocators;
import com.novelrealm.module.discussion.feedback.CommentAccessService;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Quotation;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.QuoteSpan;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

class AnnotationAnchorServiceTest {

    private static final String EMAIL = "reader@example.com";
    private static final long READER_ID = 3L;
    private static final long AUTHOR_ID = 8L;
    private static final long HIDDEN_ID = 9L;
    private static final long CHAPTER_ID = 4L;
    private static final long NOVEL_ID = 7L;
    private static final Anchor ANCHOR = new Anchor(CHAPTER_ID, 2, "0123456789abcdef", null, "fedcba9876543210");

    private final PassageAnnotationRepository annotationRepository = mock(PassageAnnotationRepository.class);
    private final UserDirectoryService userDirectory = mock(UserDirectoryService.class);
    private final CommentAccessService access = mock(CommentAccessService.class);
    private final ChapterLookupService chapterCatalog = mock(ChapterLookupService.class);
    private final FixedLocators locators = new FixedLocators();
    private final AnnotationAnchorService service =
            new AnnotationAnchorService(annotationRepository, userDirectory, access, chapterCatalog, locators.service());

    @BeforeEach
    void signIn() {
        when(userDirectory.requireIdByEmail(EMAIL)).thenReturn(READER_ID);
        when(userDirectory.hiddenFrom(READER_ID)).thenReturn(new HiddenMembersProjection(Set.of(HIDDEN_ID)));
        when(chapterCatalog.requireChapter(CHAPTER_ID))
                .thenReturn(new ChapterResponse(CHAPTER_ID, NOVEL_ID, NOVEL_ID, 2, "Chapter", "/c/1",
                        Instant.EPOCH));
        when(annotationRepository.isSpoilerOpen(anyLong(), anyLong())).thenReturn(true);
        when(access.canRead(READER_ID, SourceKind.PASSAGE_COMMENT, 12L)).thenReturn(true);
    }

    @Test
    void givesTheAnchorOfACommentAsStoredWithItsExcerptAndItsLocators() {
        PassageAnnotationEntity comment = stored(PassageAnnotationEntity.comment(AUTHOR_ID, ANCHOR, null, "Text"), 12L);
        comment.keepExcerpt("The block");
        var chapter = locators.chapter(CHAPTER_ID, NOVEL_ID, 70L);

        assertThat(service.anchor(EMAIL, 12L, false)).isEqualTo(new AnnotationAnchorResponse(12L,
                PassageAnnotationKind.COMMENT, CHAPTER_ID, NOVEL_ID, 2, "0123456789abcdef", null, "fedcba9876543210",
                1, null, "The block", locators.editionOf(CHAPTER_ID), chapter));
    }

    @Test
    void givesTheRangeOfAQuoteToItsReaderOnly() {
        QuoteSpan span = new QuoteSpan(4, "aaaaaaaaaaaaaaaa");
        stored(PassageAnnotationEntity.quote(READER_ID, ANCHOR, new Quotation(0, 3, "Two\n\nblocks", span)), 12L);
        stored(PassageAnnotationEntity.quote(AUTHOR_ID, ANCHOR, new Quotation(0, 3, "Two", null)), 13L);

        AnnotationAnchorResponse mine = service.anchor(EMAIL, 12L, false);

        assertThat(mine.blockCount()).isEqualTo(3);
        assertThat(mine.rangeHash()).isEqualTo("aaaaaaaaaaaaaaaa");
        assertThatThrownBy(() -> service.anchor(EMAIL, 13L, false))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
    }

    @Test
    void hidesTheCommentTheReaderMayNotReadAndTheReactionOfAHiddenMember() {
        stored(PassageAnnotationEntity.comment(AUTHOR_ID, ANCHOR, null, "Reply"), 12L);
        stored(PassageAnnotationEntity.reaction(HIDDEN_ID, ANCHOR, "🔥"), 13L);
        when(access.canRead(READER_ID, SourceKind.PASSAGE_COMMENT, 12L)).thenReturn(false);

        for (long annotationId : new long[]{12L, 13L, 14L}) {
            assertThatThrownBy(() -> service.anchor(EMAIL, annotationId, false))
                    .isInstanceOfSatisfying(ApiException.class, error ->
                            assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_NOT_FOUND));
        }
    }

    @Test
    void waitsForTheReaderToRevealAnAnnotationPastTheSpoilerGate() {
        stored(PassageAnnotationEntity.reaction(AUTHOR_ID, ANCHOR, "🔥"), 12L);
        when(annotationRepository.isSpoilerOpen(12L, READER_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.anchor(EMAIL, 12L, false))
                .isInstanceOfSatisfying(ApiException.class, error ->
                        assertThat(error.code()).isEqualTo(PassageErrorKind.ANNOTATION_SPOILER_HIDDEN));
        assertThat(service.anchor(EMAIL, 12L, true).kind()).isEqualTo(PassageAnnotationKind.REACTION);
    }

    @Test
    void doesNotAskTheGateForAnAnnotationTheReaderMayNotSee() {
        stored(PassageAnnotationEntity.reaction(HIDDEN_ID, ANCHOR, "🔥"), 12L);

        assertThatThrownBy(() -> service.anchor(EMAIL, 12L, false)).isInstanceOf(ApiException.class);
        verify(annotationRepository, never()).isSpoilerOpen(anyLong(), anyLong());
    }

    private PassageAnnotationEntity stored(PassageAnnotationEntity annotation, long id) {
        ReflectionTestUtils.setField(annotation, "id", id);
        when(annotationRepository.findById(id)).thenReturn(Optional.of(annotation));

        return annotation;
    }
}
