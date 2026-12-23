BEGIN;
SET LOCAL lock_timeout = '10s';

-- A reaction or a vote for belongs to the line of the bell that announced it, as a like does: the line names and counts
-- the people still behind it, instead of adding one at each gesture.
ALTER TABLE comment_reaction ADD COLUMN IF NOT EXISTS notice_id bigint REFERENCES notification ON DELETE SET NULL;
ALTER TABLE comment_vote ADD COLUMN IF NOT EXISTS notice_id bigint REFERENCES notification ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS comment_reaction_notice ON comment_reaction (notice_id, user_id) WHERE notice_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS comment_vote_notice ON comment_vote (notice_id, user_id) WHERE notice_id IS NOT NULL;

-- What was put before this link joins the latest line of its comment. A line that has its people already is left alone.
WITH latest AS MATERIALIZED (
    SELECT DISTINCT ON (n.user_id, n.comment_kind, n.comment_id) n.id, n.user_id, n.comment_kind, n.comment_id
    FROM notification n WHERE n.type = 'REACTION'
    ORDER BY n.user_id, n.comment_kind, n.comment_id, n.seq DESC
), unlinked AS MATERIALIZED (
    SELECT * FROM latest l WHERE NOT EXISTS (SELECT 1 FROM comment_reaction r WHERE r.notice_id = l.id)
        AND NOT EXISTS (SELECT 1 FROM comment_vote v WHERE v.notice_id = l.id)
), reactions AS (
    UPDATE comment_reaction r SET notice_id = l.id FROM unlinked l
    WHERE r.notice_id IS NULL AND r.source_kind = l.comment_kind AND r.source_id = l.comment_id AND r.user_id <> l.user_id
)
UPDATE comment_vote v SET notice_id = l.id FROM unlinked l
WHERE v.notice_id IS NULL AND v.value > 0 AND v.source_kind = l.comment_kind AND v.source_id = l.comment_id
    AND v.user_id <> l.user_id;

-- The members a line of reactions stands for: those who left and those its recipient hides are not counted.
CREATE OR REPLACE FUNCTION notification_reactors(line bigint, recipient bigint) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT u.id FROM users u JOIN (
        SELECT r.user_id FROM comment_reaction r WHERE r.notice_id = line
        UNION SELECT v.user_id FROM comment_vote v WHERE v.notice_id = line AND v.value > 0) reactor ON reactor.user_id = u.id
    WHERE u.deleted_at IS NULL AND NOT social_hidden(recipient, u.id)
$$;

-- A line of reactions shows while one of its people does; any other line follows its actor.
CREATE OR REPLACE FUNCTION notification_listed(line bigint, recipient bigint, actor bigint, kind text, source text, message bigint)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN kind = 'REACTION'
        THEN EXISTS (SELECT 1 FROM notification_reactors(line, recipient) reactor
                     WHERE notification_visible(recipient, reactor, source, message))
        ELSE notification_visible(recipient, actor, source, message) END
$$;

COMMIT;
