BEGIN;
SET LOCAL lock_timeout = '10s';

-- The views the figures of the admin space read, so that every page counts the same things. All days are days in UTC, and
-- a deleted account counts nowhere.

-- What a member read of a novel on a day, since they joined: an imported history is older than that. novel_key names a
-- novel the catalogue does not hold yet by its source and address.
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

-- What members wrote for others to read, hidden messages included and withdrawn ones left out.
CREATE OR REPLACE VIEW insight_writing AS
SELECT said.*, u.pseudo, u.team, said.written_at::date AS day, n.title AS novel_title
FROM (
    SELECT 'PASSAGE_COMMENT' AS kind, a.id, a.user_id, a.created_at AS written_at, c.novel_id, a.chapter_id,
        c.chapter_number, a.body, a.is_spoiler AS spoiler, NULL::smallint AS rating, a.hidden_at IS NOT NULL AS hidden
    FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
    WHERE a.kind = 'COMMENT' AND NOT a.is_private AND (a.deleted_at IS NULL OR a.hidden_at IS NOT NULL)
    UNION ALL
    SELECT 'CHAPTER_COMMENT', m.id, m.user_id, m.created_at, c.novel_id, m.chapter_id, c.chapter_number, m.body,
        m.is_spoiler, NULL, m.hidden_at IS NOT NULL
    FROM chapter_comment m JOIN chapters c ON c.id = m.chapter_id
    WHERE m.deleted_at IS NULL OR m.hidden_at IS NOT NULL
    UNION ALL
    SELECT 'REVIEW', r.id, r.user_id, r.created_at, r.novel_id, NULL, NULL, coalesce(r.body, r.hidden_body), false,
        r.rating, r.body IS NULL AND r.hidden_at IS NOT NULL
    FROM review r WHERE coalesce(r.body, r.hidden_body) IS NOT NULL
    UNION ALL
    SELECT 'POST', p.id, p.author_id, p.published_at AT TIME ZONE 'UTC', p.novel_id, p.chapter_id, c.chapter_number,
        p.body, p.is_spoiler, p.rating, p.hidden_at IS NOT NULL
    FROM social_post p LEFT JOIN chapters c ON c.id = p.chapter_id WHERE p.deleted_at IS NULL
    UNION ALL
    SELECT 'REPLY', y.id, y.author_id, y.published_at AT TIME ZONE 'UTC', NULL, NULL, NULL, y.body, false, NULL,
        y.hidden_at IS NOT NULL
    FROM social_reply y
) said
JOIN users u ON u.id = said.user_id AND u.deleted_at IS NULL
LEFT JOIN novels n ON n.id = said.novel_id;

-- The reactions left on passages and the quotes kept from them, without their text: a quote is its owner's own.
CREATE OR REPLACE VIEW insight_mark AS
SELECT a.kind, a.user_id, u.team, c.novel_id, a.chapter_id, c.chapter_number, a.created_at::date AS day, a.created_at
FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
JOIN users u ON u.id = a.user_id AND u.deleted_at IS NULL
WHERE a.kind IN ('REACTION', 'QUOTE') AND a.deleted_at IS NULL;

-- When each member last showed up, from their devices, their reading and their messages. The clock of a phone may run ahead.
CREATE OR REPLACE VIEW insight_presence AS
SELECT u.id AS user_id, u.team, u.created_at AT TIME ZONE 'UTC' AS joined_at, least(now(), greatest(u.created_at AT TIME ZONE 'UTC',
    (SELECT max(d.last_seen_at) FROM sync_device d WHERE d.user_id = u.id),
    (SELECT max(d.last_seen_at) FROM push_device d WHERE d.user_id = u.id),
    (SELECT max(mc.last_read_at) FROM member_chapter mc WHERE mc.user_id = u.id),
    (SELECT max(w.written_at) AT TIME ZONE 'UTC' FROM insight_writing w WHERE w.user_id = u.id))) AS last_seen_at
FROM users u WHERE u.deleted_at IS NULL;

-- Two sheets are one novel when their titles are the same letters: case, spaces and punctuation differ between sites.
CREATE OR REPLACE FUNCTION novel_title_key(title text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
    SELECT lower(regexp_replace(translate(title, '’‘“”«»–—…·', ''), '[[:space:][:punct:]]', '', 'g'))
$$;

-- The works another work of the catalogue doubles, which a merge makes one.
CREATE OR REPLACE VIEW duplicated_novel AS
SELECT keyed.novel_id, keyed.title_key FROM (
    SELECT id AS novel_id, novel_title_key(title) AS title_key, count(*) OVER (PARTITION BY novel_title_key(title)) AS sheets
    FROM novels
) keyed WHERE keyed.sheets > 1 AND keyed.title_key <> '';

COMMIT;
