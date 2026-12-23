BEGIN;
SET LOCAL lock_timeout = '10s';
-- The strongest lock at once, which the index needs below: raising a weaker one deadlocks with a member's transaction
-- that read the members and writes them next, while the previous API still runs.
LOCK TABLE users IN ACCESS EXCLUSIVE MODE;

-- The API checked that a pseudo was free before it stored it, so that two registrations at the same moment both went
-- through, and it stored the spaces around a pseudo that its check left out. The index goes first: a replay of this file
-- can meet a pseudo an older API stored since.
DROP INDEX IF EXISTS users_pseudo_lower_key;

UPDATE users SET pseudo = regexp_replace(pseudo, '^\s+|\s+$', '', 'g') WHERE deleted_at IS NULL AND pseudo ~ '^\s|\s$';

-- The oldest account keeps the pseudo. Each later one takes the first free variant, name-2, name-3 and so on, as a first
-- Google sign-in does, cut to the 30 characters a pseudo may hold.
DO $$
DECLARE
    twin record;
    variant text;
    suffix integer;
BEGIN
    FOR twin IN
        SELECT u.id, u.pseudo FROM users u
        WHERE u.deleted_at IS NULL AND EXISTS (
            SELECT 1 FROM users older WHERE older.deleted_at IS NULL AND lower(older.pseudo) = lower(u.pseudo) AND older.id < u.id)
        ORDER BY u.id
    LOOP
        suffix := 2;
        LOOP
            variant := left(twin.pseudo, 29 - length(suffix::text)) || '-' || suffix;
            EXIT WHEN NOT EXISTS (SELECT 1 FROM users WHERE lower(pseudo) = lower(variant));
            suffix := suffix + 1;
        END LOOP;

        UPDATE users SET pseudo = variant, updated_at = now() WHERE id = twin.id;
        RAISE NOTICE 'Member % shared the pseudo % and now goes by %', twin.id, twin.pseudo, variant;
    END LOOP;
END $$;

CREATE UNIQUE INDEX users_pseudo_lower_key ON users (lower(pseudo)) WHERE deleted_at IS NULL;

COMMIT;
