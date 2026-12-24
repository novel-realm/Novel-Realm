package com.novelrealm.module.social.conversation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.CreationReceiptService;
import com.novelrealm.module.account.directory.CreationReceiptService.Operation;
import com.novelrealm.module.account.directory.CreationReceiptService.Submission;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.module.social.feed.SocialPostResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.SocialActorResponse;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.CursorPageResponse;
import com.novelrealm.platform.web.ErrorKind;

@Service
@Transactional
class PostConversationService {

    private static final String REPLY = """
            SELECT r.id, r.author_id, u.pseudo, u.avatar_url, u.deleted_at IS NOT NULL AS author_deleted,
                r.body, r.published_at, u.id = :viewer AS mine,
                (:admin OR u.id = :viewer OR p.author_id = :viewer) AS removable
            FROM social_reply r JOIN users u ON u.id = r.author_id JOIN social_post p ON p.id = r.post_id
            """;

    /** The signed-in member, and whether the allow-list of the administrators names them. */
    record Reader(String email, boolean admin) {}

    private final CommunityPolicyService policy;
    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final SocialFeedService feed;
    private final CreationReceiptService receipts;
    private final CommunityReportService reports;

    PostConversationService(
            CommunityPolicyService policy,
            CommunityReportService reports,
            JdbcClient jdbc, SocialAccessService access, SocialFeedService feed,
            CreationReceiptService receipts,
            ApplicationEventPublisher events) {
        this.policy = policy;
        this.events = events;
        this.jdbc = jdbc;
        this.access = access;
        this.feed = feed;
        this.receipts = receipts;
        this.reports = reports;
    }

    /** The replies the viewer can read, newest first, less those they reported, as a reported post leaves their Fil. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    CursorPageResponse<SocialReplyResponse> replies(Reader reader, long post, boolean reveal, @Nullable String cursor, int limit) {
        long viewer = access.viewer(reader.email());
        requireOpen(feed.post(viewer, post, reveal));

        var rows = jdbc.sql(REPLY + """
                WHERE r.post_id = :post AND social_reply_visible(:viewer, r) AND r.id < :before
                ORDER BY r.id DESC LIMIT :limit
                """).param("viewer", viewer).param("admin", reader.admin()).param("post", post)
                .param("before", CursorPageResponse.before(cursor))
                .param("limit", CursorPageResponse.limit(limit) + 1).query(PostConversationService::read).list();

        return CursorPageResponse.from(rows, limit, Function.identity(), row -> Long.toString(row.id()));
    }

    SocialReplyResponse reply(Reader reader, long post, boolean reveal, @Nullable String key, SocialReplyRequest request) {
        long viewer = access.viewer(reader.email());
        long author = lockPost(viewer, post);
        requireOpen(feed.post(viewer, post, reveal));
        var submission = new Submission(viewer, Operation.POST_REPLY, key, post, request);

        return receipts.once(submission, () -> publish(reader, viewer, post, author, request),
                id -> ownReply(reader, viewer, id), SocialReplyResponse::id);
    }

    private SocialReplyResponse publish(Reader reader, long viewer, long post, long author, SocialReplyRequest request) {
        policy.record(viewer, CommunityPolicyService.Action.COMMENT);
        long reply = jdbc.sql("""
                INSERT INTO social_reply(post_id, author_id, body, legacy_private) VALUES (?, ?, ?, false) RETURNING id
                """).params(post, viewer, request.body().strip()).query(Long.class).single();

        events.publishEvent(new PostActivityEvent(author, viewer, post, reply));

        return ownReply(reader, viewer, reply);
    }

    private SocialReplyResponse ownReply(Reader reader, long viewer, long reply) {
        return jdbc.sql(REPLY + " WHERE r.id = :id AND r.author_id = :viewer")
                .param("viewer", viewer).param("admin", reader.admin())
                .param("id", reply).query(PostConversationService::read).optional()
                .orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));
    }

    /**
     * Removes the reply for its author, for the author of the post when they can read the reply, and for an
     * administrator, who settles its reports by removing someone else's. A suspended member removes their own alone.
     */
    void removeReply(Reader reader, long post, long reply) {
        long viewer = access.viewer(reader.email());
        long postAuthor = lockPost(viewer, post);
        long author = jdbc.sql("""
                SELECT r.author_id FROM social_reply r JOIN social_post p ON p.id = r.post_id
                WHERE r.id = :reply AND r.post_id = :post
                  AND (:admin OR r.author_id = :viewer OR (p.author_id = :viewer AND social_reply_visible(:viewer, r)))
                FOR UPDATE OF r
                """).param("reply", reply).param("post", post).param("viewer", viewer).param("admin", reader.admin())
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);

        if (author != viewer) {
            policy.requireNotSuspended(viewer);
        }

        if (reader.admin() && author != viewer) {
            reports.settle(Target.REPLY, reply);
        }

        events.publishEvent(new PostActivityEvent.ReplyWithdrawn(postAuthor, reply));
        jdbc.sql("DELETE FROM social_reply WHERE id = ?").param(reply).update();
        jdbc.sql("""
                DELETE FROM social_post WHERE id = ? AND deleted_at IS NOT NULL
                    AND NOT EXISTS (SELECT 1 FROM social_reply WHERE post_id = social_post.id)
                """).param(post).update();
    }

    SocialPostResponse react(String email, long post, boolean add, boolean reveal) {
        long viewer = access.viewer(email);
        long author = lockPost(viewer, post);
        var current = feed.post(viewer, post, reveal);

        if (current.deleted()) {
            throw SocialAccessService.unavailable();
        }

        if (add) {
            requireOpen(current);
            int added = jdbc.sql("INSERT INTO social_reaction(post_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                    .params(post, viewer).update();

            if (added > 0) {
                policy.record(viewer, CommunityPolicyService.Action.REACTION);
                events.publishEvent(new PostActivityEvent(author, viewer, post, null));
            }
        } else {
            jdbc.sql("DELETE FROM social_reaction WHERE post_id = ? AND user_id = ? RETURNING notice_id")
                    .params(post, viewer).query(Long.class).optional()
                    .ifPresent(id -> events.publishEvent(new PostActivityEvent.LikeRemoved(author, id)));
        }

        return feed.post(viewer, post, reveal);
    }

    private long lockPost(long viewer, long post) {
        long author = jdbc.sql("SELECT author_id FROM social_post WHERE id = ?").param(post)
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);
        access.lockAuthor(viewer, author);

        boolean exists = jdbc.sql("SELECT id FROM social_post WHERE id = ? FOR UPDATE").param(post)
                .query(Long.class).optional().isPresent();

        if (!exists) {
            throw SocialAccessService.unavailable();
        }

        return author;
    }

    private static void requireOpen(SocialPostResponse post) {
        if (post.spoilerHidden()) {
            throw new ApiException(SocialErrorKind.POST_DISCUSSION_HIDDEN);
        }
    }

    private static SocialReplyResponse read(ResultSet row, int index) throws SQLException {
        var author = new SocialActorResponse(row.getLong("author_id"), row.getString("pseudo"),
                row.getString("avatar_url"), row.getBoolean("author_deleted"));

        return new SocialReplyResponse(row.getLong("id"), author, row.getString("body"), row.getTimestamp("published_at").toInstant(),
                row.getBoolean("mine"), row.getBoolean("removable"));
    }
}
