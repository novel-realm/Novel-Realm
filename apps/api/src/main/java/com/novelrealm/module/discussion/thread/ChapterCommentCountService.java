package com.novelrealm.module.discussion.thread;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.catalog.novel.NovelCatalogService;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository.ChapterCommentCount;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;

/**
 * How many live messages the chapters carry, replies included, without loading any of them. The messages of the
 * members hidden from the reader, and those the reader reported, are not counted, so that the count matches the
 * threads.
 */
@Service
class ChapterCommentCountService {

    private final ChapterCommentRepository commentRepository;
    private final ChapterLookupService chapterCatalog;
    private final NovelCatalogService novelCatalog;
    private final UserDirectoryService userDirectory;
    private final CommunityReportService reports;

    ChapterCommentCountService(
            ChapterCommentRepository commentRepository,
            ChapterLookupService chapterCatalog,
            NovelCatalogService novelCatalog,
            UserDirectoryService userDirectory,
            CommunityReportService reports) {
        this.commentRepository = commentRepository;
        this.chapterCatalog = chapterCatalog;
        this.novelCatalog = novelCatalog;
        this.userDirectory = userDirectory;
        this.reports = reports;
    }

    /** @param email the signed-in reader, or null for an anonymous one, who sees every message */
    @Transactional(readOnly = true)
    long count(@Nullable String email, Long chapterId) {
        chapterCatalog.requireChapter(chapterId);

        return countsOf(email, List.of(chapterId)).getOrDefault(chapterId, 0L);
    }

    /**
     * The count of each chapter of a novel, for its list of chapters; a chapter without message is absent. An id a
     * merge absorbed counts the chapters of the work it went to.
     */
    @Transactional(readOnly = true)
    Map<Long, Long> countsByNovel(@Nullable String email, Long novelId) {
        Long workId = novelCatalog.requireCurrentNovel(novelId).id();

        Long readerId = readerOf(email);

        return byChapter(commentRepository.countByNovel(workId, userDirectory.hiddenFrom(readerId).asParameter(),
                reports.reportedBy(readerId, Target.CHAPTER_COMMENT)));
    }

    private Map<Long, Long> countsOf(@Nullable String email, Collection<Long> chapterIds) {
        Long readerId = readerOf(email);

        return byChapter(commentRepository.countByChapters(chapterIds, userDirectory.hiddenFrom(readerId).asParameter(),
                reports.reportedBy(readerId, Target.CHAPTER_COMMENT)));
    }

    private @Nullable Long readerOf(@Nullable String email) {
        return email == null ? null : userDirectory.requireIdByEmail(email);
    }

    private static Map<Long, Long> byChapter(List<ChapterCommentCount> counts) {
        return counts.stream().collect(Collectors.toMap(ChapterCommentCount::getChapterId, ChapterCommentCount::getCount));
    }
}
