package com.novelrealm.module.discussion.thread;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentPageResponse;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository.ChapterCommentCount;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;

/**
 * The threads under a chapter: a page of roots, with the live replies of the whole page loaded in one query, and on the
 * first page the number of live messages of the chapter, which the reader shows with them. The messages, reactions and
 * votes of the members hidden from the reader are left out, of the threads as of the number, and so are the messages
 * the reader reported.
 */
@Service
class ChapterThreadService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ChapterCommentRepository commentRepository;
    private final ChapterLookupService chapterCatalog;
    private final UserDirectoryService userDirectory;
    private final CommunityReportService reports;
    private final ChapterCommentResponseService responses;

    ChapterThreadService(
            ChapterCommentRepository commentRepository,
            ChapterLookupService chapterCatalog,
            UserDirectoryService userDirectory,
            CommunityReportService reports,
            ChapterCommentResponseService responses) {
        this.commentRepository = commentRepository;
        this.chapterCatalog = chapterCatalog;
        this.userDirectory = userDirectory;
        this.reports = reports;
        this.responses = responses;
    }

    /** @param email the signed-in reader, or null for an anonymous one, whose messages are then never marked */
    @Transactional(readOnly = true)
    ChapterCommentPageResponse listThreads(@Nullable String email, Long chapterId, ThreadPageRequest request) {
        chapterCatalog.requireChapter(chapterId);
        Pageable pageable = PageRequest.of(Math.max(request.page(), 0), Math.clamp(request.size(), 1, MAX_PAGE_SIZE));
        Long readerId = email == null ? null : userDirectory.requireIdByEmail(email);
        HiddenMembersProjection hidden = userDirectory.hiddenFrom(readerId);
        Collection<Long> reported = reports.reportedBy(readerId, Target.CHAPTER_COMMENT);
        Page<ChapterCommentEntity> roots = switch (request.order()) {
            case DISCUSSED -> commentRepository.findRootsDiscussed(chapterId, hidden.asParameter(), reported, pageable);
            case RECENT -> commentRepository.findRootsRecent(chapterId, hidden.asParameter(), reported, pageable);
        };

        List<ChapterCommentResponse> threads =
                responses.threads(roots.getContent(), repliesOf(roots.getContent(), hidden, reported), readerId, hidden);
        Long total = pageable.getPageNumber() == 0 ? totalOf(chapterId, hidden, reported) : null;

        return ChapterCommentPageResponse.from(new PageImpl<>(threads, pageable, roots.getTotalElements()), total);
    }

    /** As the count of the chapter's messages tells it apart: replies included, hidden members and reported messages left out. */
    private long totalOf(Long chapterId, HiddenMembersProjection hidden, Collection<Long> reported) {
        return commentRepository.countByChapters(List.of(chapterId), hidden.asParameter(), reported).stream()
                .mapToLong(ChapterCommentCount::getCount)
                .sum();
    }

    private Map<Long, List<ChapterCommentEntity>> repliesOf(
            List<ChapterCommentEntity> roots, HiddenMembersProjection hidden, Collection<Long> reported) {
        if (roots.isEmpty()) {
            return Map.of();
        }

        Map<Long, List<ChapterCommentEntity>> repliesByRoot = new HashMap<>();
        List<Long> rootIds = roots.stream().map(ChapterCommentEntity::getId).toList();

        for (ChapterCommentEntity reply :
                commentRepository.findVisibleRepliesOf(rootIds, hidden.asParameter(), reported)) {
            repliesByRoot.computeIfAbsent(reply.getThreadRoot().getId(), rootId -> new ArrayList<>()).add(reply);
        }

        return repliesByRoot;
    }
}
