BEGIN;
SET LOCAL lock_timeout = '10s';

-- What each day added to the reading of a novel. member_chapter only holds the total of a chapter, so the time a member
-- read on a given day is lost unless it is written when their device sends it. A day is a day in UTC.
CREATE TABLE IF NOT EXISTS member_reading_day (
    member_novel_id  bigint NOT NULL REFERENCES member_novel ON DELETE CASCADE,
    day              date   NOT NULL,
    read_duration_ms bigint NOT NULL CHECK (read_duration_ms >= 0),
    PRIMARY KEY (member_novel_id, day)
);
CREATE INDEX IF NOT EXISTS member_reading_day_day_idx ON member_reading_day (day);

-- The reading before this table is known by its totals alone: each chapter gives its whole time to the day it was last
-- read. Only an empty table is filled, so that a second run adds nothing to the days written since.
INSERT INTO member_reading_day (member_novel_id, day, read_duration_ms)
SELECT member_novel_id, (last_read_at AT TIME ZONE 'UTC')::date, sum(read_duration_ms)
FROM member_chapter
WHERE read_duration_ms > 0 AND last_read_at IS NOT NULL AND NOT EXISTS (SELECT 1 FROM member_reading_day)
GROUP BY member_novel_id, (last_read_at AT TIME ZONE 'UTC')::date;

COMMIT;
