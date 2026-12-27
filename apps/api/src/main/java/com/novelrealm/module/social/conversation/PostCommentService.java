package com.novelrealm.module.social.conversation;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.feedback.CommentDiscussionService;
import com.novelrealm.module.discussion.message.CommentContentRequest;
import com.novelrealm.module.discussion.message.DiscussionErrorKind;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.thread.CreateChapterCommentRequest;
import com.novelrealm.module.discussion.thread.UpdateChapterCommentRequest;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Place;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

@Service
@Transactional
class PostCommentService {

    private final JdbcClient jdbc;
    private final PostCommentAccessService access;
    private final PostThreadService threads;
    private final CommunityPolicyService policy;
    private final CreationReceiptService receipts;
    private final CommentDiscussionService discussion;
    private final CommunityReportService reports;
    private final ApplicationEventPublisher events;

    PostCommentService(JdbcClient jdbc, PostCommentAccessService access, PostThreadService threads,
            CommunityPolicyService policy, CreationReceiptService receipts, CommentDiscussionService discussion,
            CommunityReportService reports, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.access = access;
        this.threads = threads;
        this.policy = policy;
        this.receipts = receipts;
        this.discussion = discussion;
        this.reports = reports;
        this.events = events;
    }

    ChapterCommentResponse create(Reader reader, long post, @Nullable String key, CreateChapterCommentRequest request) {
        var place = access.open(reader, post, true);

        // A phone may have upgraded between an accepted flat reply and its retry on the threaded endpoint.
        if (key != null && receipts.recorded(place.viewer(), Operation.POST_REPLY, key)) {
            String body = request.body();

            if (body == null || !request.equals(plainComment(body))) {
                throw new ApiException(ErrorKind.Platform.REQUEST_CONFLICT);
            }

            return submit(place, new Submission(place.viewer(), Operation.POST_REPLY, key, post, new SocialReplyRequest(body)), request);
        }

        var submission = new Submission(place.viewer(), Operation.POST_COMMENT, key, post, request);

        return submit(place, submission, request);
    }

    /** An offline retry from an installed app must still match its original body-only receipt. */
    ChapterCommentResponse reply(Reader reader, long post, @Nullable String key, SocialReplyRequest request) {
        var place = access.open(reader, post, true);
        var comment = plainComment(request.body());

        // The upgraded phone's retry can acquire the writer lock before the original request.
        var submission = key != null && receipts.recorded(place.viewer(), Operation.POST_COMMENT, key)
                ? new Submission(place.viewer(), Operation.POST_COMMENT, key, post, comment)
                : new Submission(place.viewer(), Operation.POST_REPLY, key, post, request);

        return submit(place, submission, comment);
    }

    private static CreateChapterCommentRequest plainComment(String body) {
        return new CreateChapterCommentRequest(body, null, null, null, null, null, null, null, null);
    }

    private ChapterCommentResponse submit(Place place, Submission submission, CreateChapterCommentRequest request) {
        long id = receipts.once(submission, () -> publish(place, request), previous -> previous, Long::longValue);

        return threads.written(place, id, false);
    }

    private long publish(Place place, CreateChapterCommentRequest request) {
        policy.record(place.viewer(), CommunityPolicyService.Action.COMMENT);
        var content = request.content();
        var recipients = new ArrayList<>(List.of(place.owner()));
        Long root = request.parentId() == null ? null : target(place, request.parentId(), recipients);
        var gif = content.gif().orElse(null);
        long id = jdbc.sql("""
                INSERT INTO social_reply(post_id, author_id, body, legacy_private, parent_id, is_spoiler,
                    gif_url, gif_preview_url, gif_id, gif_width, gif_height)
                VALUES (?, ?, ?, false, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """).params(place.post(), place.viewer(), content.body()).param(root).param(Boolean.TRUE.equals(request.spoiler()))
                .param(gif == null ? null : gif.url()).param(gif == null ? null : gif.previewUrl())
                .param(gif == null ? null : gif.providerId()).param(gif == null ? null : gif.width())
                .param(gif == null ? null : gif.height()).query(Long.class).single();

        var message = MessagePostedEvent.post(id, place.viewer(), place.post(), content.body());
        var announced = discussion.announceTo(message, recipients, request.mentionedUserIds());
        events.publishEvent(new PostActivityEvent.Published(place.post(), id, announced.recipients()));

        return id;
    }

    private long target(Place place, long id, List<Long> recipients) {
        var target = access.visit(place, id, true);
        recipients.add(target.authorId());

        var root = jdbc.sql("""
                SELECT root.id, root.author_id, root.deleted_at IS NULL AS live
                FROM social_reply r JOIN social_reply root ON root.id = r.parent_id
                WHERE r.id = ? FOR SHARE OF root
                """).param(id).query(Root.class).optional();

        if (root.isEmpty()) {
            return id;
        }

        if (root.get().live()) {
            recipients.add(root.get().authorId());
        }

        return root.get().id();
    }

    ChapterCommentResponse update(Reader reader, long id, UpdateChapterCommentRequest request) {
        var place = access.open(reader, access.postOf(id), true);
        var current = access.visit(place, id, true);

        if (current.authorId() != place.viewer()) {
            throw new ApiException(DiscussionErrorKind.COMMENT_NOT_OWNED);
        }

        policy.requireNotSuspended(place.viewer());
        String text = CommentContentRequest.text(request.body(), () ->
                jdbc.sql("SELECT gif_url IS NOT NULL FROM social_reply WHERE id = ?").param(id).query(Boolean.class).single());
        var edited = MessagePostedEvent.post(id, place.viewer(), place.post(), text);
        boolean mentioned = discussion.reviseMentions(edited, request.mentionedUserIds());
        int changed = jdbc.sql("""
                UPDATE social_reply SET body = :text, is_spoiler = coalesce(:mark, is_spoiler), edited_at = clock_timestamp()
                WHERE id = :id AND deleted_at IS NULL AND
                    (body <> :text OR is_spoiler <> coalesce(:mark, is_spoiler) OR :mentioned)
                """).param("text", text).param("mark", request.spoiler()).param("id", id).param("mentioned", mentioned).update();

        if (changed > 0) {
            policy.record(place.viewer(), CommunityPolicyService.Action.COMMENT);
            events.publishEvent(new PostActivityEvent.ReplyVisibilityChanged(id));
        }

        return threads.written(place, id, true);
    }

    void delete(String email, @Nullable Long post, long id) {
        var place = access.lockForRemoval(email, post == null ? access.postOf(id) : post);
        long author = jdbc.sql("""
                SELECT r.author_id FROM social_reply r WHERE r.id = :id AND r.post_id = :post AND r.deleted_at IS NULL
                  AND (:admin OR r.author_id = :viewer OR (:owner = :viewer AND social_reply_visible(:viewer, r)))
                FOR UPDATE OF r
                """).param("id", id).param("post", place.post()).param("viewer", place.viewer()).param("admin", place.admin())
                .param("owner", place.owner()).query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);

        if (author != place.viewer()) {
            policy.requireNotSuspended(place.viewer());

            if (place.admin()) {
                reports.settle(Target.REPLY, id);
            }
        }

        events.publishEvent(new PostActivityEvent.ReplyWithdrawn(null, id));
        discussion.forget(SourceKind.POST_COMMENT, List.of(id));
        jdbc.sql("""
                UPDATE social_reply SET body = '', gif_url = NULL, gif_preview_url = NULL, gif_id = NULL, gif_width = NULL,
                    gif_height = NULL, hidden_at = NULL, deleted_at = clock_timestamp() WHERE id = ?
                """).param(id).update();
        removeEmptyPost(place.post());
    }

    private void removeEmptyPost(long post) {
        boolean empty = jdbc.sql("""
                SELECT EXISTS (SELECT FROM social_post WHERE id = ? AND deleted_at IS NOT NULL
                    AND NOT EXISTS (SELECT FROM social_reply WHERE post_id = social_post.id AND deleted_at IS NULL))
                """).param(post).query(Boolean.class).single();

        if (empty) {
            jdbc.sql("DELETE FROM social_reply WHERE post_id = ?").param(post).update();
            jdbc.sql("DELETE FROM social_post WHERE id = ?").param(post).update();
        }
    }

    private record Root(long id, long authorId, boolean live) {}
}
