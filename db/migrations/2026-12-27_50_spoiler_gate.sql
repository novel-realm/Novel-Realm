BEGIN;
SET LOCAL lock_timeout = '10s';

-- Keep the author's choice independent of a decision the team can undo.
ALTER TABLE review ADD COLUMN IF NOT EXISTS is_spoiler boolean NOT NULL DEFAULT false;
ALTER TABLE review ADD COLUMN IF NOT EXISTS moderator_spoiler boolean NOT NULL DEFAULT false;
ALTER TABLE review ADD COLUMN IF NOT EXISTS spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL;
ALTER TABLE chapter_comment ADD COLUMN IF NOT EXISTS moderator_spoiler boolean NOT NULL DEFAULT false;
ALTER TABLE chapter_comment ADD COLUMN IF NOT EXISTS spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL;
ALTER TABLE passage_annotation ADD COLUMN IF NOT EXISTS moderator_spoiler boolean NOT NULL DEFAULT false;
ALTER TABLE passage_annotation ADD COLUMN IF NOT EXISTS spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL;

-- Before authors could edit a comment, a successful moderation action set the only bit on a passage.
UPDATE passage_annotation a SET is_spoiler = false, moderator_spoiler = true
WHERE a.kind = 'COMMENT' AND a.is_spoiler AND NOT a.moderator_spoiler AND EXISTS (
    SELECT 1 FROM moderation_action m WHERE m.target_kind = 'PASSAGE_COMMENT' AND m.target_id = a.id
        AND m.kind = 'MARKED_SPOILER' AND m.undone_at IS NULL AND m.before_state ->> 'marked' = 'true'
);

DROP FUNCTION IF EXISTS social_review_open(bigint, bigint, boolean);
DROP FUNCTION IF EXISTS spoiler_open(bigint, bigint, bigint, boolean);
ALTER TABLE social_post DROP COLUMN IF EXISTS review_gate;

ALTER TABLE member_chapter ADD COLUMN IF NOT EXISTS chapter_ordinal integer;
UPDATE member_chapter m SET chapter_ordinal = c.chapter_number
FROM chapters c WHERE c.id = m.chapter_id AND m.chapter_ordinal IS NULL;

-- The catalogue assigns an immutable ordinal within an edition. The device's own number may differ.
CREATE OR REPLACE FUNCTION member_chapter_position() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.chapter_id IS NULL THEN
        NEW.chapter_ordinal := NULL;
    ELSIF TG_OP = 'INSERT' OR NEW.chapter_id IS DISTINCT FROM OLD.chapter_id THEN
        NEW.chapter_ordinal := (SELECT chapter_number FROM chapters WHERE id = NEW.chapter_id);
    END IF;
    RETURN NEW;
END
$$;

CREATE OR REPLACE TRIGGER member_chapter_position BEFORE INSERT OR UPDATE OF chapter_id ON member_chapter
    FOR EACH ROW EXECUTE FUNCTION member_chapter_position();

CREATE INDEX IF NOT EXISTS member_chapter_read_position ON member_chapter (member_novel_id, chapter_ordinal DESC)
    INCLUDE (chapter_id) WHERE read;

-- Only a chapter can cause a refusal. Check the work across editions, then seek the read positions of this edition.
CREATE OR REPLACE FUNCTION spoiler_open(viewer bigint, author bigint, chapter bigint) RETURNS boolean
LANGUAGE plpgsql STABLE AS $$
BEGIN
    IF chapter IS NULL OR viewer = author THEN
        RETURN true;
    END IF;

    RETURN (
        SELECT CASE
            WHEN pref.spoiler_mode = 'NEVER' THEN true
            WHEN coalesce(pref.spoiler_mode, 'READING') = 'READING' AND NOT EXISTS (
                SELECT 1 FROM novel_editions e JOIN member_novel n ON n.edition_id = e.id AND n.user_id = viewer
                WHERE e.novel_id = place.novel_id AND (n.favorite_at IS NOT NULL OR (
                    SELECT true FROM member_chapter m WHERE m.member_novel_id = n.id AND m.read
                    ORDER BY m.chapter_ordinal DESC LIMIT 1
                ))
            ) THEN true
            ELSE EXISTS (
                SELECT 1 FROM member_novel n
                CROSS JOIN LATERAL (
                    SELECT 1 FROM member_chapter m
                    WHERE m.member_novel_id = n.id AND m.read AND m.chapter_ordinal >= place.chapter_number
                        AND (m.chapter_id = place.id OR (
                            SELECT later.edition_id = place.edition_id AND NOT later.listed_late
                                AND (later.source_number IS NULL OR place.source_number IS NULL
                                    OR later.source_number >= place.source_number)
                            FROM chapters later WHERE later.id = m.chapter_id
                        ))
                    ORDER BY m.chapter_ordinal DESC LIMIT 1
                ) progress
                WHERE n.edition_id = place.edition_id AND n.user_id = viewer
            )
        END
        FROM (VALUES (viewer, chapter)) AS target(reader_id, chapter_id)
        LEFT JOIN chapters place ON place.id = target.chapter_id
        LEFT JOIN social_preference pref ON pref.user_id = target.reader_id
    );
END
$$;

CREATE OR REPLACE FUNCTION social_post_marked(declared boolean, quote_mark boolean, review_mark boolean)
RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
    SELECT declared OR coalesce(quote_mark, false) OR coalesce(review_mark, false)
$$;

-- What members wrote for others to read, hidden messages included and withdrawn ones left out.
CREATE OR REPLACE VIEW insight_writing AS
SELECT said.*, u.pseudo, u.team, said.written_at::date AS day, n.title AS novel_title
FROM (
    SELECT 'PASSAGE_COMMENT' AS kind, a.id, a.user_id, a.created_at AS written_at, c.novel_id, a.chapter_id,
        c.chapter_number, a.body, a.spoiler, NULL::smallint AS rating, a.hidden_at IS NOT NULL AS hidden
    FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
    WHERE a.kind = 'COMMENT' AND NOT a.is_private AND (a.deleted_at IS NULL OR a.hidden_at IS NOT NULL)
    UNION ALL
    SELECT 'CHAPTER_COMMENT', m.id, m.user_id, m.created_at, c.novel_id, m.chapter_id, c.chapter_number, m.body,
        m.spoiler, NULL, m.hidden_at IS NOT NULL
    FROM chapter_comment m JOIN chapters c ON c.id = m.chapter_id
    WHERE m.deleted_at IS NULL OR m.hidden_at IS NOT NULL
    UNION ALL
    SELECT 'REVIEW', r.id, r.user_id, r.created_at, r.novel_id, NULL, NULL, coalesce(r.body, r.hidden_body), r.spoiler,
        r.rating, r.body IS NULL AND r.hidden_at IS NOT NULL
    FROM review r WHERE coalesce(r.body, r.hidden_body) IS NOT NULL
    UNION ALL
    SELECT 'POST', p.id, p.author_id, p.published_at AT TIME ZONE 'UTC', p.novel_id, p.chapter_id, c.chapter_number,
        p.body, social_post_marked(p.is_spoiler, q.is_spoiler, r.spoiler), coalesce(r.rating, p.rating), p.hidden_at IS NOT NULL
    FROM social_post p LEFT JOIN chapters c ON c.id = p.chapter_id
    LEFT JOIN passage_annotation q ON q.id = p.quote_id LEFT JOIN review r ON r.id = p.review_id
    WHERE p.deleted_at IS NULL
    UNION ALL
    SELECT 'REPLY', y.id, y.author_id, y.published_at AT TIME ZONE 'UTC', NULL, NULL, NULL, y.body, false, NULL,
        y.hidden_at IS NOT NULL
    FROM social_reply y
) said
JOIN users u ON u.id = said.user_id AND u.deleted_at IS NULL
LEFT JOIN novels n ON n.id = said.novel_id;

COMMIT;
