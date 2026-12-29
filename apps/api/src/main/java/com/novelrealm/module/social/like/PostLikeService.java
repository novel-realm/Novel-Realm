package com.novelrealm.module.social.like;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.conversation.PostCommentAccessService;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;
import com.novelrealm.platform.web.PageResponse;

/**
 * The members behind the hearts of a post, or of a comment under it, where a heart is the vote for. The names and their
 * total leave out who the reader does not see, as the count beside the heart does: the two always agree.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class PostLikeService {

    /** Nothing dates the heart of a post. */
    private static final String ON_POST = """
            WITH hearts AS (SELECT user_id, NULL::timestamp AS put_at FROM social_reaction WHERE post_id = :target)
            """;
    private static final String ON_COMMENT = """
            WITH hearts AS (SELECT user_id, created_at AS put_at FROM comment_vote
                WHERE source_kind = 'POST_COMMENT' AND source_id = :target AND value > 0)
            """;
    private static final String SEEN = " WHERE user_id NOT IN (SELECT member_id FROM social_restrictions_for(:viewer)) ";
    private static final String LIKERS = """
            SELECT user_id, u.pseudo, u.avatar_url, user_id = :viewer AS mine, u.deleted_at IS NOT NULL AS author_deleted
            FROM hearts JOIN users u ON u.id = user_id
            """ + SEEN + "ORDER BY mine DESC, put_at DESC, user_id LIMIT :limit OFFSET :offset";
    private static final String TOTAL = "SELECT count(*) FROM hearts" + SEEN;
    private static final RowMapper<LikerResponse> LIKER = new SimplePropertyRowMapper<>(LikerResponse.class);

    private final JdbcClient jdbc;
    private final PostCommentAccessService access;

    PostLikeService(JdbcClient jdbc, PostCommentAccessService access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    PageResponse<LikerResponse> ofPost(Reader reader, long post, PageRequest page) {
        var place = access.open(reader, post, false);

        if (place.removed()) {
            throw SocialAccessService.unavailable();
        }

        return likers(ON_POST, post, place.viewer(), page);
    }

    PageResponse<LikerResponse> ofComment(Reader reader, long comment, PageRequest page) {
        var place = access.open(reader, access.postOf(comment), false);
        access.visit(place, comment, false);

        return likers(ON_COMMENT, comment, place.viewer(), page);
    }

    private PageResponse<LikerResponse> likers(String hearts, long target, long viewer, PageRequest page) {
        var rows = jdbc.sql(hearts + LIKERS).param("target", target).param("viewer", viewer)
                .param("limit", page.getPageSize()).param("offset", page.getOffset()).query(LIKER).list();

        return PageResponse.from(PageableExecutionUtils.getPage(rows, page, () -> jdbc.sql(hearts + TOTAL)
                .param("target", target).param("viewer", viewer).query(Long.class).single()));
    }
}
