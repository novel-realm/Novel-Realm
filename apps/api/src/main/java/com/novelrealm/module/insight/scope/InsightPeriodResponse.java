package com.novelrealm.module.insight.scope;

import java.time.LocalDate;

/** The days a page covers, both included, in UTC. The last one is still running. */
public record InsightPeriodResponse(LocalDate from, LocalDate to, int days) {}
