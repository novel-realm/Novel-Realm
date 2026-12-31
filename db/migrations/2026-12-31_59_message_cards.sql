BEGIN;
SET LOCAL lock_timeout = '10s';

CREATE OR REPLACE FUNCTION bind_quote_print() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    author bigint;
BEGIN
    IF TG_TABLE_NAME = 'social_post' THEN
        author := NEW.author_id;
    ELSE
        author := NEW.sender_id;

        -- The API checks the source message against today's access rules. Only the same passage and print
        -- from a conversation of this sender can travel without the live quote.
        IF NEW.print_id IS NOT NULL AND EXISTS (
            SELECT FROM dm_message m JOIN dm_member mine ON mine.conversation_id = m.conversation_id
            WHERE m.print_id = NEW.print_id AND m.quote_id = NEW.quote_id AND m.removed_at IS NULL
                AND mine.user_id = author
        ) THEN
            RETURN NEW;
        END IF;
    END IF;
    NEW.print_id := coalesce(NEW.print_id, shared_quote_print(NEW.quote_id));
    IF NOT EXISTS (SELECT FROM quote_print WHERE id = NEW.print_id AND quote_id = NEW.quote_id AND owner_id = author) THEN
        RAISE EXCEPTION 'Invalid quote print' USING ERRCODE = 'foreign_key_violation';
    END IF;
    RETURN NEW;
END
$$;

COMMIT;
