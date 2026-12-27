BEGIN;
SET LOCAL lock_timeout = '10s';

-- A delayed publication must never reach a later follow or a request accepted in the meantime.
ALTER TABLE social_follow
    ADD COLUMN IF NOT EXISTS alerts varchar(17) NOT NULL DEFAULT 'POSTS'
        CHECK (alerts IN ('POSTS', 'POSTS_AND_REPLIES', 'REVIEWS', 'OFF')),
    ADD COLUMN IF NOT EXISTS alerts_since timestamptz NOT NULL DEFAULT now();
ALTER TABLE social_follow ALTER COLUMN alerts_since SET DEFAULT clock_timestamp();

ALTER TABLE social_notice
    ADD COLUMN IF NOT EXISTS review_id bigint REFERENCES review ON DELETE CASCADE,
    DROP CONSTRAINT IF EXISTS social_notice_kind_check,
    DROP CONSTRAINT IF EXISTS social_notice_follow_id_kind_key;
DROP INDEX IF EXISTS social_notice_reply;

ALTER TABLE social_notice ADD CONSTRAINT social_notice_kind_check CHECK (
    CASE kind
        WHEN 'FOLLOWED_POST' THEN follow_id IS NOT NULL AND num_nonnulls(post_id, review_id) = 1 AND reply_id IS NULL
        WHEN 'FOLLOWED_REPLY' THEN follow_id IS NOT NULL AND post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_MENTION' THEN post_id IS NOT NULL AND num_nonnulls(follow_id, review_id, reply_id) = 0
        WHEN 'POST_REPLY' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_COMMENT_REPLY' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_COMMENT_MENTION' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_COMMENT_REACTION' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_LIKE' THEN post_id IS NOT NULL
        WHEN 'DM_REACTION' THEN conversation_id IS NOT NULL AND message_id IS NOT NULL
        WHEN 'DM_ACCEPTED' THEN conversation_id IS NOT NULL
        ELSE kind IN ('NEW_FOLLOWER','FOLLOW_REQUEST','FOLLOW_REQUEST_ACCEPTED') AND follow_id IS NOT NULL
    END
);

CREATE UNIQUE INDEX IF NOT EXISTS social_notice_follow ON social_notice (follow_id, kind)
    WHERE kind IN ('NEW_FOLLOWER', 'FOLLOW_REQUEST', 'FOLLOW_REQUEST_ACCEPTED');
CREATE INDEX IF NOT EXISTS social_notice_subscription ON social_notice (follow_id) WHERE follow_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_recipient_reply ON social_notice (reply_id, user_id) WHERE reply_id IS NOT NULL;
-- The follower worker and a later mention may reach the same recipient in either order.
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_publication ON social_notice (post_id, user_id)
    WHERE kind IN ('FOLLOWED_POST', 'POST_MENTION');
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_review ON social_notice (review_id, user_id) WHERE review_id IS NOT NULL;

-- Publication notices use the same audience at insertion, in the inbox and on a retry.
CREATE OR REPLACE FUNCTION social_publication_visible(viewer bigint, actor bigint, post bigint, reply bigint, book_review bigint)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT viewer <> actor AND social_can_read(viewer, actor) AND NOT social_muted(actor, viewer)
        AND EXISTS (SELECT FROM users WHERE id = actor AND deleted_at IS NULL)
        AND CASE WHEN post IS NULL THEN
            EXISTS (SELECT FROM review v WHERE v.id = book_review AND v.user_id = actor
                AND NOT EXISTS (SELECT FROM social_report WHERE reporter_id = viewer AND kind = 'REVIEW' AND target_id = v.id))
        ELSE
            EXISTS (SELECT FROM social_post p JOIN users u ON u.id = p.author_id
                WHERE p.id = post AND u.deleted_at IS NULL AND p.deleted_at IS NULL AND p.author_id <> viewer
                    AND social_post_allowed(viewer, p)
                    AND (p.author_id = actor OR (social_can_read(viewer, p.author_id) AND NOT social_muted(p.author_id, viewer))))
            AND (reply IS NULL OR EXISTS (SELECT FROM social_reply r WHERE r.id = reply AND r.post_id = post
                AND r.author_id = actor AND social_reply_visible(viewer, r)))
        END
$$;

-- A preview has no reveal action. Even a reader past the chapter may only see their own marked words.
CREATE OR REPLACE FUNCTION spoiler_excerpt_open(viewer bigint, author bigint, chapter bigint, marked boolean)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT viewer = author OR (NOT marked AND spoiler_open(viewer, author, chapter))
$$;

COMMIT;
