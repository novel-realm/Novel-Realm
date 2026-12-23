BEGIN;
SET LOCAL lock_timeout = '10s';

-- One rule for every reader of a comment, under a chapter or on a passage: the profile, the bell, the gestures and the
-- reports each had their own, and forgot the author of the thread or its spoiler mark.

-- The author of a live comment and the one of the thread it stands in: a discussion shows it to who sees them both.
CREATE OR REPLACE FUNCTION comment_authors(source text, message bigint) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT unnest(ARRAY[c.user_id, root.user_id]) FROM chapter_comment c LEFT JOIN chapter_comment root ON root.id = c.parent_id
    WHERE source = 'CHAPTER_COMMENT' AND c.id = message AND c.deleted_at IS NULL
    UNION ALL
    SELECT unnest(ARRAY[a.user_id, root.user_id]) FROM passage_annotation a LEFT JOIN passage_annotation root ON root.id = a.parent_id
    WHERE source = 'PASSAGE_COMMENT' AND a.id = message AND a.deleted_at IS NULL AND a.kind = 'COMMENT'
        AND NOT a.is_private
$$;

-- What shows by itself leaves out blocks and the viewer's own mutes; nothing for a comment that is gone.
CREATE OR REPLACE FUNCTION comment_can_read(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(bool_and(NOT social_hidden(viewer, author)), false) FROM comment_authors(source, message) author
$$;

-- A deliberate gesture, such as a reply, a reaction or a report, stops at a block only: a mute limits nothing.
CREATE OR REPLACE FUNCTION comment_can_visit(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(bool_and(NOT social_blocked(viewer, author)), false) FROM comment_authors(source, message) author
$$;

-- The mark of the comment that opened a thread covers its replies, even once that comment is withdrawn.
CREATE OR REPLACE FUNCTION comment_marked(source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(CASE source
        WHEN 'CHAPTER_COMMENT' THEN (SELECT c.is_spoiler OR coalesce(root.is_spoiler, false)
            FROM chapter_comment c LEFT JOIN chapter_comment root ON root.id = c.parent_id WHERE c.id = message)
        WHEN 'PASSAGE_COMMENT' THEN (SELECT a.is_spoiler OR coalesce(root.is_spoiler, false)
            FROM passage_annotation a LEFT JOIN passage_annotation root ON root.id = a.parent_id WHERE a.id = message)
        END, false)
$$;

-- The bell leaves out the members its owner hides, and the threads they opened unless the owner wrote there too.
CREATE OR REPLACE FUNCTION notification_visible(recipient bigint, actor bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(recipient, actor) AND CASE source
        WHEN 'CHAPTER_COMMENT' THEN NOT EXISTS (
            SELECT 1 FROM chapter_comment c JOIN chapter_comment root ON root.id = c.parent_id
            WHERE c.id = message AND social_hidden(recipient, root.user_id) AND NOT EXISTS (
                SELECT 1 FROM chapter_comment own
                WHERE own.parent_id = root.id AND own.user_id = recipient AND own.deleted_at IS NULL))
        WHEN 'PASSAGE_COMMENT' THEN NOT EXISTS (
            SELECT 1 FROM passage_annotation a JOIN passage_annotation root ON root.id = a.parent_id
            WHERE a.id = message AND social_hidden(recipient, root.user_id) AND NOT EXISTS (
                SELECT 1 FROM passage_annotation own
                WHERE own.parent_id = root.id AND own.user_id = recipient AND own.deleted_at IS NULL))
        ELSE true END
$$;

COMMIT;
