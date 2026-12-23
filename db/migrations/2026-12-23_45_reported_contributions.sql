BEGIN;
SET LOCAL lock_timeout = '10s';

-- A reader who reports a comment or a review no longer sees it, on every phone, as they no longer see a post they
-- reported: the report hides it whether a moderator has reviewed it or not. Nobody else sees any difference.
CREATE INDEX IF NOT EXISTS report_reader_content ON social_report (reporter_id, kind, target_id)
    WHERE kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'REVIEW');

-- A reported comment leaves the reader who reported it, as a reported post does, and takes the thread it opened along.
CREATE OR REPLACE FUNCTION comment_reported(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM social_report WHERE reporter_id = viewer AND kind = source
        AND target_id IN (message, CASE source
            WHEN 'CHAPTER_COMMENT' THEN (SELECT parent_id FROM chapter_comment WHERE id = message)
            WHEN 'PASSAGE_COMMENT' THEN (SELECT parent_id FROM passage_annotation WHERE id = message) END))
$$;

-- What shows by itself leaves out blocks, the viewer's own mutes and what they reported; nothing for a comment that is
-- gone.
CREATE OR REPLACE FUNCTION comment_can_read(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(bool_and(NOT social_hidden(viewer, author)), false) AND NOT comment_reported(viewer, source, message)
    FROM comment_authors(source, message) author
$$;

-- The bell leaves out the members its owner hides, what they reported, and the whole threads these opened, as the
-- discussion does. A line whose comment is gone keeps the test on its actor alone.
CREATE OR REPLACE FUNCTION notification_visible(recipient bigint, actor bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(recipient, actor)
        AND NOT EXISTS (SELECT 1 FROM comment_authors(source, message) author WHERE social_hidden(recipient, author))
        AND NOT comment_reported(recipient, source, message)
$$;

-- Within an author's audience, apply the same moderation and personal restrictions to a post and its replies. A reported
-- review leaves with the posts that share it.
CREATE OR REPLACE FUNCTION social_post_allowed(viewer bigint, entry social_post) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT (entry.hidden_at IS NULL OR entry.author_id = viewer)
        AND NOT EXISTS (SELECT 1 FROM social_report WHERE reporter_id = viewer AND post_id = entry.id AND kind = 'POST')
        AND (entry.review_id IS NULL OR NOT EXISTS (
            SELECT 1 FROM social_report WHERE reporter_id = viewer AND target_id = entry.review_id AND kind = 'REVIEW'))
        AND NOT EXISTS (SELECT 1 FROM social_hidden_post WHERE owner_id = viewer AND post_id = entry.id)
$$;

COMMIT;
