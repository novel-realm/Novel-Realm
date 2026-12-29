BEGIN;
SET LOCAL lock_timeout = '10s';

-- The vote for is the heart of a comment under a post, so a heart emoji put there, with its emoji selector or without,
-- becomes one unless its author has voted. The first run is the one that finds social_comment_contributors still
-- counting emoji, since the file ends by changing it: a second run gives back no heart taken back in between.
INSERT INTO comment_vote (source_kind, source_id, user_id, value, created_at)
SELECT source_kind, source_id, user_id, 1, min(created_at)
FROM comment_reaction
WHERE source_kind = 'POST_COMMENT' AND emoji IN (U&'\2764\FE0F', U&'\2764')
    AND EXISTS (SELECT FROM pg_proc WHERE proname = 'social_comment_contributors' AND prosrc LIKE '%comment_reaction%')
GROUP BY source_kind, source_id, user_id
ON CONFLICT (source_kind, source_id, user_id) DO NOTHING;

-- A reply shares the chapter of its post. Only the writer and mark of the quoted message count.
-- Null withholds the words. A readable post without a caption answers an empty text.
CREATE OR REPLACE FUNCTION social_notice_excerpt(n social_notice) RETURNS text
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN length(words) > 200 THEN left(words, 199) || '…' ELSE words END
    FROM social_post p
    LEFT JOIN social_reply r ON r.id = n.reply_id AND r.post_id = p.id
    LEFT JOIN passage_annotation q ON q.id = p.quote_id
    LEFT JOIN review v ON v.id = p.review_id
    CROSS JOIN LATERAL (SELECT CASE WHEN n.reply_id IS NULL THEN coalesce(p.body, '') ELSE coalesce(nullif(r.body, ''), 'GIF') END AS words) excerpt
    WHERE p.id = n.post_id AND (r.id IS NOT NULL OR n.kind IN ('FOLLOWED_POST', 'POST_MENTION', 'POST_LIKE'))
        AND spoiler_excerpt_open(n.user_id, coalesce(r.author_id, p.author_id), p.chapter_id,
            CASE WHEN r.id IS NULL THEN social_post_marked(p.is_spoiler, q.spoiler, v.spoiler) ELSE r.spoiler END)
$$;

-- The vote for is the heart of a comment under a post. An emoji put there stands behind no line.
CREATE OR REPLACE FUNCTION social_comment_contributors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT u.id FROM comment_vote v JOIN users u ON u.id = v.user_id
    WHERE v.source_kind = 'POST_COMMENT' AND v.source_id = n.reply_id AND v.value > 0
        AND u.deleted_at IS NULL AND u.id <> n.user_id
$$;

COMMIT;
