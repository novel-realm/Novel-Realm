package com.novelrealm.module.social.conversation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.SocialFeedService;
import com.novelrealm.module.social.feed.SocialPostResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.SocialActorResponse;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.platform.stream.InboxClient;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
@Transactional
class PostConversationService {

    private final CommunityPolicyService policy;
    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final SocialFeedService feed;
    private final PostCommentAccessService posts;
    private final PostCommentService comments;

    PostConversationService(CommunityPolicyService policy, JdbcClient jdbc, SocialAccessService access, SocialFeedService feed,
            PostCommentAccessService posts, PostCommentService comments, ApplicationEventPublisher events) {
        this.policy = policy;
        this.events = events;
        this.jdbc = jdbc;
        this.access = access;
        this.feed = feed;
        this.posts = posts;
        this.comments = comments;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    CursorPageResponse<SocialReplyResponse> replies(Reader reader, long post, @Nullable String cursor, int limit) {
        var place = posts.open(reader, post, false);
        var rows = jdbc.sql("""
                SELECT r.id, r.author_id, u.pseudo, u.avatar_url, u.deleted_at IS NOT NULL AS author_deleted,
                    r.body, comment_marked('POST_COMMENT', r.id) AS spoiler, r.published_at,
                    u.id = :viewer AS mine, (:removes OR u.id = :viewer) AS removable
                FROM (SELECT id FROM social_discussion(:viewer, :post)
                      WHERE id < :before ORDER BY id DESC LIMIT :limit) visible
                JOIN social_reply r ON r.post_id = :post AND r.id = visible.id
                JOIN users u ON u.id = r.author_id ORDER BY r.id DESC
                """).param("viewer", place.viewer()).param("removes", place.removesOthers()).param("post", post)
                .param("before", CursorPageResponse.before(cursor))
                .param("limit", CursorPageResponse.limit(limit) + 1).query(PostConversationService::read).list();

        return CursorPageResponse.from(rows, limit, Function.identity(), row -> Long.toString(row.id()));
    }

    SocialReplyResponse reply(Reader reader, long post, @Nullable String key, SocialReplyRequest request) {
        var message = comments.reply(reader, post, key, request);
        var author = new SocialActorResponse(Objects.requireNonNull(message.userId()), Objects.requireNonNull(message.pseudo()),
                message.avatarUrl(), message.authorDeleted());

        return new SocialReplyResponse(message.id(), author, Objects.requireNonNull(message.body()), message.createdAt(), true, true);
    }

    SocialPostResponse react(String email, long post, boolean add, boolean reveal) {
        long viewer = access.viewer(email);
        long author = posts.lockPost(viewer, post);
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
                events.publishEvent(new PostActivityEvent(author, viewer, post));
            }
        } else {
            jdbc.sql("DELETE FROM social_reaction WHERE post_id = ? AND user_id = ? RETURNING notice_id")
                    .params(post, viewer).query(Withdrawal.class).optional().ifPresent(removed -> {
                        policy.recordWithdrawal(viewer, CommunityPolicyService.Action.REACTION);

                        if (removed.noticeId() != null) {
                            events.publishEvent(new PostActivityEvent.LikeRemoved(author, removed.noticeId()));
                        }
                    });
        }

        return feed.post(viewer, post, reveal);
    }

    private record Withdrawal(@Nullable Long noticeId) {}

    private static void requireOpen(SocialPostResponse post) {
        if (post.spoilerHidden()) {
            throw new ApiException(SocialErrorKind.POST_DISCUSSION_HIDDEN);
        }
    }

    private static SocialReplyResponse read(ResultSet row, int index) throws SQLException {
        var author = new SocialActorResponse(row.getLong("author_id"), row.getString("pseudo"),
                row.getString("avatar_url"), row.getBoolean("author_deleted"));

        String body = row.getString("body");

        if (row.getBoolean("spoiler") && !row.getBoolean("mine")) {
            body = InboxClient.spoilerLine();
        }

        return new SocialReplyResponse(row.getLong("id"), author, body.isEmpty() ? "GIF" : body, row.getTimestamp("published_at").toInstant(),
                row.getBoolean("mine"), row.getBoolean("removable"));
    }
}
