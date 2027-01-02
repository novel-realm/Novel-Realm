BEGIN;
SET LOCAL lock_timeout = '10s';

-- A source of a repository of extensions is named <repository>:<id>, up to 200 characters. A longer varchar rewrites no
-- table, and of the indexes only member_novel_unlinked, small and partial, is built again. PostgreSQL changes no column
-- a view reads, so insight_reading goes and comes back as it was.
DROP VIEW IF EXISTS insight_reading;

ALTER TABLE novel_editions ALTER COLUMN source TYPE varchar(200);
ALTER TABLE member_novel ALTER COLUMN source TYPE varchar(200), ALTER COLUMN moved_to_source TYPE varchar(200);
ALTER TABLE member_history_clear ALTER COLUMN source TYPE varchar(200);

CREATE OR REPLACE VIEW insight_reading AS
SELECT u.id AS user_id, u.team, mn.id AS member_novel_id, coalesce(e.source, mn.source) AS source, e.novel_id,
    coalesce(e.novel_id::text, mn.source || ':' || mn.address) AS novel_key, mn.title,
    fact.day, sum(fact.read_ms)::bigint AS read_ms, sum(fact.finished)::bigint AS finished
FROM (
    SELECT member_novel_id, day, read_duration_ms AS read_ms, 0 AS finished FROM member_reading_day
    UNION ALL
    SELECT mc.member_novel_id, (f.finished_at AT TIME ZONE 'UTC')::date, 0, 1
    FROM member_chapter_finish f JOIN member_chapter mc ON mc.id = f.member_chapter_id
) fact
JOIN member_novel mn ON mn.id = fact.member_novel_id
JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
LEFT JOIN novel_editions e ON e.id = mn.edition_id
WHERE fact.day >= u.created_at::date
GROUP BY u.id, mn.id, e.id, fact.day;

COMMIT;
