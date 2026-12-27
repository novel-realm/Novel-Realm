package com.novelrealm.module.activity;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.authored.AuthoredChapterCommentService;
import com.novelrealm.module.passage.authored.AuthoredPassageCommentService;
import com.novelrealm.platform.web.PageResponse;

/**
 * Everything the signed-in user wrote, in one feed by date, though the messages live in two tables. Page N of the
 * merge needs the first (N + 1) × size rows of each table, whatever the interleaving of their dates: more rows than
 * the page, but small ones, of one user. A SQL union over both tables would cost its upkeep at each schema change.
 */
@Service
class MyCommentsService {

    private static final Comparator<AuthoredCommentProjection> NEWEST_FIRST =
            Comparator.comparing(AuthoredCommentProjection::createdAt).reversed();

    private final AuthoredChapterCommentService chapterComments;
    private final AuthoredPassageCommentService passageComments;
    private final UserDirectoryService userDirectory;
    private final MyCommentResponseService responses;

    MyCommentsService(
            AuthoredChapterCommentService chapterComments,
            AuthoredPassageCommentService passageComments,
            UserDirectoryService userDirectory,
            MyCommentResponseService responses) {
        this.chapterComments = chapterComments;
        this.passageComments = passageComments;
        this.userDirectory = userDirectory;
        this.responses = responses;
    }

    @Transactional(readOnly = true)
    PageResponse<MyCommentResponse> list(String email, int page, int size) {
        Long userId = userDirectory.requireIdByEmail(email);
        var request = PageResponse.boundedRequest(page, size);
        int safeSize = request.getPageSize();
        int rowsNeeded = Math.toIntExact(request.getOffset() + safeSize);

        List<AuthoredCommentProjection> slice = Stream.concat(
                        chapterComments.latest(userId, rowsNeeded).stream().map(AuthoredCommentProjection::of),
                        passageComments.latest(userId, rowsNeeded).stream().map(AuthoredCommentProjection::of))
                .sorted(NEWEST_FIRST)
                .skip(request.getOffset())
                .limit(safeSize)
                .toList();

        long total = chapterComments.count(userId) + passageComments.count(userId);
        int totalPages = (int) Math.ceil((double) total / safeSize);

        return new PageResponse<>(responses.describe(slice), request.getPageNumber(), safeSize, total, totalPages);
    }
}
