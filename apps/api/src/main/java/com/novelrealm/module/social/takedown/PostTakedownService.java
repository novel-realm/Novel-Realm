package com.novelrealm.module.social.takedown;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.platform.web.ApiException;

/** Hides a post in the name of the team, and brings it back. Its author still reads it, with what their bell says of it. */
@Service
@Transactional
public class PostTakedownService {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    PostTakedownService(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    public void hideFor(long viewer, long id, boolean hidden) {
        int changed = jdbc.sql(hidden
                ? "INSERT INTO social_hidden_post(owner_id, post_id) VALUES (?, ?) ON CONFLICT DO NOTHING"
                : "DELETE FROM social_hidden_post WHERE owner_id = ? AND post_id = ?")
                .params(viewer, id).update();

        if (changed > 0) {
            events.publishEvent(new PostActivityEvent.PostVisibilityChanged(id, viewer));
        }
    }

    /** Whether it was shown and is now hidden. */
    public boolean hide(long id) {
        return change(id, "UPDATE social_post SET hidden_at = now() WHERE id = ? AND hidden_at IS NULL AND deleted_at IS NULL");
    }

    public void restore(long id) {
        change(id, "UPDATE social_post SET hidden_at = NULL WHERE id = ? AND hidden_at IS NOT NULL");
    }

    private boolean change(long id, String sql) {
        if (jdbc.sql(sql).param(id).update() == 0) {
            return false;
        }

        events.publishEvent(new PostActivityEvent.PostVisibilityChanged(id, null));

        return true;
    }

    /**
     * Anchors a post on a chapter of its novel, so that only its readers see it, and gives its former anchor. Editions
     * number their chapters apart: the one the post already hangs on comes first.
     *
     * @throws ApiException {@code CHAPTER_NOT_IN_POST_NOVEL}, for a quote and a post without a novel too
     */
    public PostAnchorProjection anchor(long id, long chapterNumber) {
        long chapter = jdbc.sql("""
                SELECT c.id FROM social_post p JOIN chapters c ON c.novel_id = p.novel_id AND c.chapter_number = :number
                LEFT JOIN chapters anchor ON anchor.id = p.chapter_id
                WHERE p.id = :post ORDER BY c.edition_id = anchor.edition_id DESC NULLS LAST, c.id LIMIT 1
                """).param("post", id).param("number", chapterNumber).query(Long.class).optional()
                .orElseThrow(PostTakedownService::notInNovel);

        return anchorOn(id, chapter);
    }

    /**
     * A misplaced spoiler moves to a chapter of its novel rather than going away. A post without a novel takes the one of
     * the chapter, and a quote stays on its own chapter.
     *
     * @throws ApiException {@code CHAPTER_NOT_IN_POST_NOVEL}
     */
    public PostAnchorProjection anchorOn(long id, long chapterId) {
        PostAnchorProjection former = jdbc.sql("""
                UPDATE social_post p SET novel_id = c.novel_id, chapter_id = c.id, moderator_anchored = true FROM chapters c
                WHERE p.id = ? AND c.id = ? AND p.kind <> 'QUOTE' AND (p.novel_id IS NULL OR p.novel_id = c.novel_id)
                RETURNING old.novel_id, old.chapter_id
                """).params(id, chapterId).query(PostAnchorProjection.class).optional()
                .orElseThrow(PostTakedownService::notInNovel);
        events.publishEvent(new PostActivityEvent.PostVisibilityChanged(id, null));

        return former;
    }

    /** Puts the former chapter back. A post that had a novel keeps its present one, which a merge may have changed. */
    public void restoreAnchor(long id, PostAnchorProjection former) {
        jdbc.sql("""
                UPDATE social_post SET chapter_id = CAST(:chapter AS bigint),
                    moderator_anchored = EXISTS (SELECT FROM moderation_action WHERE target_kind = 'POST'
                        AND target_id = :post AND kind = 'HID_UNTIL_CHAPTER' AND undone_at IS NULL),
                    novel_id = CASE WHEN CAST(:novel AS bigint) IS NOT NULL THEN novel_id END
                WHERE id = :post
                """).param("chapter", former.chapterId()).param("novel", former.novelId()).param("post", id).update();
        events.publishEvent(new PostActivityEvent.PostVisibilityChanged(id, null));
    }

    private static ApiException notInNovel() {
        return SocialAccessService.invalid(SocialErrorKind.CHAPTER_NOT_IN_POST_NOVEL);
    }
}
