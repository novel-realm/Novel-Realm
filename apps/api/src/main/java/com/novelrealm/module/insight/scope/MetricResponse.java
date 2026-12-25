package com.novelrealm.module.insight.scope;

import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * A figure over a period, day by day, beside the period of the same length just before.
 *
 * @param total         over the whole period: members and novels count once, whatever the days
 * @param previousTotal over the period before, null when the server did not keep the figure yet for all of it
 * @param daily         one value per day of the period, oldest first
 * @param previousDaily the same for the period before, empty when {@code previousTotal} is null
 * @param trackedSince  the first day the server kept this figure, null while it holds none
 */
public record MetricResponse(MetricKind kind, long total, @Nullable Long previousTotal, List<Long> daily,
        List<Long> previousDaily, @Nullable LocalDate trackedSince) {}
