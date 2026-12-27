package com.novelrealm.module.social.conversation;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.discussion.mention.ConversationRole;
import com.novelrealm.module.discussion.mention.MentionSuggestionResponse;
import com.novelrealm.module.discussion.mention.MentionSuggestionService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;

@Service
public class PostMentionService {

    private static final String CANDIDATES = """
            WITH candidates AS (
                SELECT u.id, u.pseudo, u.avatar_url, n.name, starts_with(n.name, n.wanted) AS prefix
                FROM users u
                CROSS JOIN LATERAL (SELECT search_fold(u.pseudo) AS name, search_fold(:query) AS wanted OFFSET 0) n
                WHERE u.id <> :viewer AND u.deleted_at IS NULL
                    AND u.id NOT IN (SELECT member_id FROM social_restrictions_for(:viewer))
                    AND strpos(n.name, n.wanted) > 0)
            """;

    private static final String ORDER = """
            ORDER BY answered DESC NULLS LAST, involved DESC, followed DESC, prefix DESC, latest DESC NULLS LAST, name, id
            """;

    // OFFSET 0 keeps the audience check above the sort. Stop at the eighth eligible name, skipping any number of refusals.
    private static final String DISCUSSION = CANDIDATES + """
            , participants AS (
                SELECT r.author_id, max(r.id) AS latest, bool_or(r.id = :reply) AS answered
                FROM social_discussion(:viewer, :post) d JOIN social_reply r ON r.id = d.id GROUP BY r.author_id),
            ranked AS (
                SELECT c.*, t.answered, t.latest IS NOT NULL OR c.id = :owner AS involved, f.followed_id IS NOT NULL AS followed, t.latest
                FROM candidates c LEFT JOIN participants t ON t.author_id = c.id
                LEFT JOIN (SELECT followed_id FROM social_follow WHERE follower_id = :viewer AND status = 'FOLLOWING') f ON f.followed_id = c.id
            """ + ORDER + """
                OFFSET 0)
            SELECT id, pseudo, avatar_url, answered, involved FROM ranked
            WHERE social_in_audience(ranked.id, :owner) AND NOT social_blocked(ranked.id, :owner)
            """ + ORDER + " LIMIT :limit";

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final PostCommentAccessService comments;

    PostMentionService(JdbcClient jdbc, SocialAccessService access, PostCommentAccessService comments) {
        this.jdbc = jdbc;
        this.access = access;
        this.comments = comments;
    }

    @Transactional(readOnly = true)
    public List<MentionSuggestionResponse> suggest(String email, String query) {
        return jdbc.sql(CANDIDATES + """
                , connected AS (
                    SELECT followed_id AS id, 0 AS priority FROM social_follow
                    WHERE follower_id = :viewer AND status = 'FOLLOWING'
                    UNION ALL
                    SELECT follower_id, 1 FROM social_follow
                    WHERE followed_id = :viewer AND status = 'FOLLOWING'
                ), closest AS (SELECT id, min(priority) AS priority FROM connected GROUP BY id)
                SELECT c.id, c.pseudo, c.avatar_url FROM candidates c LEFT JOIN closest f ON f.id = c.id
                WHERE f.id IS NOT NULL OR search_fold(:query) <> ''
                ORDER BY f.priority NULLS LAST, c.prefix DESC, c.name, c.id LIMIT :limit
                """).param("viewer", access.viewer(email)).param("query", query.strip())
                .param("limit", MentionSuggestionService.MAX_SUGGESTIONS)
                .query((row, index) -> new MentionSuggestionResponse(row.getLong("id"), row.getString("pseudo"),
                        row.getString("avatar_url"), null)).list();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<MentionSuggestionResponse> suggest(Reader reader, long post, String query, @Nullable Long replyTo) {
        var place = comments.open(reader, post, false);

        return jdbc.sql(DISCUSSION).param("viewer", place.viewer()).param("owner", place.owner()).param("post", post)
                .param("reply", replyTo).param("query", query.strip()).param("limit", MentionSuggestionService.MAX_SUGGESTIONS)
                .query((row, index) -> new MentionSuggestionResponse(row.getLong("id"), row.getString("pseudo"),
                        row.getString("avatar_url"), row.getBoolean("answered") ? ConversationRole.REPLIED_AUTHOR
                                : row.getBoolean("involved") ? ConversationRole.THREAD_PARTICIPANT : null)).list();
    }
}
