BEGIN;
SET LOCAL lock_timeout = '10s';

-- Existing replies retain their publication time and audience. A null edit date means never edited.
ALTER TABLE social_reply
    ADD COLUMN IF NOT EXISTS parent_id bigint REFERENCES social_reply,
    ADD COLUMN IF NOT EXISTS gif_url varchar(500),
    ADD COLUMN IF NOT EXISTS gif_preview_url varchar(500),
    ADD COLUMN IF NOT EXISTS gif_id varchar(100),
    ADD COLUMN IF NOT EXISTS gif_width integer CHECK (gif_width >= 0),
    ADD COLUMN IF NOT EXISTS gif_height integer CHECK (gif_height >= 0),
    ADD COLUMN IF NOT EXISTS is_spoiler boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS moderator_spoiler boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL,
    ADD COLUMN IF NOT EXISTS edited_at timestamptz,
    ADD COLUMN IF NOT EXISTS deleted_at timestamptz;
CREATE INDEX IF NOT EXISTS social_reply_roots ON social_reply (post_id, published_at DESC, id DESC) WHERE parent_id IS NULL;
CREATE INDEX IF NOT EXISTS social_reply_parent ON social_reply (parent_id, published_at, id) WHERE parent_id IS NOT NULL;

ALTER TABLE comment_mention DROP CONSTRAINT IF EXISTS comment_mention_source_kind_check,
    ADD CONSTRAINT comment_mention_source_kind_check CHECK (source_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'POST_COMMENT', 'POST'));
ALTER TABLE comment_reaction DROP CONSTRAINT IF EXISTS comment_reaction_source_kind_check,
    ADD CONSTRAINT comment_reaction_source_kind_check CHECK (source_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'POST_COMMENT'));
ALTER TABLE comment_vote DROP CONSTRAINT IF EXISTS comment_vote_source_kind_check,
    ADD CONSTRAINT comment_vote_source_kind_check CHECK (source_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'POST_COMMENT'));

-- The author id and spoiler gate still control access to a discussion after its first message is gone.
-- Lock in the same order as a reply writer. A missing source only withdraws the attachment, not the caption.
CREATE OR REPLACE FUNCTION social_withdraw_post(target bigint, detach boolean) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    original social_post%ROWTYPE;
    keep_caption boolean;
BEGIN
    SELECT * INTO original FROM social_post WHERE id = target AND deleted_at IS NULL FOR UPDATE;
    IF NOT FOUND THEN
        RETURN;
    END IF;
    keep_caption := detach AND nullif(btrim(original.body), '') IS NOT NULL;
    IF NOT keep_caption THEN
        DELETE FROM comment_mention WHERE source_kind = 'POST' AND source_id = target;
    END IF;
    IF NOT keep_caption AND NOT EXISTS (SELECT 1 FROM social_reply WHERE post_id = target AND deleted_at IS NULL) THEN
        DELETE FROM social_reply WHERE post_id = target;
        DELETE FROM social_post WHERE id = target;
        RETURN;
    END IF;

    UPDATE social_post SET
        kind = 'NOTE', removed_attachment = CASE WHEN detach THEN original.kind END,
        is_spoiler = social_post_marked(original.is_spoiler,
            (SELECT is_spoiler FROM passage_annotation WHERE id = original.quote_id),
            (SELECT spoiler FROM review WHERE id = original.review_id)),
        quote_id = NULL, review_id = NULL, rating = NULL,
        gif_url = NULL, gif_preview_url = NULL, gif_id = NULL, gif_width = NULL, gif_height = NULL,
        body = CASE WHEN keep_caption THEN original.body END,
        deleted_at = CASE WHEN NOT keep_caption THEN now() END
    WHERE id = target;
    UPDATE social_preference SET pinned_post_id = NULL WHERE user_id = original.author_id AND pinned_post_id = target;
    IF NOT keep_caption THEN
        DELETE FROM social_reaction WHERE post_id = target;
        UPDATE social_media SET post_id = NULL WHERE post_id = target;
        UPDATE social_post_receipt SET post_id = NULL WHERE post_id = target;
    END IF;
END
$$;

-- Limit the working set to ids and dates. For a single gesture only its target and root need checking.
CREATE OR REPLACE FUNCTION social_discussion(viewer bigint, post bigint, focus bigint DEFAULT NULL, deliberate boolean DEFAULT false)
RETURNS TABLE(id bigint, parent_id bigint, published_at timestamptz)
LANGUAGE sql STABLE AS $$
    WITH allowed AS MATERIALIZED (
        SELECT r.id, r.parent_id, r.published_at, r.deleted_at
        FROM social_reply r
        WHERE r.post_id = post
            AND (focus IS NULL OR r.id IN (focus, (SELECT x.parent_id FROM social_reply x WHERE x.id = focus)))
            AND r.author_id NOT IN (SELECT member_id FROM social_restrictions_for(viewer) WHERE NOT deliberate OR blocked)
            AND (r.hidden_at IS NULL OR r.author_id = viewer)
            AND (NOT r.legacy_private OR social_in_audience(viewer, r.author_id))
            AND (deliberate OR r.id NOT IN (
                SELECT reply_id FROM social_report WHERE reporter_id = viewer AND kind = 'REPLY' AND reply_id IS NOT NULL)))
    SELECT a.id, a.parent_id, a.published_at FROM allowed a
    WHERE a.deleted_at IS NULL AND (a.parent_id IS NULL OR a.parent_id IN (SELECT root.id FROM allowed root WHERE root.parent_id IS NULL))
$$;

-- A removed root anchors its replies, but its audience, blocks and reports still apply to the whole thread.
CREATE OR REPLACE FUNCTION social_reply_visible(viewer bigint, entry social_reply, reporting boolean DEFAULT false)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT FROM social_discussion(viewer, entry.post_id, entry.id, reporting) r WHERE r.id = entry.id)
$$;

-- Only readers with at least one visible reply can still see the placeholder for a withdrawn thread.
CREATE OR REPLACE FUNCTION social_post_listed(viewer bigint, entry social_post) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT social_post_allowed(viewer, entry)
        AND (entry.deleted_at IS NULL OR EXISTS (
            SELECT FROM social_discussion(viewer, entry.id)))
$$;

-- A direct visit can open a muted profile. Automatic surfaces also respect mutes of the post author.
CREATE OR REPLACE FUNCTION social_post_access(viewer bigint, entry social_post, deliberate boolean)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT social_post_listed(viewer, entry)
        AND CASE WHEN deliberate AND EXISTS (SELECT FROM users WHERE id = entry.author_id AND deleted_at IS NULL)
            THEN social_can_visit(viewer, entry.author_id) ELSE social_can_read(viewer, entry.author_id) END
$$;

CREATE OR REPLACE FUNCTION social_comment_access(viewer bigint, message bigint, deliberate boolean)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT FROM social_reply r JOIN social_post p ON p.id = r.post_id
        WHERE r.id = message AND social_post_access(viewer, p, deliberate) AND social_reply_visible(viewer, r, deliberate))
$$;

-- The author of a live comment and the one of the thread it stands in: a discussion shows it to who sees them both.
CREATE OR REPLACE FUNCTION comment_authors(source text, message bigint) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT unnest(ARRAY[c.user_id, root.user_id]) FROM chapter_comment c LEFT JOIN chapter_comment root ON root.id = c.parent_id
    WHERE source = 'CHAPTER_COMMENT' AND c.id = message AND c.deleted_at IS NULL
    UNION ALL
    SELECT unnest(ARRAY[a.user_id, root.user_id]) FROM passage_annotation a LEFT JOIN passage_annotation root ON root.id = a.parent_id
    WHERE source = 'PASSAGE_COMMENT' AND a.id = message AND a.deleted_at IS NULL AND a.kind = 'COMMENT'
        AND NOT a.is_private
    UNION ALL
    SELECT unnest(ARRAY[r.author_id, root.author_id]) FROM social_reply r LEFT JOIN social_reply root ON root.id = r.parent_id
    WHERE source = 'POST_COMMENT' AND r.id = message AND r.deleted_at IS NULL
$$;

-- A reported comment leaves the reader who reported it, as a reported post does, and takes the thread it opened along.
CREATE OR REPLACE FUNCTION comment_reported(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM social_report WHERE reporter_id = viewer AND kind = CASE WHEN source = 'POST_COMMENT' THEN 'REPLY' ELSE source END
        AND target_id IN (message, CASE source
            WHEN 'POST_COMMENT' THEN (SELECT parent_id FROM social_reply WHERE id = message)
            WHEN 'CHAPTER_COMMENT' THEN (SELECT parent_id FROM chapter_comment WHERE id = message)
            WHEN 'PASSAGE_COMMENT' THEN (SELECT parent_id FROM passage_annotation WHERE id = message) END))
$$;

-- What shows by itself leaves out blocks, the viewer's own mutes and what they reported; nothing for a comment that is
-- gone.
CREATE OR REPLACE FUNCTION comment_can_read(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN source = 'POST_COMMENT' THEN social_comment_access(viewer, message, false)
        ELSE coalesce(bool_and(NOT social_hidden(viewer, author)), false) AND NOT comment_reported(viewer, source, message) END
    FROM comment_authors(source, message) author
$$;

-- A deliberate gesture, such as a reply, a reaction or a report, stops at a block only: a mute limits nothing.
CREATE OR REPLACE FUNCTION comment_can_visit(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN source = 'POST_COMMENT' THEN social_comment_access(viewer, message, true)
        ELSE coalesce(bool_and(NOT social_blocked(viewer, author)), false) END
    FROM comment_authors(source, message) author
$$;

-- An excerpt belongs to one message. The root never contributes words or a mark to a reply.
CREATE OR REPLACE FUNCTION comment_marked(source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(CASE source
        WHEN 'POST_COMMENT' THEN (SELECT spoiler FROM social_reply WHERE id = message)
        WHEN 'CHAPTER_COMMENT' THEN (SELECT spoiler FROM chapter_comment WHERE id = message)
        WHEN 'PASSAGE_COMMENT' THEN (SELECT spoiler FROM passage_annotation WHERE id = message)
        END, false)
$$;

-- The bell leaves out the members its owner hides, what they reported, and the whole threads these opened, as the
-- discussion does. A line whose comment is gone keeps the test on its actor alone.
CREATE OR REPLACE FUNCTION notification_visible(recipient bigint, actor bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(recipient, actor)
        AND (source IS DISTINCT FROM 'POST_COMMENT' OR social_comment_access(recipient, message, false))
        AND NOT EXISTS (SELECT 1 FROM comment_authors(source, message) author WHERE social_hidden(recipient, author))
        AND NOT comment_reported(recipient, source, message)
$$;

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
    WHERE p.id = n.post_id AND (r.id IS NOT NULL OR n.kind IN ('FOLLOWED_POST', 'POST_MENTION'))
        AND spoiler_excerpt_open(n.user_id, coalesce(r.author_id, p.author_id), p.chapter_id,
            CASE WHEN r.id IS NULL THEN social_post_marked(p.is_spoiler, q.spoiler, v.spoiler) ELSE r.spoiler END)
$$;

-- A member contributes once even with several emoji and a positive vote on the same comment.
CREATE OR REPLACE FUNCTION social_comment_contributors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT u.id FROM users u JOIN (
        SELECT user_id FROM comment_reaction WHERE source_kind = 'POST_COMMENT' AND source_id = n.reply_id
        UNION SELECT user_id FROM comment_vote WHERE source_kind = 'POST_COMMENT' AND source_id = n.reply_id AND value > 0
    ) actors ON actors.user_id = u.id
    WHERE u.deleted_at IS NULL AND u.id <> n.user_id
$$;

CREATE OR REPLACE FUNCTION social_comment_reactors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT actor FROM social_comment_contributors(n) actor WHERE NOT social_hidden(n.user_id, actor)
$$;

CREATE OR REPLACE FUNCTION social_notice_visible(n social_notice) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN n.reply_id IS NOT NULL AND EXISTS (
            SELECT FROM social_reply r JOIN social_reply root ON root.id = r.parent_id
            WHERE r.id = n.reply_id AND root.hidden_at IS NOT NULL) THEN false
        WHEN n.kind IN ('FOLLOWED_POST', 'FOLLOWED_REPLY', 'POST_MENTION') THEN
            social_publication_visible(n.user_id, n.actor_id, n.post_id, n.reply_id, n.review_id)
        WHEN n.reply_id IS NOT NULL THEN
            social_comment_access(n.user_id, n.reply_id, false)
            AND EXISTS (SELECT FROM social_reply r JOIN social_post p ON p.id = r.post_id
                WHERE r.id = n.reply_id AND p.id = n.post_id AND p.hidden_at IS NULL AND r.hidden_at IS NULL)
            AND CASE WHEN n.kind = 'POST_COMMENT_REACTION' THEN EXISTS (SELECT FROM social_comment_reactors(n))
                     ELSE NOT social_hidden(n.user_id, n.actor_id) END
            AND (n.kind <> 'POST_COMMENT_MENTION' OR EXISTS (
                SELECT FROM comment_mention WHERE source_kind = 'POST_COMMENT' AND source_id = n.reply_id AND mentioned_user_id = n.user_id))
        WHEN n.conversation_id IS NOT NULL THEN NOT social_blocked(n.user_id, n.actor_id)
            AND EXISTS (SELECT 1 FROM dm_member d WHERE d.user_id = n.user_id AND d.conversation_id = n.conversation_id
                        AND d.state = 'ACTIVE' AND NOT d.muted)
            AND (n.message_id IS NULL OR EXISTS (SELECT 1 FROM dm_message m JOIN dm_reaction r ON r.message_id = m.id
                WHERE m.id = n.message_id AND r.user_id = n.actor_id AND m.removed_at IS NULL
                    AND NOT EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = m.id AND h.user_id = n.user_id)))
        ELSE (CASE WHEN n.kind = 'POST_LIKE' THEN EXISTS (SELECT FROM social_like_actors(n))
                   ELSE NOT social_hidden(n.user_id, n.actor_id) END)
            AND (n.post_id IS NULL OR EXISTS (SELECT 1 FROM social_post p WHERE p.id = n.post_id
                AND social_post_listed(n.user_id, p) AND (n.kind <> 'POST_LIKE' OR p.deleted_at IS NULL)))
        END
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
    SELECT 'REPLY', y.id, y.author_id, y.published_at AT TIME ZONE 'UTC', NULL, NULL, NULL, y.body, y.spoiler, NULL,
        y.hidden_at IS NOT NULL
    FROM social_reply y WHERE y.deleted_at IS NULL
) said
JOIN users u ON u.id = said.user_id AND u.deleted_at IS NULL
LEFT JOIN novels n ON n.id = said.novel_id;

COMMIT;
