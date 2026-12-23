BEGIN;
SET LOCAL lock_timeout = '10s';

-- A mention of a private message keeps the pseudo as it was typed, like comment_mention: the text still names the member
-- once they rename. The older mentions take the current pseudo, the one the app looked for in the text until now.
ALTER TABLE dm_mention ADD COLUMN IF NOT EXISTS handle varchar(255);
UPDATE dm_mention m SET handle = u.pseudo FROM users u WHERE u.id = m.user_id AND m.handle IS NULL;
ALTER TABLE dm_mention ALTER COLUMN handle SET NOT NULL;

COMMIT;
