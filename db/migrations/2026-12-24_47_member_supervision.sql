BEGIN;
SET LOCAL lock_timeout = '10s';

-- The accounts of the team and its friends, which the figures of the admin space can leave out.
ALTER TABLE users ADD COLUMN IF NOT EXISTS team boolean NOT NULL DEFAULT false;

-- A suspended member still reads, and publishes nothing until the end. One without an end is final.
CREATE TABLE IF NOT EXISTS member_suspension (
    id           bigserial PRIMARY KEY,
    user_id      bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    reason_code  varchar(16) NOT NULL
                 CHECK (reason_code IN ('SPOILER', 'HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'OTHER', 'IMPERSONATION')),
    started_at   timestamptz NOT NULL DEFAULT now(),
    ends_at      timestamptz CHECK (ends_at > started_at),
    lifted_at    timestamptz
);
CREATE INDEX IF NOT EXISTS member_suspension_user_idx ON member_suspension (user_id) WHERE lifted_at IS NULL;

COMMIT;
