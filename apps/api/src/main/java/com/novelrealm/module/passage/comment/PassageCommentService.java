package com.novelrealm.module.passage.comment;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.discussion.message.MessageDeletedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.passage.annotation.PassageAnchorService;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity.Anchor;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;
import com.novelrealm.module.passage.annotation.PassageAnnotationKind;
import com.novelrealm.module.passage.annotation.PassageAnnotationRepository;
import com.novelrealm.module.passage.annotation.PassageErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/**
 * Posting and deleting the comments hooked to a passage. Each reply belongs to the root, even after its removal.
 */
@Service
class PassageCommentService {

    /** Shorter than under a chapter: a reader reacts to two lines in a row, the limit only stops a burst. */
    private static final Duration MIN_INTERVAL = Duration.ofSeconds(8);

    private final PassageAnnotationRepository annotationRepository;
    private final PassageAnchorService anchorService;
    private final UserDirectoryService userDirectory;
    private final CommentDiscussionService discussion;
    private final CreationReceiptService receipts;
    private final ApplicationEventPublisher events;

    PassageCommentService(
            PassageAnnotationRepository annotationRepository,
            PassageAnchorService anchorService,
            UserDirectoryService userDirectory,
            CommentDiscussionService discussion,
            CreationReceiptService receipts,
            ApplicationEventPublisher events) {
        this.annotationRepository = annotationRepository;
        this.anchorService = anchorService;
        this.userDirectory = userDirectory;
        this.discussion = discussion;
        this.receipts = receipts;
        this.events = events;
    }

    /**
     * Posts the comment on the block the reader displays, or in the thread of the comment it answers. The anchor and the
     * excerpt are the ones the app wrote on the text the member reads; a reply keeps the excerpt of its thread.
     *
     * @throws ApiException when the app sent no hash of the block
     */
    @Transactional
    PassageCommentResponse comment(String email, Long chapterId, @Nullable String key,
            CreatePassageCommentRequest request) {
        UserCardProjection author = userDirectory.requireCardByEmail(email);
        userDirectory.lockWriter(author.id());
        var submission = new Submission(author.id(), Operation.PASSAGE_COMMENT, key, chapterId, request);

        return receipts.once(submission, () -> publish(author, chapterId, request),
                id -> replay(author, id), PassageCommentResponse::id);
    }

    private PassageCommentResponse replay(UserCardProjection author, long id) {
        var comment = annotationRepository.findById(id)
                .filter(row -> row.getUserId().equals(author.id()) && !row.isDeleted())
                .orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));

        return PassageCommentResponseService.posted(comment, author,
                discussion.mentionsOf(SourceKind.PASSAGE_COMMENT, id, author.id()));
    }

    private PassageCommentResponse publish(UserCardProjection author, Long chapterId, CreatePassageCommentRequest request) {
        Anchor displayed = anchorService.requireAnchor(chapterId, request.anchor());
        Optional<PassageAnnotationEntity> repliedTo = findReplyTarget(chapterId, request.parentId(), author.id());
        Optional<PassageAnnotationEntity> thread = repliedTo.map(PassageAnnotationEntity::getThreadRoot);
        PassageAnnotationEntity comment = compose(author.id(), thread, displayed, request);
        @Nullable String threadExcerpt = thread.map(PassageAnnotationEntity::getExcerpt).orElse(null);

        comment.keepExcerpt(threadExcerpt != null ? threadExcerpt : PassageAnchorService.excerptOf(request.excerpt()));

        PassageAnnotationEntity saved = annotationRepository.save(comment);

        List<MentionResponse> mentions = discussion.announce(
                MessagePostedEvent.passage(saved, displayed.blockIndex()), repliedTo.orElse(null),
                request.mentionedUserIds());

        events.publishEvent(new DiscussionChangedEvent(chapterId, SourceKind.PASSAGE_COMMENT, displayed.blockIndex()));

        return PassageCommentResponseService.posted(saved, author, mentions);
    }

    /** Deletes a comment or a block reaction of the reader; a comment is never edited, being short. */
    @Transactional
    void delete(String email, Long annotationId) {
        Long userId = userDirectory.requireIdByEmail(email);
        userDirectory.lockWriter(userId);
        PassageAnnotationEntity annotation = annotationRepository.findByIdAndUserId(annotationId, userId)
                .filter(found -> !found.isDeleted() && isDeletedByItsAuthor(found.getKind()))
                .orElseThrow(() -> new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));

        if (annotation.getKind() == PassageAnnotationKind.REACTION) {
            annotationRepository.delete(annotation);

            return;
        }

        // Take the row lock before clearing feedback so an earlier vote cannot arrive after cleanup.
        annotation.softDelete();
        annotationRepository.flush();
        discussion.forget(SourceKind.PASSAGE_COMMENT, List.of(annotationId));

        events.publishEvent(new MessageDeletedEvent(SourceKind.PASSAGE_COMMENT, annotationId));
        events.publishEvent(new DiscussionChangedEvent(
                annotation.getChapterId(), SourceKind.PASSAGE_COMMENT, annotation.getBlockIndex()));
    }

    /**
     * The comment a reply answers, as the client names it: a comment of the same chapter, in a thread whose root and
     * answered comment were not written by a member with a block between them and the author.
     */
    private Optional<PassageAnnotationEntity> findReplyTarget(Long chapterId, @Nullable Long parentId, Long authorId) {
        if (parentId == null) {
            return Optional.empty();
        }

        PassageAnnotationEntity parent = annotationRepository
                .findForInteractionByIdAndKind(parentId, PassageAnnotationKind.COMMENT)
                .filter(candidate -> !candidate.isDeleted())
                .filter(candidate -> candidate.getChapterId().equals(chapterId))
                .filter(candidate -> !userDirectory.blocked(authorId, candidate.getUserId()))
                .filter(candidate -> candidate.isRoot()
                        || !userDirectory.blocked(authorId, candidate.getThreadRoot().getUserId()))
                .orElseThrow(() -> new ApiException(PassageErrorKind.ANNOTATION_NOT_FOUND));
        return Optional.of(parent);
    }

    private PassageAnnotationEntity compose(
            Long authorId, Optional<PassageAnnotationEntity> thread, Anchor displayed,
            CreatePassageCommentRequest request) {
        String body = Objects.requireNonNullElse(request.body(), "").strip();
        Optional<GifAttachment> gif = GifAttachment.attached(request.gifUrl(), request.gifPreviewUrl())
                .map(attached -> attached.describedAs(request.gifId(), request.gifWidth(), request.gifHeight()));
        requireReadable(body, gif.isPresent());
        requireNotFlooding(authorId);

        // A reply takes the anchor of its thread: it belongs to the same passage and comes back in the same query.
        Anchor anchor = thread.map(PassageAnnotationEntity::anchor).orElse(displayed);
        PassageAnnotationEntity comment = PassageAnnotationEntity.comment(authorId, anchor, thread.orElse(null), body);

        if (request.isSpoiler()) {
            comment.markSpoiler(true);
        }

        gif.ifPresent(comment::attachGif);

        return comment;
    }

    private static void requireReadable(String body, boolean withGif) {
        if (body.isEmpty() && !withGif) {
            throw new ApiException(DiscussionErrorKind.MESSAGE_EMPTY);
        }

        if (body.length() > PassageAnnotationEntity.MAX_BODY_LENGTH) {
            throw new ApiException(DiscussionErrorKind.MESSAGE_TOO_LONG, Map.of("max", PassageAnnotationEntity.MAX_BODY_LENGTH));
        }
    }

    private void requireNotFlooding(Long authorId) {
        Instant since = Instant.now().minus(MIN_INTERVAL);

        if (annotationRepository.existsByUserIdAndKindAndCreatedAtAfter(
                authorId, PassageAnnotationKind.COMMENT, since)) {
            throw new ApiException(DiscussionErrorKind.COMMENT_RATE_LIMITED, Map.of("seconds", MIN_INTERVAL.toSeconds()));
        }
    }

    private static boolean isDeletedByItsAuthor(PassageAnnotationKind kind) {
        return switch (kind) {
            case COMMENT, REACTION -> true;
            case HIGHLIGHT, QUOTE -> false;
        };
    }
}
