BEGIN;
SET LOCAL lock_timeout = '10s';

-- Every finish of a member's chapters, which their reading days, streaks, calendar and hours count: member_chapter keeps
-- the last one alone, so that a chapter read again took away the day it was read before.
CREATE TABLE IF NOT EXISTS member_chapter_finish (
    member_chapter_id bigint NOT NULL REFERENCES member_chapter ON DELETE CASCADE,
    finished_at       timestamptz NOT NULL,
    PRIMARY KEY (member_chapter_id, finished_at)
);

-- To the millisecond, as the devices hold it: a finish one of them sends again stays one row.
INSERT INTO member_chapter_finish (member_chapter_id, finished_at)
SELECT id, TIMESTAMPTZ 'epoch' + CAST(EXTRACT(EPOCH FROM finished_at) * 1000 AS bigint) * INTERVAL '1 millisecond'
FROM member_chapter WHERE finished_at IS NOT NULL
ON CONFLICT DO NOTHING;

COMMIT;
