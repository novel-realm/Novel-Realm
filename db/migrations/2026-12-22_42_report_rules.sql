BEGIN;
SET LOCAL lock_timeout = '10s';

-- Check the post's audience first. New replies inherit it. Reporting is a deliberate gesture, which stops at a block and
-- not at a mute, and a retry can still find the reported reply.
CREATE OR REPLACE FUNCTION social_reply_visible(viewer bigint, entry social_reply, reporting boolean DEFAULT false)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT NOT CASE WHEN reporting THEN social_blocked(viewer, entry.author_id) ELSE social_hidden(viewer, entry.author_id) END
        AND (NOT entry.legacy_private OR social_in_audience(viewer, entry.author_id))
        AND (reporting OR NOT EXISTS (
            SELECT 1 FROM social_report WHERE reporter_id = viewer AND reply_id = entry.id AND kind = 'REPLY'))
$$;

-- A report of a message stored the code of its reason a second time as the words of the reader, and its expiry wrote
-- OTHER there. The code stands alone, as in every other report, and the words are left to what a reader wrote.
UPDATE social_report SET reason_code = coalesce(reason_code, reason), reason = NULL
WHERE conversation_id IS NOT NULL AND reason IN ('HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'OTHER')
    AND (reason_code IS NULL OR reason_code = reason OR expired_at IS NOT NULL);

COMMIT;
