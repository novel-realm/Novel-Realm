package com.novelrealm.module.discussion.authored;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;

/** The comments a reader wrote under chapters, for the page that gathers everything the reader wrote. */
@Service
public class AuthoredChapterCommentService {

    private final ChapterCommentRepository commentRepository;

    AuthoredChapterCommentService(ChapterCommentRepository commentRepository) {
        this.commentRepository = commentRepository;
    }

    /** The latest {@code limit} comments of the user that are not deleted, the newest first. */
    @Transactional(readOnly = true)
    public List<AuthoredChapterCommentProjection> latest(Long userId, int limit) {
        return commentRepository
                .findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId, PageRequest.of(0, limit))
                .stream()
                .map(AuthoredChapterCommentService::toProjection)
                .toList();
    }

    @Transactional(readOnly = true)
    public long count(Long userId) {
        return commentRepository.countByUserIdAndDeletedAtIsNull(userId);
    }

    private static AuthoredChapterCommentProjection toProjection(ChapterCommentEntity comment) {
        return new AuthoredChapterCommentProjection(
                comment.getId(),
                comment.getBody(),
                comment.getGifUrl(),
                comment.getGifPreviewUrl(),
                comment.isSpoiler(),
                !comment.isRoot(),
                comment.getChapterId(),
                comment.getCreatedAt());
    }
}
