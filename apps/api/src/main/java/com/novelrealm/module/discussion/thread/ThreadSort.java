package com.novelrealm.module.discussion.thread;

import org.jspecify.annotations.Nullable;

enum ThreadSort {
    /** The newest threads first, the default. */
    RECENT,
    /** The threads with the most live replies first, the newest breaking ties. */
    DISCUSSED;

    private static final String DISCUSSED_PARAMETER = "discussed";

    /** The order a query parameter names; a missing or unknown value falls back on {@link #RECENT}. */
    static ThreadSort fromParameter(@Nullable String parameter) {
        return DISCUSSED_PARAMETER.equalsIgnoreCase(parameter) ? DISCUSSED : RECENT;
    }
}
