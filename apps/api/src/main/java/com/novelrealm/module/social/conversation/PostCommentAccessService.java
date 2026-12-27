package com.novelrealm.module.social.conversation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.admin.AdminAccessService;
import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.discussion.feedback.CommentAccessService;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.platform.web.ApiException;

@Service
class PostCommentAccessService {

    record Reader(String email, boolean reveal) {}

    record Place(long viewer, long post, long owner, boolean removesOthers) {}

    record Removal(long viewer, long post, long owner, boolean admin) {}

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final CommentAccessService comments;
    private final AdminAccessService admins;
    private final CommunityPolicyService policy;

    PostCommentAccessService(JdbcClient jdbc, SocialAccessService access, CommentAccessService comments,
            AdminAccessService admins, CommunityPolicyService policy) {
        this.jdbc = jdbc;
        this.access = access;
        this.comments = comments;
        this.admins = admins;
        this.policy = policy;
    }

    long postOf(long id) {
        return jdbc.sql("SELECT post_id FROM social_reply WHERE id = ?").param(id)
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);
    }

    Place open(Reader reader, long post, boolean writing) {
        long viewer = access.viewer(reader.email());

        if (writing) {
            lockPost(viewer, post);
        }

        var place = jdbc.sql("""
                SELECT p.author_id, spoiler_open(:viewer, p.author_id, p.chapter_id) AS opened
                FROM social_post p WHERE p.id = :post AND social_post_access(:viewer, p, true)
                """)
                .param("viewer", viewer).param("post", post).query(Post.class)
                .optional().orElseThrow(SocialAccessService::unavailable);

        if (!place.opened() && !reader.reveal()) {
            throw new ApiException(SocialErrorKind.POST_DISCUSSION_HIDDEN);
        }

        boolean removesOthers = (viewer == place.authorId() || admins.isAdmin(reader.email())) && !policy.suspended(viewer);

        return new Place(viewer, post, place.authorId(), removesOthers);
    }

    Removal lockForRemoval(String email, long post) {
        long viewer = access.viewer(email);

        return new Removal(viewer, post, lockPost(viewer, post), admins.isAdmin(email));
    }

    long lockPost(long viewer, long post) {
        long author = jdbc.sql("SELECT author_id FROM social_post WHERE id = ?").param(post)
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);
        access.lockAuthor(viewer, author);

        return jdbc.sql("SELECT author_id FROM social_post WHERE id = ? FOR UPDATE").param(post)
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);
    }

    MessagePostedEvent visit(Place place, long comment, boolean writing) {
        var message = jdbc.sql("""
                SELECT author_id, body FROM social_reply WHERE id = ? AND post_id = ? AND deleted_at IS NULL
                """ + (writing ? " FOR SHARE" : "")).params(comment, place.post())
                .query((row, index) -> MessagePostedEvent.post(comment, row.getLong("author_id"), place.post(), row.getString("body")))
                .optional().orElseThrow(SocialAccessService::unavailable);

        if (!comments.canVisit(place.viewer(), SourceKind.POST_COMMENT, comment)) {
            throw SocialAccessService.unavailable();
        }

        return message;
    }

    private record Post(long authorId, boolean opened) {}
}
