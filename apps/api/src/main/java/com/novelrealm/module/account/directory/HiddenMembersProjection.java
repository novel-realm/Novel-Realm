package com.novelrealm.module.account.directory;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The members a reader does not see in the discussions: those the reader blocked or muted, and those who
 * blocked the reader. An anonymous reader hides nobody.
 */
public record HiddenMembersProjection(Set<Long> ids) {

    /** No user has this id: it stands in an empty list, which a {@code not in} of JPQL cannot take. */
    private static final long NO_USER = 0L;

    public HiddenMembersProjection {
        ids = Set.copyOf(ids);
    }

    public static HiddenMembersProjection none() {
        return new HiddenMembersProjection(Set.of());
    }

    public boolean hides(@Nullable Long userId) {
        return userId != null && ids.contains(userId);
    }

    /** The ids to bind to a {@code not in :hidden} of a query, never empty. */
    public Collection<Long> asParameter() {
        return ids.isEmpty() ? List.of(NO_USER) : ids;
    }
}
