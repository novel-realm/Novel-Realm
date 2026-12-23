package com.novelrealm.module.social.moderation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;

@Service
@Transactional
class PostModerationService {

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final CommunityReportService reports;

    PostModerationService(JdbcClient jdbc, SocialAccessService access, CommunityReportService reports) {
        this.jdbc = jdbc;
        this.access = access;
        this.reports = reports;
    }

    /** A member hides any post they can read, their own aside; the post leaves their Fil and nothing else. */
    void hide(String email, long post, boolean hidden) {
        long viewer = access.viewer(email);
        access.lockMembers(viewer, viewer);

        if (!hidden) {
            jdbc.sql("DELETE FROM social_hidden_post WHERE owner_id = ? AND post_id = ?").params(viewer, post).update();

            return;
        }

        long author = jdbc.sql("SELECT author_id FROM social_post WHERE id = ? FOR KEY SHARE").param(post)
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);

        if (author == viewer) {
            throw SocialAccessService.invalid(SocialErrorKind.CANNOT_REPORT_OWN_POST);
        }

        access.requireReadable(viewer, author);
        jdbc.sql("INSERT INTO social_hidden_post(owner_id, post_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(viewer, post).update();
    }

    /** A post taken down is read by its author only; its reports are settled with it. */
    void takeDown(long post, boolean down) {
        int changed = jdbc.sql("UPDATE social_post SET hidden_at = CASE WHEN ? THEN coalesce(hidden_at, now()) END WHERE id = ?")
                .params(down, post).update();

        if (changed == 0) {
            throw SocialAccessService.unavailable();
        }

        if (down) {
            reports.settle(Target.POST, post);
        }
    }

    /** « Ancrer au chapitre… »: a misplaced spoiler moves to a chapter of its novel rather than going away. */
    void anchor(long post, long chapter) {
        int changed = jdbc.sql("""
                UPDATE social_post p SET novel_id = c.novel_id, chapter_id = c.id FROM chapters c
                WHERE p.id = ? AND c.id = ? AND p.kind <> 'QUOTE' AND (p.novel_id IS NULL OR p.novel_id = c.novel_id)
                """).params(post, chapter).update();

        if (changed == 0) {
            throw SocialAccessService.invalid(SocialErrorKind.CHAPTER_NOT_IN_POST_NOVEL);
        }

        reports.settle(Target.POST, post);
    }
}
