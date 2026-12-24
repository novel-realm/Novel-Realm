package com.novelrealm.module.insight.scope;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

/** The days, counted back from today in UTC, and the members a page covers. */
public record InsightScopeRequest(int days, InsightGroupType group) {

    public static final String DEFAULT_DAYS = "28";

    private static final List<Integer> ALLOWED_DAYS = List.of(7, 28, 90);

    public InsightScopeRequest {
        if (!ALLOWED_DAYS.contains(days)) {
            throw new ApiException(ErrorKind.Platform.INVALID_PARAMETER, Map.of("name", "days"));
        }
    }

    public InsightPeriodResponse period() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        return new InsightPeriodResponse(today.minusDays(days - 1L), today, days);
    }
}
