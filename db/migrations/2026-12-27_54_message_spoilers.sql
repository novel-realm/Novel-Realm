BEGIN;
SET LOCAL lock_timeout = '10s';

ALTER TABLE dm_message ADD COLUMN IF NOT EXISTS is_spoiler boolean NOT NULL DEFAULT false;

-- An edit of a post finds the messages that share it.
CREATE INDEX IF NOT EXISTS dm_message_post ON dm_message (post_id) WHERE post_id IS NOT NULL;

-- A withdrawn quote keeps its last mark. Older snapshots with no known mark stay protected.
CREATE OR REPLACE FUNCTION dm_marked(entry dm_message) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT entry.is_spoiler OR (entry.quote_id IS NOT NULL AND coalesce(
        (SELECT q.spoiler FROM passage_annotation q WHERE q.id = entry.quote_id AND q.kind = 'QUOTE'),
        entry.quote_spoiler, true))
$$;

-- Reply excerpts, search and alerts have no reveal action. Check a post against its current audience and attachments.
CREATE OR REPLACE FUNCTION dm_preview_open(viewer bigint, entry dm_message) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN entry.removed_at IS NOT NULL THEN false
        WHEN entry.sender_id = viewer THEN true
        WHEN dm_marked(entry) THEN false
        WHEN entry.kind = 'POST' THEN EXISTS (
            SELECT 1 FROM social_post p
            LEFT JOIN passage_annotation q ON q.id = p.quote_id
            LEFT JOIN review r ON r.id = p.review_id
            WHERE p.id = entry.post_id AND p.deleted_at IS NULL AND p.hidden_at IS NULL
                AND social_post_access(viewer, p, true)
                AND spoiler_excerpt_open(viewer, p.author_id, p.chapter_id,
                    social_post_marked(p.is_spoiler, q.spoiler, r.spoiler)))
        ELSE spoiler_open(viewer, entry.sender_id, entry.chapter_id)
    END
$$;

COMMIT;
