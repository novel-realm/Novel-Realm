package com.novelrealm.module.insight.scope;

/** A figure followed day by day. The times are in milliseconds. */
public enum MetricKind {
    READERS(Facts.READING, "count(DISTINCT user_id)"),
    READING_TIME(Facts.READING, "coalesce(sum(read_ms), 0)"),
    FINISHED_CHAPTERS(Facts.READING, "coalesce(sum(finished), 0)"),
    NOVELS_READ(Facts.READING, "count(DISTINCT novel_key)"),
    READING_DAYS(Facts.READING, "count(DISTINCT (user_id, day))"),
    TIME_PER_READER(Facts.READING, "coalesce(sum(read_ms) / nullif(count(DISTINCT user_id), 0), 0)"),
    TIME_PER_READING_DAY(Facts.READING, "coalesce(sum(read_ms) / nullif(count(DISTINCT (user_id, day)), 0), 0)"),
    NEW_MEMBERS(Facts.JOINING, "count(*)"),
    MESSAGES(Facts.WRITING, "count(*)"),
    WRITERS(Facts.WRITING, "count(DISTINCT user_id)"),
    PASSAGE_COMMENTS(Facts.WRITING, "count(*) FILTER (WHERE kind = 'PASSAGE_COMMENT')"),
    CHAPTER_COMMENTS(Facts.WRITING, "count(*) FILTER (WHERE kind = 'CHAPTER_COMMENT')"),
    REVIEWS(Facts.WRITING, "count(*) FILTER (WHERE kind = 'REVIEW')"),
    FEED_MESSAGES(Facts.WRITING, "count(*) FILTER (WHERE kind IN ('POST', 'REPLY'))"),
    REACTIONS(Facts.MARKS, "count(*) FILTER (WHERE kind = 'REACTION')"),
    QUOTES(Facts.MARKS, "count(*) FILTER (WHERE kind = 'QUOTE')");

    final String facts;
    final String value;

    MetricKind(String facts, String value) {
        this.facts = facts;
        this.value = value;
    }

    /** The rows a figure counts. Each has a user_id, a team and a day. */
    private static final class Facts {

        static final String READING = "insight_reading";
        static final String WRITING = "insight_writing";
        static final String MARKS = "insight_mark";
        static final String JOINING = """
                (SELECT id AS user_id, team, created_at::date AS day FROM users WHERE deleted_at IS NULL) joining""";
    }
}
