package com.novelrealm.module.passage.anchor;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.chapter.ChapterResponse;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.discussion.feedback.CommentAccessService;
import com.novelrealm.module.discussion.message.CommentProjection.Mark;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

/**
 * The stored anchor of an annotation, read without the text of its chapter. A comment or a reaction shows to every
 * reader but those its author, or the author of the thread it answers, is hidden from; a quote shows to its reader
 * only, its publication having an anchor of its own. Past the spoiler gate of the database, {@code spoiler_open}, the
 * anchor waits for the reader to reveal it, as the anchors of a post or a direct message do.
 */
@Service
class AnnotationAnchorService {

    private final PassageAnnotationRepository annotationRepository;
    private final UserDirectoryService userDirectory;
    private final CommentAccessService access;
    private final ChapterLookupService chapterCatalog;
    private final LocatorService locators;

    AnnotationAnchorService(
            PassageAnnotationRepository annotationRepository,
            UserDirectoryService userDirectory,
            CommentAccessService access,
            ChapterLookupService chapterCatalog,
            LocatorService locators) {
        this.annotationRepository = annotationRepository;
        this.userDirectory = userDirectory;
        this.access = access;
        this.chapterCatalog = chapterCatalog;
        this.locators = locators;
    }

    /**
     * The anchor of the annotation.
     *
     * @throws ApiException {@code ANNOTATION_NOT_FOUND} when the reader may not see it, and
     *         {@code ANNOTATION_SPOILER_HIDDEN} when the spoiler gate keeps it closed and the reader did not reveal it
     */
    @Transactional(readOnly = true)
    AnnotationAnchorResponse anchor(String email, Long annotationId, boolean reveal) {
        Long viewerId = userDirectory.requireIdByEmail(email);
        PassageAnnotationEntity annotation = annotationRepository.findById(annotationId)
                .filter(found -> !found.isDeleted() && visible(found, viewerId))
                .orElseThrow(() -> new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));

        if (!reveal && !annotationRepository.isSpoilerOpen(annotationId, viewerId)) {
            throw new ApiException(PassageErrorKind.ANNOTATION_SPOILER_HIDDEN);
        }

        ChapterResponse chapter = chapterCatalog.requireChapter(annotation.getChapterId());

        var root = annotation.getThreadRoot();
        var mark = new Mark(annotation.isSpoiler(), !root.isDeleted() && root.isSpoiler());
        boolean showExcerpt = reveal || !mark.effective() || viewerId.equals(annotation.getUserId());

        return AnnotationAnchorResponse.of(annotation, chapter.novelId(),
                locators.locate(List.of(chapter), ChapterResponse::novelId, ChapterResponse::id), showExcerpt);
    }

    private boolean visible(PassageAnnotationEntity annotation, Long viewerId) {
        return switch (annotation.getKind()) {
            case COMMENT -> access.canRead(viewerId, SourceKind.PASSAGE_COMMENT, annotation.getId());
            case REACTION -> !userDirectory.hiddenFrom(viewerId).hides(annotation.getUserId());
            case QUOTE, HIGHLIGHT -> annotation.getUserId().equals(viewerId);
        };
    }
}
