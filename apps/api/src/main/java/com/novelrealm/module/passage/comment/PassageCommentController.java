package com.novelrealm.module.passage.comment;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.ReactToCommentRequest;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.discussion.vote.VoteOnCommentRequest;
import com.novelrealm.module.passage.annotation.AnchorRequest;

/**
 * The threads hooked to the passages. An older app names a block by its index in the current version of the chapter,
 * the one it displays; moving the stored anchors onto it is the service's business. An app that hashes its blocks names
 * the passage of a thread as it is stored: the index it was written at, its hash, {@code hash}, and those of its
 * neighbours, {@code prev} and {@code next}.
 */
@RestController
@RequestMapping("/api")
class PassageCommentController {

    private final PassageThreadService threadService;
    private final PassageCommentService commentService;
    private final OwnPassageCommentService edits;
    private final PassageCommentFeedbackService feedbackService;

    PassageCommentController(
            PassageThreadService threadService,
            PassageCommentService commentService,
            OwnPassageCommentService edits,
            PassageCommentFeedbackService feedbackService) {
        this.threadService = threadService;
        this.commentService = commentService;
        this.edits = edits;
        this.feedbackService = feedbackService;
    }

    @GetMapping("/chapters/{chapterId}/passages/{block}/comments")
    ResponseEntity<List<PassageCommentResponse>> thread(
            @PathVariable Long chapterId,
            @PathVariable("block") int blockIndex,
            @RequestParam(name = "hash", required = false) @Nullable String textHash,
            @RequestParam(name = "prev", required = false) @Nullable String prevHash,
            @RequestParam(name = "next", required = false) @Nullable String nextHash,
            Authentication authentication) {
        AnchorRequest passage = new AnchorRequest(blockIndex, textHash, prevHash, nextHash);

        return ResponseEntity.ok(threadService.thread(authentication.getName(), chapterId, passage));
    }

    @PostMapping("/chapters/{chapterId}/passages/comments")
    @ResponseStatus(HttpStatus.CREATED)
    PassageCommentResponse comment(
            @PathVariable Long chapterId,
            @RequestHeader(value = "Idempotency-Key", required = false) @Nullable String key,
            @Valid @RequestBody CreatePassageCommentRequest request,
            Authentication authentication) {
        return commentService.comment(authentication.getName(), chapterId, key, request);
    }

    @PatchMapping("/passages/comments/{annotationId}")
    PassageCommentResponse updatePassageComment(@PathVariable long annotationId,
            @Valid @RequestBody UpdatePassageCommentRequest request, Authentication authentication) {
        return edits.update(authentication.getName(), annotationId, request);
    }

    /** An emoji on a comment of a passage, not on the block: several per reader, from the full keyboard. */
    @PutMapping("/passages/comments/{annotationId}/reactions")
    ResponseEntity<CommentReactionsResponse> reactToComment(
            @PathVariable Long annotationId,
            @Valid @RequestBody ReactToCommentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(feedbackService.react(authentication.getName(), annotationId, request));
    }

    /** Who put which emoji on a comment of a passage, newest first. */
    @GetMapping("/passages/comments/{annotationId}/reactions")
    ResponseEntity<List<ReactorResponse>> commentReactors(
            @PathVariable Long annotationId, Authentication authentication) {
        return ResponseEntity.ok(feedbackService.reactors(authentication.getName(), annotationId));
    }

    @PutMapping("/passages/comments/{annotationId}/vote")
    ResponseEntity<CommentVotesResponse> voteOnComment(
            @PathVariable Long annotationId,
            @Valid @RequestBody VoteOnCommentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(feedbackService.vote(authentication.getName(), annotationId, request));
    }

    @DeleteMapping("/passages/annotations/{annotationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long annotationId, Authentication authentication) {
        commentService.delete(authentication.getName(), annotationId);
    }
}
