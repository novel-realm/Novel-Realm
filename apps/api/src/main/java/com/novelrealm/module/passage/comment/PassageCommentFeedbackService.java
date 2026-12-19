package com.novelrealm.module.passage.comment;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.feedback.CommentFeedbackService;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.CommentReactorService;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;

/**
 * The reactions and votes of the readers on a comment of a passage, not on the block it hangs on. Only a comment takes
 * them: a reaction, a quote or a highlight answers as missing. An emoji put, or a vote for, on the comment of someone
 * else tells its author, in the transaction of the gesture. A comment whose author blocked the reader, or was blocked by
 * them, answers as missing.
 */
@Service
class PassageCommentFeedbackService {

    private final PassageAnnotationRepository annotationRepository;
    private final UserDirectoryService userDirectory;
    private final CommentFeedbackService feedback;
    private final CommentReactorService reactors;

    PassageCommentFeedbackService(
            PassageAnnotationRepository annotationRepository,
            UserDirectoryService userDirectory,
            CommentFeedbackService feedback,
            CommentReactorService reactors) {
        this.annotationRepository = annotationRepository;
        this.userDirectory = userDirectory;
        this.feedback = feedback;
        this.reactors = reactors;
    }

    @Transactional
    CommentReactionsResponse react(String email, Long annotationId, String emoji) {
        Long readerId = userDirectory.requireIdByEmail(email);
        PassageAnnotationEntity comment = requireReachableComment(annotationId, readerId);

        return feedback.react(readerId, MessagePostedEvent.passage(comment, comment.getBlockIndex()), emoji);
    }

    @Transactional(readOnly = true)
    List<ReactorResponse> reactors(String email, Long annotationId) {
        requireComment(annotationId);

        return reactors.reactors(SourceKind.PASSAGE_COMMENT, annotationId, userDirectory.requireIdByEmail(email));
    }

    @Transactional
    CommentVotesResponse vote(String email, Long annotationId, int value) {
        Long readerId = userDirectory.requireIdByEmail(email);
        PassageAnnotationEntity comment = requireReachableComment(annotationId, readerId);

        return feedback.vote(readerId, MessagePostedEvent.passage(comment, comment.getBlockIndex()), value);
    }

    private PassageAnnotationEntity requireReachableComment(Long annotationId, Long readerId) {
        // Take the locks in the same order as the comment's author deleting it.
        userDirectory.lockWriter(readerId);
        PassageAnnotationEntity comment = annotationRepository
                .findForInteractionByIdAndKind(annotationId, PassageAnnotationKind.COMMENT)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));

        if (userDirectory.blocked(readerId, comment.getUserId())) {
            throw new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND);
        }

        return comment;
    }

    private PassageAnnotationEntity requireComment(Long annotationId) {
        return annotationRepository.findByIdAndKind(annotationId, PassageAnnotationKind.COMMENT)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));
    }
}
