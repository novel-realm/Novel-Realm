package com.novelrealm.module.social.access;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.platform.web.ApiException;

@Service
public class SocialAccessService {

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;

    SocialAccessService(JdbcClient jdbc, UserDirectoryService directory) {
        this.jdbc = jdbc;
        this.directory = directory;
    }

    public long viewer(String email) {
        return directory.requireIdByEmail(email);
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
