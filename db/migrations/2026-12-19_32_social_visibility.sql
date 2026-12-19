BEGIN;
SET LOCAL lock_timeout = '10s';

-- Mark only replies whose audience was private at the transition, including closed private accounts.
-- An older API still writing during rollout omits the column and must keep the original privacy check.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT FROM pg_attribute WHERE attrelid = 'social_reply'::regclass
            AND attname = 'legacy_private' AND NOT attisdropped
    ) THEN
        ALTER TABLE social_reply ADD COLUMN legacy_private boolean NOT NULL DEFAULT false;
        UPDATE social_reply r SET legacy_private = true
            FROM social_preference p WHERE p.user_id = r.author_id AND p.private_profile;
        ALTER TABLE social_reply ALTER COLUMN legacy_private SET DEFAULT true;
    END IF;
END
$$;

-- Preserve case for word boundaries in handles such as BookReader before folding for comparisons.
CREATE OR REPLACE FUNCTION search_plain(value text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE AS $$
    SELECT regexp_replace(normalize(value, NFD), U&'[\0300-\036f]', '', 'g')
$$;

CREATE OR REPLACE FUNCTION search_fold(value text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE AS $$
    SELECT lower(search_plain(value))
$$;

-- A report belongs to moderation. Only blocks and the viewer's own mutes hide people from automatic views.
CREATE OR REPLACE FUNCTION social_restrictions_for(viewer bigint) RETURNS TABLE(member_id bigint, blocked boolean)
LANGUAGE sql STABLE AS $$
    SELECT r.member_id, r.kind = 'BLOCK' FROM social_restriction r WHERE r.owner_id = viewer
    UNION ALL
    SELECT r.owner_id, true FROM social_restriction r WHERE r.member_id = viewer AND r.kind = 'BLOCK'
$$;

CREATE OR REPLACE FUNCTION social_blocked(viewer bigint, member bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM social_restrictions_for(viewer) r WHERE r.member_id = member AND r.blocked)
$$;

CREATE OR REPLACE FUNCTION social_hidden(viewer bigint, member bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM social_restrictions_for(viewer) r WHERE r.member_id = member)
$$;

CREATE OR REPLACE FUNCTION social_muted(viewer bigint, member bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM social_restrictions_for(viewer) r WHERE r.member_id = member AND NOT r.blocked)
$$;

-- Profile privacy alone, for queries that already enforce the viewer's personal restrictions.
CREATE OR REPLACE FUNCTION social_in_audience(viewer bigint, member bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT viewer = member
        OR NOT EXISTS (SELECT 1 FROM social_preference WHERE user_id = member AND private_profile)
        OR EXISTS (SELECT 1 FROM social_follow WHERE follower_id = viewer AND followed_id = member AND status = 'FOLLOWING')
        OR EXISTS (SELECT 1 FROM social_retained_reader WHERE author_id = member AND viewer_id = viewer)
$$;

-- An intentional visit respects privacy and blocks, even when the profile is muted.
CREATE OR REPLACE FUNCTION social_can_visit(viewer bigint, member bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_blocked(viewer, member) AND social_in_audience(viewer, member)
$$;

-- Retain the automatic visibility rule used for feeds and replies by the previous API during rollout or rollback.
CREATE OR REPLACE FUNCTION social_can_read(viewer bigint, member bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(viewer, member) AND social_in_audience(viewer, member)
$$;

-- Check the post's audience first. New replies inherit it. Retrying a report can still find the reported reply.
CREATE OR REPLACE FUNCTION social_reply_visible(viewer bigint, entry social_reply, reporting boolean DEFAULT false)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(viewer, entry.author_id)
        AND (NOT entry.legacy_private OR social_in_audience(viewer, entry.author_id))
        AND (reporting OR NOT EXISTS (
            SELECT 1 FROM social_report WHERE reporter_id = viewer AND reply_id = entry.id AND kind = 'REPLY'))
$$;

-- Within an author's audience, apply the same moderation and personal restrictions to a post and its replies.
CREATE OR REPLACE FUNCTION social_post_allowed(viewer bigint, entry social_post) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT (entry.hidden_at IS NULL OR entry.author_id = viewer)
        AND NOT EXISTS (SELECT 1 FROM social_report WHERE reporter_id = viewer AND post_id = entry.id AND kind = 'POST')
        AND NOT EXISTS (SELECT 1 FROM social_hidden_post WHERE owner_id = viewer AND post_id = entry.id)
$$;

-- Only readers with at least one visible reply can still see the placeholder for a withdrawn thread.
CREATE OR REPLACE FUNCTION social_post_listed(viewer bigint, entry social_post) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT social_post_allowed(viewer, entry)
        AND (entry.deleted_at IS NULL OR EXISTS (
            SELECT 1 FROM social_reply r WHERE r.post_id = entry.id AND social_reply_visible(viewer, r)))
$$;

COMMIT;
