BEGIN;
SET LOCAL lock_timeout = '10s';

-- Set beside deleted_at on a comment a moderator hides: readers find it withdrawn, and the team can bring it back, unlike
-- one its author withdrew.
ALTER TABLE chapter_comment ADD COLUMN IF NOT EXISTS hidden_at timestamptz;
ALTER TABLE passage_annotation ADD COLUMN IF NOT EXISTS hidden_at timestamptz;

-- A review a moderator hides keeps its rating: its text moves here, out of every reading of the review.
ALTER TABLE review ADD COLUMN IF NOT EXISTS hidden_at timestamptz;
ALTER TABLE review ADD COLUMN IF NOT EXISTS hidden_body text;

-- A hidden reply is read by its author alone, as a hidden post is.
ALTER TABLE social_reply ADD COLUMN IF NOT EXISTS hidden_at timestamptz;

CREATE OR REPLACE FUNCTION social_reply_visible(viewer bigint, entry social_reply, reporting boolean DEFAULT false)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT NOT CASE WHEN reporting THEN social_blocked(viewer, entry.author_id) ELSE social_hidden(viewer, entry.author_id) END
        AND (entry.hidden_at IS NULL OR entry.author_id = viewer)
        AND (NOT entry.legacy_private OR social_in_audience(viewer, entry.author_id))
        AND (reporting OR NOT EXISTS (
            SELECT 1 FROM social_report WHERE reporter_id = viewer AND reply_id = entry.id AND kind = 'REPLY'))
$$;

-- What the team did, for its log, for the author it tells and to undo it. before_state holds what the action replaced.
CREATE TABLE IF NOT EXISTS moderation_action (
    id            bigserial PRIMARY KEY,
    kind          varchar(24) NOT NULL CHECK (kind IN ('DISMISSED', 'MARKED_SPOILER', 'HID_MESSAGE', 'HID_UNTIL_CHAPTER',
                      'CLEARED_PROFILE', 'WARNED', 'SUSPENDED', 'LIFTED_SUSPENSION', 'RENAMED', 'RESET_PASSWORD')),
    member_id     bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    admin_id      bigint REFERENCES users ON DELETE SET NULL,
    target_kind   varchar(24),
    target_id     bigint,
    reason_code   varchar(16)
                  CHECK (reason_code IN ('SPOILER', 'HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'OTHER', 'IMPERSONATION')),
    detail        varchar(255),
    before_state  jsonb,
    suspension_id bigint REFERENCES member_suspension ON DELETE SET NULL,
    message       varchar(1000),
    done_at       timestamptz NOT NULL DEFAULT now(),
    undone_at     timestamptz,
    mailed_at     timestamptz
);
CREATE INDEX IF NOT EXISTS moderation_action_member_idx ON moderation_action (member_id, id DESC);
CREATE INDEX IF NOT EXISTS moderation_action_unmailed_idx ON moderation_action (done_at)
    WHERE message IS NOT NULL AND mailed_at IS NULL AND undone_at IS NULL;

COMMIT;
