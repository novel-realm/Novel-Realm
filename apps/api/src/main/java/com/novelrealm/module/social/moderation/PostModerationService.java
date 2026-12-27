package com.novelrealm.module.social.moderation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialErrorKind;
import com.novelrealm.module.social.takedown.PostTakedownService;

@Service
@Transactional
class PostModerationService {

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final CommunityReportService reports;
    private final PostTakedownService takedowns;

    PostModerationService(JdbcClient jdbc, SocialAccessService access, CommunityReportService reports,
            PostTakedownService takedowns) {
        this.jdbc = jdbc;
        this.access = access;
        this.reports = reports;
        this.takedowns = takedowns;
    }

    /** A member hides any post they can read, their own aside; the post leaves their feed and bell. */
    void hide(String email, long post, boolean hidden) {
        long viewer = access.viewer(email);
        access.lockMembers(viewer, viewer);

        if (!hidden) {
            takedowns.hideFor(viewer, post, false);

            return;
        }

        long author = jdbc.sql("SELECT author_id FROM social_post WHERE id = ? FOR KEY SHARE").param(post)
                .query(Long.class).optional().orElseThrow(SocialAccessService::unavailable);

        if (author == viewer) {
            throw SocialAccessService.invalid(SocialErrorKind.CANNOT_REPORT_OWN_POST);
        }

        access.requireReadable(viewer, author);
        takedowns.hideFor(viewer, post, true);
    }

    /** A post taken down is read by its author only; its reports are settled with it. */
    void takeDown(long post, boolean down) {
        boolean exists = jdbc.sql("SELECT EXISTS (SELECT FROM social_post WHERE id = ?)").param(post)
                .query(Boolean.class).single();

        if (!exists) {
            throw SocialAccessService.unavailable();
        }

        if (!down) {
            takedowns.restore(post);

            return;
        }

        takedowns.hide(post);
        reports.settle(Target.POST, post);
    }

    /** « Ancrer au chapitre… »: a misplaced spoiler moves to a chapter of its novel rather than going away. */
    void anchor(long post, long chapter) {
        takedowns.anchorOn(post, chapter);
        reports.settle(Target.POST, post);
    }
}
