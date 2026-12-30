package com.novelrealm.module.passage.quote;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.BindParam;

/**
 * A page of the reader's quotes, from the query parameters; the filters combine. {@code novelIds} adds works to the
 * single {@code novelId},
 * {@code q} searches quoted text and titles, {@code sort} is {@code recent} or {@code oldest}, {@code days} keeps the last
 * days only and 0 keeps every day. A missing parameter takes its default.
 */
record QuoteListRequest(
        @Nullable Long novelId,
        @BindParam("q") @Nullable String search,
        @Nullable String sort,
        Integer days,
        Integer page,
        Integer size,
        @Nullable List<Long> novelIds) {

    private static final String EVERY_TEXT = "%";
    private static final String LIKE_ESCAPE = "!";
    private static final List<String> LIKE_WILDCARDS = List.of("%", "_");

    static final String OLDEST_FIRST = "oldest";
    static final int DEFAULT_PAGE_SIZE = 20;

    QuoteListRequest {
        days = Objects.requireNonNullElse(days, 0);
        page = Objects.requireNonNullElse(page, 0);
        size = Objects.requireNonNullElse(size, DEFAULT_PAGE_SIZE);
    }

    boolean oldestFirst() {
        return OLDEST_FIRST.equalsIgnoreCase(sort);
    }

    Instant since() {
        Instant start = days > 0 ? Instant.now().minus(Duration.ofDays(days)) : Instant.EPOCH;

        return start.isBefore(Instant.EPOCH) ? Instant.EPOCH : start;
    }

    /**
     * The {@code like} pattern of a search, every text for a blank one. The wildcards of SQL are escaped, since the
     * reader looks for these characters themselves, with {@code !}, which needs no escaping in Java nor in SQL.
     */
    String likePattern() {
        if (search == null || search.isBlank()) {
            return EVERY_TEXT;
        }

        String escaped = search.strip().toLowerCase(Locale.ROOT).replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE);

        for (String wildcard : LIKE_WILDCARDS) {
            escaped = escaped.replace(wildcard, LIKE_ESCAPE + wildcard);
        }

        return EVERY_TEXT + escaped + EVERY_TEXT;
    }
}
