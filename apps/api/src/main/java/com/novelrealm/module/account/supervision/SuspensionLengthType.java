package com.novelrealm.module.account.supervision;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** How long a suspension lasts. */
public enum SuspensionLengthType {
    ONE_DAY(1), SEVEN_DAYS(7), THIRTY_DAYS(30), FINAL(0);

    private final int days;

    SuspensionLengthType(int days) {
        this.days = days;
    }

    /** The end of a suspension that starts then, empty for a final one. */
    public Optional<Instant> endFrom(Instant start) {
        return this == FINAL ? Optional.empty() : Optional.of(start.plus(Duration.ofDays(days)));
    }
}
