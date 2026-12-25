package com.novelrealm.module.insight.scope;

import org.jspecify.annotations.Nullable;

/** Narrows the figures to a member, a novel or a source; null covers them all. A source narrows the reading alone. */
public record MetricFilterRequest(@Nullable Long memberId, @Nullable Long novelId, @Nullable String source) {

    public static MetricFilterRequest none() {
        return new MetricFilterRequest(null, null, null);
    }

    public static MetricFilterRequest ofMember(long memberId) {
        return new MetricFilterRequest(memberId, null, null);
    }

    public static MetricFilterRequest ofNovel(long novelId) {
        return new MetricFilterRequest(null, novelId, null);
    }

    public static MetricFilterRequest ofSource(String source) {
        return new MetricFilterRequest(null, null, source);
    }
}
