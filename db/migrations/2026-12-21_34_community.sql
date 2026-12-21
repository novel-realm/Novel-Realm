BEGIN;
SET LOCAL lock_timeout = '10s';

ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS terms_version integer NOT NULL DEFAULT 1;

CREATE TABLE IF NOT EXISTS community_usage (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    action varchar(32) NOT NULL,
    resets_at timestamptz NOT NULL,
    used integer NOT NULL,
    PRIMARY KEY (user_id, action)
);

-- Keep the existing visibility predicates while consolidating all reports on a durable target key.
ALTER TABLE social_report
    DROP CONSTRAINT IF EXISTS social_report_kind_check,
    DROP CONSTRAINT IF EXISTS social_report_reason_code_check,
    ALTER COLUMN kind TYPE varchar(24),
    ADD COLUMN IF NOT EXISTS target_id bigint,
    ADD COLUMN IF NOT EXISTS conversation_id bigint,
    ADD COLUMN IF NOT EXISTS legacy_dm_id bigint,
    ADD COLUMN IF NOT EXISTS evidence jsonb,
    ADD COLUMN IF NOT EXISTS expired_at timestamptz;
ALTER TABLE social_report ADD CONSTRAINT social_report_kind_check CHECK (
    kind IN ('MEMBER','POST','REPLY','CHAPTER_COMMENT','PASSAGE_COMMENT','REVIEW','MESSAGE','CONVERSATION')
);
ALTER TABLE social_report ADD CONSTRAINT social_report_reason_code_check CHECK (
    reason_code IN ('SPOILER','HARASSMENT','INAPPROPRIATE','SPAM','OTHER','IMPERSONATION')
);
UPDATE social_report SET target_id = CASE kind
    WHEN 'MEMBER' THEN member_id WHEN 'POST' THEN coalesce(post_id, -id) WHEN 'REPLY' THEN coalesce(reply_id, -id) END
WHERE target_id IS NULL;

-- An earlier report has no historical snapshot. Do not misrepresent today's content as the original.
DO $$
BEGIN
    IF to_regclass('dm_report') IS NOT NULL THEN
        LOCK TABLE dm_report IN ACCESS EXCLUSIVE MODE;
        PERFORM setval(pg_get_serial_sequence('social_report','id'),
            greatest((SELECT last_value FROM social_report_id_seq), coalesce((SELECT max(id) FROM dm_report), 1)));
        INSERT INTO social_report(reporter_id, member_id, kind, target_id, conversation_id, legacy_dm_id, reason, created_at, reviewed_at)
        SELECT r.reporter_id, CASE WHEN d.direct_low = r.reporter_id THEN d.direct_high ELSE d.direct_low END,
            CASE WHEN r.message_id IS NULL THEN 'CONVERSATION' ELSE 'MESSAGE' END,
            coalesce(r.message_id, r.conversation_id), r.conversation_id, r.id, r.reason, r.created_at, r.reviewed_at
        FROM dm_report r JOIN dm_conversation d ON d.id = r.conversation_id;
        IF (SELECT count(*) FROM dm_report) <> (SELECT count(*) FROM social_report WHERE legacy_dm_id IS NOT NULL) THEN
            RAISE EXCEPTION 'Incomplete message report migration';
        END IF;
        DROP TABLE dm_report;
    END IF;
END $$;

ALTER TABLE social_report ALTER COLUMN target_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS report_one_per_reader ON social_report (reporter_id, kind, target_id);
CREATE INDEX IF NOT EXISTS report_case ON social_report(kind, target_id, id DESC);
CREATE INDEX IF NOT EXISTS report_pending ON social_report(id DESC) WHERE reviewed_at IS NULL;
CREATE INDEX IF NOT EXISTS report_retention ON social_report(coalesce(reviewed_at, created_at)) WHERE expired_at IS NULL;

-- A private copy is shared only by reports of the same immutable URL.
CREATE TABLE IF NOT EXISTS report_image (
    source varchar(512) PRIMARY KEY,
    jpeg bytea NOT NULL
);
CREATE TABLE IF NOT EXISTS report_attachment (
    report_id bigint NOT NULL REFERENCES social_report ON DELETE CASCADE,
    source varchar(512) NOT NULL REFERENCES report_image ON DELETE RESTRICT,
    position smallint NOT NULL,
    PRIMARY KEY (report_id, position)
);
CREATE INDEX IF NOT EXISTS report_attachment_source ON report_attachment(source);

COMMIT;
