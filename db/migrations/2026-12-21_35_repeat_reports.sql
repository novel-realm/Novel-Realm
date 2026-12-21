BEGIN;
SET LOCAL lock_timeout = '10s';

-- A reader has one open report per target, and may report it again once that one is reviewed or expired. The index keeps
-- its name because every deployment replays the previous migration, whose CREATE UNIQUE INDEX IF NOT EXISTS would
-- otherwise bring the unconditional index back, and fail as soon as a reader has reported a target twice.
DROP INDEX IF EXISTS report_one_per_reader;
CREATE UNIQUE INDEX report_one_per_reader ON social_report (reporter_id, kind, target_id)
    WHERE reviewed_at IS NULL AND expired_at IS NULL;

-- The older indexes held the same limit for good. What a reader reported stays hidden from them: those lookups count
-- settled reports too, so they keep an index of their own.
DROP INDEX IF EXISTS social_report_member, social_report_post, social_report_reply;
CREATE INDEX IF NOT EXISTS report_reader_post ON social_report (reporter_id, post_id) WHERE kind = 'POST';
CREATE INDEX IF NOT EXISTS report_reader_reply ON social_report (reporter_id, reply_id) WHERE kind = 'REPLY';

COMMIT;
