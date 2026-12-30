BEGIN;
SET LOCAL lock_timeout = '10s';
SET CONSTRAINTS ALL IMMEDIATE;

-- source_id stays on the copy after the private annotation goes away.
CREATE TABLE IF NOT EXISTS quote_print (
    id bigserial PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    source_id bigint NOT NULL,
    quote_id bigint REFERENCES passage_annotation ON DELETE SET NULL CHECK (quote_id = source_id),
    quoted_text text NOT NULL,
    quoted_at timestamp NOT NULL,
    novel_id bigint NOT NULL,
    novel_title text NOT NULL,
    novel_author text,
    cover_url text,
    chapter_id bigint NOT NULL,
    chapter_number integer,
    chapter_title text,
    source_number numeric,
    block_index integer,
    text_hash varchar(32),
    prev_hash varchar(32),
    next_hash varchar(32),
    start_offset integer,
    end_offset integer,
    end_block_index integer,
    quote_range_hash varchar(32),
    spoiler boolean NOT NULL,
    design text CHECK (length(design) <= 8192),
    design_photo varchar(512),
    designed_at timestamptz,
    image_url varchar(512),
    width integer,
    height integer,
    recipe jsonb CHECK (octet_length(recipe::text) <= 16384),
    photo_url varchar(512),
    fingerprint varchar(64),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (num_nonnulls(image_url, width, height, recipe) IN (0, 4)),
    CHECK (width = 1080 AND height IN (1080, 1350, 1920)),
    UNIQUE (quote_id, fingerprint)
);
CREATE INDEX IF NOT EXISTS quote_print_owner ON quote_print (owner_id);
CREATE INDEX IF NOT EXISTS quote_print_created ON quote_print (created_at);

CREATE TABLE IF NOT EXISTS card_style (
    id bigserial PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    name varchar(24) NOT NULL CHECK (btrim(name) <> ''),
    look jsonb NOT NULL CHECK (octet_length(look::text) <= 8192),
    painting varchar(64),
    first boolean NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS card_style_owner ON card_style (owner_id);
CREATE UNIQUE INDEX IF NOT EXISTS card_style_first ON card_style (owner_id) WHERE first;

-- A spoiler is protection around the print. Changes to the mark stop here once the quote is deleted.
CREATE OR REPLACE FUNCTION quote_print_mark() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE quote_print SET spoiler = NEW.is_spoiler OR NEW.moderator_spoiler WHERE quote_id = NEW.id;
    RETURN NEW;
END
$$;
CREATE OR REPLACE TRIGGER quote_print_mark AFTER UPDATE OF is_spoiler, moderator_spoiler ON passage_annotation
    FOR EACH ROW WHEN (NEW.kind = 'QUOTE') EXECUTE FUNCTION quote_print_mark();

CREATE OR REPLACE FUNCTION capture_quote_print(source bigint, old_design text DEFAULT NULL,
        old_photo text DEFAULT NULL, saved timestamptz DEFAULT NULL, picture text DEFAULT NULL,
        pixels integer DEFAULT NULL, settings jsonb DEFAULT NULL, photo text DEFAULT NULL, digest text DEFAULT NULL)
RETURNS bigint LANGUAGE sql AS $$
    INSERT INTO quote_print (owner_id, source_id, quote_id, quoted_text, quoted_at,
        novel_id, novel_title, novel_author, cover_url, chapter_id, chapter_number, chapter_title, source_number,
        block_index, text_hash, prev_hash, next_hash, start_offset, end_offset, end_block_index, quote_range_hash,
        spoiler, design, design_photo, designed_at, image_url, width, height, recipe, photo_url, fingerprint)
    SELECT a.user_id, a.id, a.id, a.quoted_text, a.created_at,
        n.id, n.title, n.author, n.cover_image_url, c.id, c.chapter_number, c.title, c.source_number,
        a.block_index, a.text_hash, a.prev_hash, a.next_hash, a.start_offset, a.end_offset, a.end_block_index, a.quote_range_hash,
        a.spoiler, old_design, old_photo, saved, picture, CASE WHEN picture IS NOT NULL THEN 1080 END, pixels, settings, photo, digest
    FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id JOIN novels n ON n.id = c.novel_id
    WHERE a.id = source AND a.kind = 'QUOTE'
    RETURNING id
$$;

-- Android 1.15 saves a design and then its photo. Each save replaces the current pointer.
CREATE OR REPLACE FUNCTION print_android_card() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.print_id := capture_quote_print(NEW.quote_id, NEW.design, NEW.photo_url, NEW.updated_at);
    RETURN NEW;
END
$$;

ALTER TABLE quote_card
    ALTER COLUMN design DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS print_id bigint REFERENCES quote_print DEFERRABLE INITIALLY DEFERRED;
ALTER TABLE social_post ADD COLUMN IF NOT EXISTS print_id bigint REFERENCES quote_print DEFERRABLE INITIALLY DEFERRED;
ALTER TABLE dm_message ADD COLUMN IF NOT EXISTS print_id bigint REFERENCES quote_print DEFERRABLE INITIALLY DEFERRED;

-- A plain quote has no current card. It still leaves with a complete copy of the passage.
CREATE OR REPLACE FUNCTION shared_quote_print(source bigint) RETURNS bigint
LANGUAGE sql AS $$
    SELECT coalesce((SELECT print_id FROM quote_card WHERE quote_id = source), capture_quote_print(source))
$$;

CREATE OR REPLACE FUNCTION bind_quote_print() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    author bigint;
BEGIN
    IF TG_TABLE_NAME = 'social_post' THEN
        author := NEW.author_id;
    ELSE
        author := NEW.sender_id;
    END IF;
    NEW.print_id := coalesce(NEW.print_id, shared_quote_print(NEW.quote_id));
    IF NOT EXISTS (SELECT FROM quote_print WHERE id = NEW.print_id AND quote_id = NEW.quote_id AND owner_id = author) THEN
        RAISE EXCEPTION 'Invalid quote print' USING ERRCODE = 'foreign_key_violation';
    END IF;
    RETURN NEW;
END
$$;

UPDATE quote_card SET print_id = capture_quote_print(quote_id, design, photo_url, updated_at) WHERE print_id IS NULL;
ALTER TABLE quote_card ALTER COLUMN print_id SET NOT NULL;
-- Removing a print looks for the card that points at it.
CREATE INDEX IF NOT EXISTS quote_card_print ON quote_card (print_id);

UPDATE social_post SET print_id = shared_quote_print(quote_id) WHERE quote_id IS NOT NULL AND print_id IS NULL;
-- A quote the team removed keeps its print, for the team to bring it back whole. Its sender's own removal clears both.
UPDATE dm_message m SET print_id = shared_quote_print(quote_id)
WHERE quote_id IS NOT NULL AND print_id IS NULL
    AND EXISTS (SELECT FROM passage_annotation WHERE id = m.quote_id AND user_id = m.sender_id);

-- Some messages predate the last saved mark and have already lost their source and block hashes.
DO $$
DECLARE
    item dm_message%ROWTYPE;
    frozen bigint;
BEGIN
    FOR item IN SELECT * FROM dm_message WHERE quote_id IS NOT NULL AND print_id IS NULL LOOP
        INSERT INTO quote_print (owner_id, source_id, quoted_text, quoted_at, novel_id, novel_title, novel_author,
            cover_url, chapter_id, chapter_number, chapter_title, source_number, block_index, spoiler)
        SELECT item.sender_id, item.quote_id, item.quote_text, item.created_at AT TIME ZONE 'UTC', item.novel_id,
            coalesce(item.novel_title, n.title, ''), n.author, item.cover_url, item.chapter_id, item.chapter_number,
            c.title, c.source_number, item.block_index, coalesce(item.quote_spoiler, true)
        FROM (SELECT 1) seed LEFT JOIN chapters c ON c.id = item.chapter_id LEFT JOIN novels n ON n.id = item.novel_id
        RETURNING id INTO frozen;
        UPDATE dm_message SET print_id = frozen WHERE id = item.id;
    END LOOP;
END
$$;

ALTER TABLE social_post
    DROP CONSTRAINT IF EXISTS social_post_quote_id_fkey,
    ADD CONSTRAINT social_post_quote_id_fkey FOREIGN KEY (quote_id) REFERENCES passage_annotation ON DELETE SET NULL,
    DROP CONSTRAINT IF EXISTS social_post_shape_check,
    ADD CONSTRAINT social_post_shape_check CHECK ((kind = 'NOTE' AND quote_id IS NULL AND print_id IS NULL AND review_id IS NULL)
        OR (kind = 'QUOTE' AND print_id IS NOT NULL AND chapter_id IS NOT NULL AND review_id IS NULL)
        OR (kind = 'REVIEW' AND review_id IS NOT NULL AND quote_id IS NULL AND print_id IS NULL));
ALTER TABLE dm_message
    DROP CONSTRAINT IF EXISTS dm_message_print_check,
    ADD CONSTRAINT dm_message_print_check CHECK ((quote_id IS NULL) = (print_id IS NULL));
DROP TRIGGER IF EXISTS social_detach_quote ON passage_annotation;

CREATE OR REPLACE TRIGGER print_android_card BEFORE INSERT OR UPDATE OF design, photo_url ON quote_card
    FOR EACH ROW WHEN (NEW.design IS NOT NULL) EXECUTE FUNCTION print_android_card();

CREATE OR REPLACE TRIGGER social_post_print BEFORE INSERT ON social_post
    FOR EACH ROW WHEN (NEW.kind = 'QUOTE') EXECUTE FUNCTION bind_quote_print();
CREATE INDEX IF NOT EXISTS social_post_print ON social_post (print_id) WHERE print_id IS NOT NULL;

CREATE OR REPLACE TRIGGER dm_message_print BEFORE INSERT ON dm_message
    FOR EACH ROW WHEN (NEW.kind = 'QUOTE' AND NEW.removed_at IS NULL) EXECUTE FUNCTION bind_quote_print();
CREATE INDEX IF NOT EXISTS dm_message_print ON dm_message (print_id) WHERE print_id IS NOT NULL;

-- The author id and spoiler gate still control access to a discussion after its first message is gone.
-- Lock in the same order as a reply writer. A missing source only withdraws the attachment, not the caption.
CREATE OR REPLACE FUNCTION social_withdraw_post(target bigint, detach boolean) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    original social_post%ROWTYPE;
    keep_caption boolean;
BEGIN
    SELECT * INTO original FROM social_post WHERE id = target AND deleted_at IS NULL FOR UPDATE;
    IF NOT FOUND THEN
        RETURN;
    END IF;
    keep_caption := detach AND nullif(btrim(original.body), '') IS NOT NULL;
    IF NOT keep_caption THEN
        DELETE FROM comment_mention WHERE source_kind = 'POST' AND source_id = target;
    END IF;
    IF NOT keep_caption AND NOT EXISTS (SELECT 1 FROM social_reply WHERE post_id = target AND deleted_at IS NULL) THEN
        DELETE FROM social_reply WHERE post_id = target;
        DELETE FROM social_post WHERE id = target;
        RETURN;
    END IF;

    UPDATE social_post SET
        kind = 'NOTE', removed_attachment = CASE WHEN detach THEN original.kind END,
        is_spoiler = social_post_marked(original.is_spoiler,
            (SELECT spoiler FROM quote_print WHERE id = original.print_id),
            (SELECT spoiler FROM review WHERE id = original.review_id)),
        quote_id = NULL, print_id = NULL, review_id = NULL, rating = NULL,
        gif_url = NULL, gif_preview_url = NULL, gif_id = NULL, gif_width = NULL, gif_height = NULL,
        body = CASE WHEN keep_caption THEN original.body END,
        deleted_at = CASE WHEN NOT keep_caption THEN now() END
    WHERE id = target;
    UPDATE social_preference SET pinned_post_id = NULL WHERE user_id = original.author_id AND pinned_post_id = target;
    IF NOT keep_caption THEN
        DELETE FROM social_reaction WHERE post_id = target;
        UPDATE social_media SET post_id = NULL WHERE post_id = target;
        UPDATE social_post_receipt SET post_id = NULL WHERE post_id = target;
    END IF;
END
$$;

-- A review may also be removed by a work merge. Handle every removal while the source and its spoiler flag exist.
CREATE OR REPLACE FUNCTION social_detach_source() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    PERFORM social_withdraw_post(id, true) FROM social_post WHERE review_id = OLD.id;
    RETURN OLD;
END
$$;

CREATE OR REPLACE FUNCTION dm_marked(entry dm_message) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT entry.is_spoiler OR (entry.print_id IS NOT NULL AND coalesce(
        (SELECT q.spoiler FROM quote_print q WHERE q.id = entry.print_id), true))
$$;

-- Reply excerpts, search and alerts have no reveal action. Check a post against its current audience and attachments.
CREATE OR REPLACE FUNCTION dm_preview_open(viewer bigint, entry dm_message) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN entry.removed_at IS NOT NULL THEN false
        WHEN entry.sender_id = viewer THEN true
        WHEN dm_marked(entry) THEN false
        WHEN entry.kind = 'POST' THEN EXISTS (
            SELECT 1 FROM social_post p
            LEFT JOIN quote_print q ON q.id = p.print_id
            LEFT JOIN review r ON r.id = p.review_id
            WHERE p.id = entry.post_id AND p.deleted_at IS NULL AND p.hidden_at IS NULL
                AND social_post_access(viewer, p, true)
                AND spoiler_excerpt_open(viewer, p.author_id, p.chapter_id,
                    social_post_marked(p.is_spoiler, q.spoiler, r.spoiler)))
        ELSE spoiler_open(viewer, entry.sender_id, entry.chapter_id)
    END
$$;

ALTER TABLE dm_message DROP COLUMN IF EXISTS quote_spoiler;

-- A reply shares the chapter of its post. Only the writer and mark of the quoted message count.
-- Null withholds the words. A readable post without a caption answers an empty text.
CREATE OR REPLACE FUNCTION social_notice_excerpt(n social_notice) RETURNS text
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN length(words) > 200 THEN left(words, 199) || '…' ELSE words END
    FROM social_post p
    LEFT JOIN social_reply r ON r.id = n.reply_id AND r.post_id = p.id
    LEFT JOIN quote_print q ON q.id = p.print_id
    LEFT JOIN review v ON v.id = p.review_id
    CROSS JOIN LATERAL (SELECT CASE WHEN n.reply_id IS NULL THEN coalesce(p.body, '') ELSE coalesce(nullif(r.body, ''), 'GIF') END AS words) excerpt
    WHERE p.id = n.post_id AND (r.id IS NOT NULL OR n.kind IN ('FOLLOWED_POST', 'POST_MENTION', 'POST_LIKE'))
        AND spoiler_excerpt_open(n.user_id, coalesce(r.author_id, p.author_id), p.chapter_id,
            CASE WHEN r.id IS NULL THEN social_post_marked(p.is_spoiler, q.spoiler, v.spoiler) ELSE r.spoiler END)
$$;

CREATE OR REPLACE VIEW insight_writing AS
SELECT said.*, u.pseudo, u.team, said.written_at::date AS day, n.title AS novel_title
FROM (
    SELECT 'PASSAGE_COMMENT' AS kind, a.id, a.user_id, a.created_at AS written_at, c.novel_id, a.chapter_id,
        c.chapter_number, a.body, a.spoiler, NULL::smallint AS rating, a.hidden_at IS NOT NULL AS hidden
    FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
    WHERE a.kind = 'COMMENT' AND NOT a.is_private AND (a.deleted_at IS NULL OR a.hidden_at IS NOT NULL)
    UNION ALL
    SELECT 'CHAPTER_COMMENT', m.id, m.user_id, m.created_at, c.novel_id, m.chapter_id, c.chapter_number, m.body,
        m.spoiler, NULL, m.hidden_at IS NOT NULL
    FROM chapter_comment m JOIN chapters c ON c.id = m.chapter_id
    WHERE m.deleted_at IS NULL OR m.hidden_at IS NOT NULL
    UNION ALL
    SELECT 'REVIEW', r.id, r.user_id, r.created_at, r.novel_id, NULL, NULL, coalesce(r.body, r.hidden_body), r.spoiler,
        r.rating, r.body IS NULL AND r.hidden_at IS NOT NULL
    FROM review r WHERE coalesce(r.body, r.hidden_body) IS NOT NULL
    UNION ALL
    SELECT 'POST', p.id, p.author_id, p.published_at AT TIME ZONE 'UTC', p.novel_id, p.chapter_id, c.chapter_number,
        p.body, social_post_marked(p.is_spoiler, q.spoiler, r.spoiler), coalesce(r.rating, p.rating), p.hidden_at IS NOT NULL
    FROM social_post p LEFT JOIN chapters c ON c.id = p.chapter_id
    LEFT JOIN quote_print q ON q.id = p.print_id LEFT JOIN review r ON r.id = p.review_id
    WHERE p.deleted_at IS NULL
    UNION ALL
    SELECT 'REPLY', y.id, y.author_id, y.published_at AT TIME ZONE 'UTC', NULL, NULL, NULL, y.body, y.spoiler, NULL,
        y.hidden_at IS NOT NULL
    FROM social_reply y WHERE y.deleted_at IS NULL
) said
JOIN users u ON u.id = said.user_id AND u.deleted_at IS NULL
LEFT JOIN novels n ON n.id = said.novel_id;

-- The reactions left on passages and the quotes kept from them, without their text: a quote is its owner's own.
CREATE OR REPLACE VIEW insight_mark AS
SELECT a.kind, a.user_id, u.team, c.novel_id, a.chapter_id, c.chapter_number, a.created_at::date AS day, a.created_at
FROM passage_annotation a JOIN chapters c ON c.id = a.chapter_id
JOIN users u ON u.id = a.user_id AND u.deleted_at IS NULL
WHERE a.kind IN ('REACTION', 'QUOTE') AND a.deleted_at IS NULL
UNION ALL
SELECT DISTINCT ON (q.owner_id, q.source_id) 'QUOTE'::varchar(20), q.owner_id, u.team, coalesce(c.novel_id, q.novel_id),
    q.chapter_id, q.chapter_number, q.quoted_at::date, q.quoted_at
FROM quote_print q JOIN users u ON u.id = q.owner_id AND u.deleted_at IS NULL LEFT JOIN chapters c ON c.id = q.chapter_id
WHERE q.quote_id IS NULL AND (EXISTS (SELECT FROM social_post WHERE print_id = q.id)
    OR EXISTS (SELECT FROM dm_message WHERE print_id = q.id));

COMMIT;
