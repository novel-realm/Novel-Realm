BEGIN;
SET LOCAL lock_timeout = '10s';

-- A card from a post keeps that post's audience. Only a private quote binds a print owned by the sender.
ALTER TABLE dm_message DROP CONSTRAINT IF EXISTS dm_message_content_check;
ALTER TABLE dm_message ADD CONSTRAINT dm_message_content_check CHECK (removed_at IS NOT NULL OR CASE kind
        WHEN 'TEXT' THEN body IS NOT NULL AND length(body) BETWEEN 1 AND 2000
        WHEN 'GIF' THEN gif_url IS NOT NULL
        WHEN 'NOVEL' THEN novel_id IS NOT NULL
        WHEN 'CHAPTER' THEN novel_id IS NOT NULL AND chapter_id IS NOT NULL
        WHEN 'QUOTE' THEN CASE WHEN post_id IS NULL
            THEN novel_id IS NOT NULL AND chapter_id IS NOT NULL AND quote_id IS NOT NULL AND quote_text IS NOT NULL
            ELSE novel_id IS NULL AND chapter_id IS NULL AND quote_id IS NULL AND quote_text IS NULL END
        WHEN 'POST' THEN post_id IS NOT NULL END);

CREATE OR REPLACE TRIGGER dm_message_print BEFORE INSERT ON dm_message
    FOR EACH ROW WHEN (NEW.kind = 'QUOTE' AND NEW.post_id IS NULL AND NEW.removed_at IS NULL) EXECUTE FUNCTION bind_quote_print();

CREATE OR REPLACE FUNCTION dm_preview_open(viewer bigint, entry dm_message) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN entry.removed_at IS NOT NULL THEN false
        WHEN entry.sender_id = viewer THEN true
        WHEN dm_marked(entry) THEN false
        WHEN entry.post_id IS NOT NULL THEN EXISTS (
            SELECT 1 FROM social_post p
            LEFT JOIN quote_print q ON q.id = p.print_id
            LEFT JOIN review r ON r.id = p.review_id
            WHERE p.id = entry.post_id AND p.deleted_at IS NULL AND p.hidden_at IS NULL
                AND social_post_access(viewer, p, true)
                AND spoiler_excerpt_open(viewer, p.author_id, p.chapter_id,
                    social_post_marked(p.is_spoiler, q.spoiler, r.spoiler)))
        ELSE spoiler_open(viewer, entry.sender_id, entry.chapter_id)
    END
$$;

COMMIT;
