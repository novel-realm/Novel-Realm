package com.novelrealm.module.insight.scope;

import org.jspecify.annotations.Nullable;

/** Whose figures a page counts: everyone, everyone but the accounts of the team, or the team alone. */
public enum InsightGroupType {
    ALL(null), MEMBERS(false), TEAM(true);

    private final @Nullable Boolean team;

    InsightGroupType(@Nullable Boolean team) {
        this.team = team;
    }

    /** The value of the column {@code team} the group keeps, null when it keeps both. */
    public @Nullable Boolean team() {
        return team;
    }
}
