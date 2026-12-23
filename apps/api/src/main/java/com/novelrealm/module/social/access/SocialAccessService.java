package com.novelrealm.module.social.access;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.platform.web.ApiException;

@Service
public class SocialAccessService {

    /** The tabs of a profile only its owner sees until they open them, by the setting that opens each. */
    public enum OptInTab {
        COMMENTS("show_comments"), STATS("show_stats");

        private final String setting;

        OptInTab(String setting) {
            this.setting = setting;
        }
    }

    /** Who reads the preview of a profile: nobody in particular, who read nothing and follows or blocks nobody. */
    private static final long NOBODY = 0;

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;

    SocialAccessService(JdbcClient jdbc, UserDirectoryService directory) {
        this.jdbc = jdbc;
        this.directory = directory;
    }

    public long viewer(String email) {
        return directory.requireIdByEmail(email);
    }

    /** Who reads a profile: the caller, or nobody in particular for the owner's preview of it as members see it. */
    public long profileViewer(String email, long member, boolean preview) {
        long caller = viewer(email);

        if (preview && caller != member) {
            throw unavailable();
        }

        return preview ? NOBODY : caller;
    }

    /** The same reader on a tab the member opens to others or keeps for themselves. */
    public long profileViewer(String email, long member, boolean preview, OptInTab tab) {
        long viewer = profileViewer(email, member, preview);
        boolean shown = viewer == member || jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM users u JOIN social_preference p ON p.user_id = u.id
                    WHERE u.id = :member AND u.deleted_at IS NULL AND p.%s AND social_can_visit(:viewer, u.id))
                """.formatted(tab.setting)).param("member", member).param("viewer", viewer).query(Boolean.class).single();

        if (!shown) {
            throw unavailable();
        }

        return viewer;
    }

    public void lockMembers(long viewer, long member) {
        lockPair(viewer, member, false);
    }

    /** A post remains open to replies, reactions and reports after its author closes their account. */
    public void lockAuthor(long viewer, long author) {
        lockPair(viewer, author, true);
    }

    /** Lock in id order and check activity under the lock, including after waiting for an account deletion. */
    private void lockPair(long viewer, long member, boolean allowDeletedAuthor) {
        List<Long> locked = jdbc.sql("""
                SELECT id FROM users WHERE id IN (:viewer, :member)
                    AND (deleted_at IS NULL OR (:allowDeletedAuthor AND id <> :viewer))
                ORDER BY id FOR NO KEY UPDATE
                """).param("viewer", viewer).param("member", member).param("allowDeletedAuthor", allowDeletedAuthor)
                .query((r, i) -> r.getLong(1)).list();

        if (!locked.contains(member) || !locked.contains(viewer)) {
            throw unavailable();
        }
    }

    public void lockOther(long viewer, long member) {
        if (viewer == member) {
            throw invalid(SocialErrorKind.SELF_TARGET);
        }

        lockMembers(viewer, member);
    }

    public void requireProfile(long viewer, long member) {
        boolean allowed = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM users WHERE id = ? AND deleted_at IS NULL AND social_can_visit(?, id))
                """).params(member, viewer).query(Boolean.class).single();

        if (!allowed) {
            throw unavailable();
        }
    }

    public void requireReadable(long viewer, long author) {
        if (!jdbc.sql("SELECT social_can_visit(?, ?)").params(viewer, author).query(Boolean.class).single()) {
            throw unavailable();
        }
    }

    public static ApiException unavailable() {
        return new ApiException(SocialErrorKind.RESOURCE_UNAVAILABLE);
    }

    public static ApiException invalid(SocialErrorKind code) {
        return new ApiException(code);
    }

    public static ApiException conflict(SocialErrorKind code) {
        return new ApiException(code);
    }
}
