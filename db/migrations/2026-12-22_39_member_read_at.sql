BEGIN;
SET LOCAL lock_timeout = '10s';

-- When a member read a chapter, for the stats, the suggestions of readers and the novels in common: its last finish, else
-- its last reading. A clear of the history takes that reading away, not the position it reached, whose date then stands
-- for it: the time of the clear is not one. Else, once read, the time it was marked so. A chapter cleared before it was
-- scrolled has no date.
CREATE OR REPLACE FUNCTION member_read_at(reading member_chapter) RETURNS timestamptz
LANGUAGE sql IMMUTABLE AS $$
    SELECT coalesce(reading.finished_at, reading.last_read_at,
        CASE WHEN reading.block > 0 OR reading.block_offset > 0
            THEN to_timestamp(reading.position_changed_at / 1000.0) END,
        CASE WHEN reading.read THEN to_timestamp(reading.read_changed_at / 1000.0) END)
$$;

COMMIT;
