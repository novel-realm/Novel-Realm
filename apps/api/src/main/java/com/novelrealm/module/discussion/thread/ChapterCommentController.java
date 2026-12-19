package com.novelrealm.module.discussion.thread;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.comment.ChapterCommentPageResponse;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;

/**
 * The messages under the chapters. The author is always the signed-in user: no user id travels in a path, so nobody
 * writes or deletes in the name of another. A message reads under its chapter but changes by its own id.
 */
@RestController
@RequestMapping("/api")
class ChapterCommentController {

    private final ChapterThreadService threadService;
    private final ChapterCommentCountService countService;
    private final ChapterCommentService commentService;
    private final OwnChapterCommentService ownCommentService;

    ChapterCommentController(
            ChapterThreadService threadService,
            ChapterCommentCountService countService,
            ChapterCommentService commentService,
            OwnChapterCommentService ownCommentService) {
        this.threadService = threadService;
        this.countService = countService;
        this.commentService = commentService;
        this.ownCommentService = ownCommentService;
    }

    /** The threads, replies included, and on the first page the total of the chapter; the reader may be anonymous. */
    @GetMapping("/chapters/{chapterId}/comments")
    ResponseEntity<ChapterCommentPageResponse> list(
            @PathVariable Long chapterId, @ModelAttribute ThreadPageRequest request, Authentication authentication) {
        String email = authentication == null ? null : authentication.getName();

        return ResponseEntity.ok(threadService.listThreads(email, chapterId, request));
    }

    /** The reader may be anonymous, as for the threads. */
    @GetMapping("/chapters/{chapterId}/comments/count")
    ResponseEntity<CommentCountResponse> count(@PathVariable Long chapterId, Authentication authentication) {
        String email = authentication == null ? null : authentication.getName();

        return ResponseEntity.ok(new CommentCountResponse(countService.count(email, chapterId)));
    }

    @GetMapping("/novels/{novelId}/comment-counts")
    ResponseEntity<Map<Long, Long>> countsByNovel(@PathVariable Long novelId, Authentication authentication) {
        String email = authentication == null ? null : authentication.getName();

        return ResponseEntity.ok(countService.countsByNovel(email, novelId));
    }

    @PostMapping("/chapters/{chapterId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    ChapterCommentResponse create(
            @PathVariable Long chapterId,
            @RequestHeader(value = "Idempotency-Key", required = false) @Nullable String key,
            @Valid @RequestBody CreateChapterCommentRequest request,
            Authentication authentication) {
        return commentService.create(authentication.getName(), chapterId, key, request);
    }

    @PatchMapping("/comments/{commentId}")
    ResponseEntity<ChapterCommentResponse> update(
            @PathVariable Long commentId,
            @Valid @RequestBody UpdateChapterCommentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ownCommentService.update(authentication.getName(), commentId, request));
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long commentId, Authentication authentication) {
        ownCommentService.delete(authentication.getName(), commentId);
    }
}
