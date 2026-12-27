package com.novelrealm.module.passage.comment;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.HiddenMembersProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.passage.annotation.AnchorRequest;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

/** The thread of a passage, loaded only when a reader opens it: most blocks with activity are never unfolded. */
@Service
class PassageThreadService {

    private final PassageAnnotationRepository annotationRepository;
    private final UserDirectoryService userDirectory;
    private final CommunityReportService reports;
    private final PassageCommentResponseService responses;

    PassageThreadService(
            PassageAnnotationRepository annotationRepository,
            UserDirectoryService userDirectory,
            CommunityReportService reports,
            PassageCommentResponseService responses) {
        this.annotationRepository = annotationRepository;
        this.userDirectory = userDirectory;
        this.reports = reports;
        this.responses = responses;
    }

    /**
     * The thread of the block the reader displays. The comments, reactions and votes of the members hidden from the
     * reader are left out, and so are the comments the reader reported.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<PassageCommentResponse> thread(String email, Long chapterId, AnchorRequest passage) {
        Long readerId = userDirectory.requireIdByEmail(email);
        HiddenMembersProjection hidden = userDirectory.hiddenFrom(readerId);

        return responses.threads(commentsOf(chapterId, passage, readerId), readerId, hidden);
    }

    /**
     * The comments of a passage, oldest first. The app names the passage as stored: the index it was written at, its
     * hash and its neighbours, a neighbour it leaves out being one the block does not have, at an end of the chapter. It
     * gets the comments written there with that hash and those neighbours, which tells apart identical blocks, even a
     * run of identical lines whose neighbours are identical too. A comment that knows no neighbour, written before the
     * anchors kept them, needs the index alone.
     *
     * @throws com.novelrealm.platform.web.ApiException when the app sent no hash of the block
     */
    @Transactional(readOnly = true)
    List<PassageAnnotationEntity> commentsOf(Long chapterId, AnchorRequest passage, Long readerId) {
        Anchor named = passage.anchorIn(chapterId);

        return annotationRepository.findThread(chapterId, named.textHash(),
                        userDirectory.hiddenFrom(readerId).asParameter(),
                        reports.reportedBy(readerId, Target.PASSAGE_COMMENT)).stream()
                .filter(comment -> comment.getBlockIndex() == named.blockIndex())
                .filter(comment -> neighboursMatch(comment.anchor(), named))
                .toList();
    }

    PassageAnnotationEntity forEdit(String email, long id) {
        Long author = userDirectory.requireIdByEmail(email);
        userDirectory.lockWriter(author);

        return annotationRepository.findByIdAndUserId(id, author)
                .filter(PassageAnnotationEntity::isEditableComment)
                .orElseThrow(() -> new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));
    }

    PassageCommentResponse edited(PassageAnnotationEntity comment) {
        Long author = comment.getUserId();
        var hidden = userDirectory.hiddenFrom(author);
        var replies = comment.isRoot() ? annotationRepository.findThread(comment.getChapterId(), comment.getTextHash(),
                        hidden.asParameter(), reports.reportedBy(author, Target.PASSAGE_COMMENT)).stream()
                .filter(row -> !row.isRoot() && row.getThreadRoot().getId().equals(comment.getId())).toList()
                : List.<PassageAnnotationEntity>of();

        return responses.edited(comment, replies, hidden);
    }

    private static boolean neighboursMatch(Anchor stored, Anchor named) {
        boolean writtenBefore = stored.prevHash() == null && stored.nextHash() == null;

        return writtenBefore || (Objects.equals(stored.prevHash(), named.prevHash())
                && Objects.equals(stored.nextHash(), named.nextHash()));
    }
}
