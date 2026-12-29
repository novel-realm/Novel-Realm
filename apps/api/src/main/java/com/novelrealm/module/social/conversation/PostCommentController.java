package com.novelrealm.module.social.conversation;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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

import com.novelrealm.module.discussion.comment.ChapterCommentPageResponse;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.module.discussion.reaction.CommentReactionsResponse;
import com.novelrealm.module.discussion.reaction.ReactToCommentRequest;
import com.novelrealm.module.discussion.reaction.ReactorResponse;
import com.novelrealm.module.discussion.thread.CreateChapterCommentRequest;
import com.novelrealm.module.discussion.thread.ThreadPageRequest;
import com.novelrealm.module.discussion.thread.UpdateChapterCommentRequest;
import com.novelrealm.module.discussion.vote.CommentVotesResponse;
import com.novelrealm.module.discussion.vote.VoteOnCommentRequest;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;

@RestController
@RequestMapping("/api/social")
class PostCommentController {

    private final HttpServletRequest request;
    private final PostThreadService threads;
    private final PostCommentService comments;
    private final PostCommentFeedbackService feedback;
    private final PostMentionService mentions;

    PostCommentController(HttpServletRequest request, PostThreadService threads, PostCommentService comments,
            PostCommentFeedbackService feedback, PostMentionService mentions) {
        this.request = request;
        this.threads = threads;
        this.comments = comments;
        this.feedback = feedback;
        this.mentions = mentions;
    }

    @GetMapping("/posts/{id}/comments")
    ChapterCommentPageResponse list(@PathVariable long id, @ModelAttribute ThreadPageRequest page,
            @RequestParam(defaultValue = "false") boolean reveal) {
        return threads.list(reader(reveal), id, page);
    }

    @GetMapping("/comments/{id}")
    PostCommentLocationResponse locate(@PathVariable long id, @RequestParam(required = false) @Nullable String sort,
            @RequestParam(required = false) @Nullable Integer size, @RequestParam(defaultValue = "false") boolean reveal) {
        return threads.locate(reader(reveal), id, new ThreadPageRequest(sort, 0, size));
    }

    @PostMapping("/posts/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    ChapterCommentResponse create(@PathVariable long id, @Valid @RequestBody CreateChapterCommentRequest comment,
            @RequestHeader(value = "Idempotency-Key", required = false) @Nullable String key,
            @RequestParam(defaultValue = "false") boolean reveal) {
        return comments.create(reader(reveal), id, key, comment);
    }

    @PatchMapping("/comments/{id}")
    ChapterCommentResponse update(@PathVariable long id, @Valid @RequestBody UpdateChapterCommentRequest comment,
            @RequestParam(defaultValue = "false") boolean reveal) {
        return comments.update(reader(reveal), id, comment);
    }

    @DeleteMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id) {
        comments.delete(request.getUserPrincipal().getName(), null, id);
    }

    /** Kept for the app up to 1.15: a later one puts only a heart on these comments, which is a {@link #vote}. */
    @PutMapping("/comments/{id}/reactions")
    CommentReactionsResponse react(@PathVariable long id, @Valid @RequestBody ReactToCommentRequest reaction,
            @RequestParam(defaultValue = "false") boolean reveal) {
        return feedback.react(reader(reveal), id, reaction);
    }

    /** Kept for the app up to 1.15, as {@link #react} is. */
    @GetMapping("/comments/{id}/reactions")
    List<ReactorResponse> reactors(@PathVariable long id, @RequestParam(defaultValue = "false") boolean reveal) {
        return feedback.reactors(reader(reveal), id);
    }

    @PutMapping("/comments/{id}/vote")
    CommentVotesResponse vote(@PathVariable long id, @Valid @RequestBody VoteOnCommentRequest vote,
            @RequestParam(defaultValue = "false") boolean reveal) {
        return feedback.vote(reader(reveal), id, vote);
    }

    @GetMapping("/posts/{id}/mention-suggestions")
    List<MentionSuggestionResponse> suggest(@PathVariable long id, @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) @Nullable Long replyTo, @RequestParam(defaultValue = "false") boolean reveal) {
        return mentions.suggest(reader(reveal), id, query, replyTo);
    }

    private Reader reader(boolean reveal) {
        return new Reader(request.getUserPrincipal().getName(), reveal);
    }
}
