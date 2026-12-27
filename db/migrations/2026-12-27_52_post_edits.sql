BEGIN;
SET LOCAL lock_timeout = '10s';

ALTER TABLE passage_annotation ADD COLUMN IF NOT EXISTS edited boolean NOT NULL DEFAULT false;

ALTER TABLE social_post
    ADD COLUMN IF NOT EXISTS gif_url varchar(500),
    ADD COLUMN IF NOT EXISTS gif_preview_url varchar(500),
    ADD COLUMN IF NOT EXISTS gif_id varchar(100),
    ADD COLUMN IF NOT EXISTS gif_width integer CHECK (gif_width >= 0),
    ADD COLUMN IF NOT EXISTS gif_height integer CHECK (gif_height >= 0),
    ADD COLUMN IF NOT EXISTS updated_at timestamptz,
    ADD COLUMN IF NOT EXISTS moderator_anchored boolean NOT NULL DEFAULT false,
    DROP CONSTRAINT IF EXISTS social_post_gif_check,
    ADD CONSTRAINT social_post_gif_check CHECK (
        (gif_url IS NULL AND num_nonnulls(gif_preview_url, gif_id, gif_width, gif_height) = 0)
        OR (gif_url IS NOT NULL AND gif_preview_url IS NOT NULL AND kind = 'NOTE' AND deleted_at IS NULL));

UPDATE social_post p SET moderator_anchored = true
WHERE NOT p.moderator_anchored AND p.chapter_id IS NOT NULL AND EXISTS (
    SELECT FROM moderation_action WHERE target_kind = 'POST' AND target_id = p.id
        AND kind = 'HID_UNTIL_CHAPTER' AND undone_at IS NULL
);

COMMIT;
