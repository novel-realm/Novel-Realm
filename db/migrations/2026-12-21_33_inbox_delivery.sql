BEGIN;
SET LOCAL lock_timeout = '10s';

ALTER TABLE push_device ADD COLUMN IF NOT EXISTS direct_enabled boolean NOT NULL DEFAULT true;
ALTER TABLE push_device ADD COLUMN IF NOT EXISTS disabled_kinds varchar(512);

-- An unread reminder belongs in the inbox, but must never trigger delivery a second time.
ALTER TABLE notification ADD COLUMN IF NOT EXISTS reminder boolean NOT NULL DEFAULT false;
ALTER TABLE social_notice
    ALTER COLUMN follow_id DROP NOT NULL,
    DROP CONSTRAINT IF EXISTS social_notice_kind_check,
    ADD COLUMN IF NOT EXISTS post_id bigint REFERENCES social_post ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS reply_id bigint REFERENCES social_reply ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS conversation_id bigint REFERENCES dm_conversation ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS message_id bigint REFERENCES dm_message ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS reminder boolean NOT NULL DEFAULT false;

ALTER TABLE social_notice ADD CONSTRAINT social_notice_kind_check CHECK (
    CASE kind
        WHEN 'POST_REPLY' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_LIKE' THEN post_id IS NOT NULL
        WHEN 'DM_REACTION' THEN conversation_id IS NOT NULL AND message_id IS NOT NULL
        WHEN 'DM_ACCEPTED' THEN conversation_id IS NOT NULL
        ELSE kind IN ('NEW_FOLLOWER','FOLLOW_REQUEST','FOLLOW_REQUEST_ACCEPTED') AND follow_id IS NOT NULL
    END
);

CREATE INDEX IF NOT EXISTS social_notice_unread ON social_notice (user_id, seq) WHERE NOT is_read;
CREATE INDEX IF NOT EXISTS social_notice_post ON social_notice (post_id) WHERE post_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS social_notice_conversation ON social_notice (conversation_id) WHERE conversation_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_reply ON social_notice (reply_id) WHERE reply_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_message ON social_notice (message_id) WHERE message_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_like ON social_notice (post_id) WHERE kind = 'POST_LIKE' AND NOT is_read AND NOT reminder;

-- A reaction belongs to exactly one alert group. Removing it also removes its contribution to that group.
ALTER TABLE social_reaction ADD COLUMN IF NOT EXISTS notice_id bigint REFERENCES social_notice ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS social_reaction_notice ON social_reaction (notice_id, user_id) WHERE notice_id IS NOT NULL;

-- A follow edge is deleted on unfollow. The alert window must survive that deletion.
CREATE TABLE IF NOT EXISTS social_follow_alert (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    actor_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    kind varchar(24) NOT NULL,
    sent_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (user_id, actor_id, kind)
);

CREATE INDEX IF NOT EXISTS social_follow_alert_expiry ON social_follow_alert (sent_at);

CREATE OR REPLACE FUNCTION social_like_actors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT r.user_id FROM social_reaction r JOIN users u ON u.id = r.user_id
    WHERE r.notice_id = n.id AND u.deleted_at IS NULL AND NOT social_hidden(n.user_id, r.user_id)
$$;

CREATE OR REPLACE FUNCTION social_notice_visible(n social_notice) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE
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
            AND (n.reply_id IS NULL OR EXISTS (SELECT 1 FROM social_reply r WHERE r.id = n.reply_id
                AND social_reply_visible(n.user_id, r)))
        END
$$;
COMMIT;
