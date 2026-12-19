package com.novelrealm.module.discussion.thread;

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
import com.novelrealm.module.catalog.chapter.ChapterLookupService;
import com.novelrealm.module.discussion.comment.ChapterCommentEntity;
import com.novelrealm.module.discussion.comment.ChapterCommentRepository;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

@Service
class ChapterCommentService {

    private static final Duration MIN_INTERVAL = Duration.ofSeconds(15);

    private final ChapterCommentRepository commentRepository;
    private final ChapterLookupService chapterCatalog;
    private final UserDirectoryService userDirectory;
    private final CommentDiscussionService discussion;
    private final CreationReceiptService receipts;
    private final ApplicationEventPublisher events;

    ChapterCommentService(
            ChapterCommentRepository commentRepository,
            ChapterLookupService chapterCatalog,
            UserDirectoryService userDirectory,
            CommentDiscussionService discussion,
            CreationReceiptService receipts,
            ApplicationEventPublisher events) {
        this.commentRepository = commentRepository;
        this.chapterCatalog = chapterCatalog;
        this.userDirectory = userDirectory;
        this.discussion = discussion;
        this.receipts = receipts;
        this.events = events;
    }

    /**
     * Posts a message, or a reply to a thread, with its mentions and notifications.
     *
     * @throws ApiException when the author posted a message less than 15 seconds ago
     * @throws ApiException when the message has neither text nor GIF, or a GIF from elsewhere
     */
    @Transactional
    ChapterCommentResponse create(String email, Long chapterId, @Nullable String key,
            CreateChapterCommentRequest request) {
        UserCardProjection author = userDirectory.requireCardByEmail(email);
        userDirectory.lockWriter(author.id());
        var submission = new Submission(author.id(), Operation.CHAPTER_COMMENT, key, chapterId, request);

        return receipts.once(submission, () -> publish(author, chapterId, request),
                id -> replay(author, id), ChapterCommentResponse::id);
    }

    private ChapterCommentResponse replay(UserCardProjection author, long id) {
        var comment = commentRepository.findById(id)
                .filter(row -> row.getUserId().equals(author.id()) && !row.isDeleted())
                .orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));

        return ChapterCommentResponseService.posted(comment, author,
                discussion.mentionsOf(SourceKind.CHAPTER_COMMENT, id, author.id()));
    }

    private ChapterCommentResponse publish(UserCardProjection author, Long chapterId, CreateChapterCommentRequest request) {
        chapterCatalog.requireChapter(chapterId);
        requireNotFlooding(author.id());
        ChapterCommentEntity repliedTo = replyTargetOf(request.parentId(), chapterId, author.id());
        ChapterCommentEntity saved = commentRepository.save(compose(author.id(), chapterId, repliedTo, request));

        List<MentionResponse> mentions = discussion.announce(
                MessagePostedEvent.chapter(saved), repliedTo, request.mentionedUserIds());

        events.publishEvent(new DiscussionChangedEvent(chapterId, SourceKind.CHAPTER_COMMENT, null));

        return ChapterCommentResponseService.posted(saved, author, mentions);
    }

    private ChapterCommentEntity compose(
            Long authorId, Long chapterId, @Nullable ChapterCommentEntity repliedTo,
            CreateChapterCommentRequest request) {
        String body = Objects.requireNonNullElse(request.body(), "").strip();
        Optional<GifAttachment> gif = GifAttachment.attached(request.gifUrl(), request.gifPreviewUrl())
                .map(attached -> attached.describedAs(request.gifId(), request.gifWidth(), request.gifHeight()));

        if (body.isEmpty() && gif.isEmpty()) {
            throw new ApiException(DiscussionErrorKind.MESSAGE_EMPTY);
        }

        ChapterCommentEntity comment = new ChapterCommentEntity(chapterId, authorId, threadRootOf(repliedTo), body);
        gif.ifPresent(comment::attachGif);

        return comment;
    }

    /**
     * The message a reply answers, as the client names it. A target under another chapter answers as missing, since the
     * reply would not show where it was written; so does a target in a thread whose root or answered message was
     * written by a member with a block between them and the author.
     */
    private @Nullable ChapterCommentEntity replyTargetOf(@Nullable Long parentId, Long chapterId, Long authorId) {
        if (parentId == null) {
            return null;
        }

        return commentRepository.findForInteractionById(parentId)
                .filter(candidate -> !candidate.isDeleted())
                .filter(candidate -> candidate.getChapterId().equals(chapterId))
                .filter(candidate -> !userDirectory.blocked(authorId, candidate.getUserId()))
                .filter(candidate -> candidate.isRoot()
                        || !userDirectory.blocked(authorId, candidate.getThreadRoot().getUserId()))
                .orElseThrow(() -> new ApiException(DiscussionErrorKind.COMMENT_NOT_FOUND));
    }

    /**
     * The root of the thread a reply joins: the target when it opens a thread, its root otherwise, so that threads stay
     * one level deep whatever the client sends.
     */
    private static @Nullable ChapterCommentEntity threadRootOf(@Nullable ChapterCommentEntity repliedTo) {
        return repliedTo == null ? null : repliedTo.getThreadRoot();
    }

    /** The database rather than a counter in memory: the limit survives a restart and holds across instances. */
    private void requireNotFlooding(Long authorId) {
        if (commentRepository.existsByUserIdAndCreatedAtAfter(authorId, Instant.now().minus(MIN_INTERVAL))) {
            throw new ApiException(DiscussionErrorKind.COMMENT_RATE_LIMITED, Map.of("seconds", MIN_INTERVAL.toSeconds()));
        }
    }
}
