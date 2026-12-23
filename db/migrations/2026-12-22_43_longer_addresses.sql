BEGIN;
SET LOCAL lock_timeout = '10s';

-- A site that writes a title in another script gives nine characters to each of its letters, so that the address of a
-- chapter passes 512 characters, and the one of a cover 255. A longer varchar rewrites neither the table nor its
-- indexes. The API bounds the address of a chapter in bytes, below what the index that finds it by its address holds.
ALTER TABLE member_chapter ALTER COLUMN address TYPE varchar(2000);
ALTER TABLE novels ALTER COLUMN cover_image_url TYPE varchar(500);

COMMIT;
