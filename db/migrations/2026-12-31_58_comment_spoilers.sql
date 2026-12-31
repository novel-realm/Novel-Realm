BEGIN;
SET LOCAL lock_timeout = '10s';

-- A reply shown outside its thread keeps the protection of its live root.
CREATE OR REPLACE FUNCTION comment_marked(source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(CASE source
        WHEN 'POST_COMMENT' THEN (SELECT c.spoiler OR p.spoiler FROM social_reply c
            LEFT JOIN social_reply p ON p.id = c.parent_id AND p.deleted_at IS NULL WHERE c.id = message)
        WHEN 'CHAPTER_COMMENT' THEN (SELECT c.spoiler OR p.spoiler FROM chapter_comment c
            LEFT JOIN chapter_comment p ON p.id = c.parent_id AND p.deleted_at IS NULL WHERE c.id = message)
        WHEN 'PASSAGE_COMMENT' THEN (SELECT c.spoiler OR p.spoiler FROM passage_annotation c
            LEFT JOIN passage_annotation p ON p.id = c.parent_id AND p.deleted_at IS NULL WHERE c.id = message)
        END, false)
$$;

-- Null withholds the words. A readable post without a caption answers an empty text.
CREATE OR REPLACE FUNCTION social_notice_excerpt(n social_notice) RETURNS text
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN length(words) > 200 THEN left(words, 199) || '…' ELSE words END
    FROM social_post p
    LEFT JOIN social_reply r ON r.id = n.reply_id AND r.post_id = p.id
    LEFT JOIN quote_print q ON q.id = p.print_id
    LEFT JOIN review v ON v.id = p.review_id
    CROSS JOIN LATERAL (SELECT CASE WHEN n.reply_id IS NULL THEN coalesce(p.body, '') ELSE coalesce(nullif(r.body, ''), 'GIF') END AS words) excerpt
    WHERE p.id = n.post_id AND (r.id IS NOT NULL OR n.kind IN ('FOLLOWED_POST', 'POST_MENTION', 'POST_LIKE'))
        AND spoiler_excerpt_open(n.user_id, coalesce(r.author_id, p.author_id), p.chapter_id,
            CASE WHEN r.id IS NULL THEN social_post_marked(p.is_spoiler, q.spoiler, v.spoiler)
                ELSE comment_marked('POST_COMMENT', r.id) END)
$$;

COMMIT;
