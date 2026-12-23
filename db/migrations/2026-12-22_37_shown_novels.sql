BEGIN;
SET LOCAL lock_timeout = '10s';

-- A novel a member shows: on a shelf they share, among their favourites, or named by a review, a comment under one of its
-- chapters or a post. The suggestions of readers, the novels in common and the statistics of a profile read this list.
CREATE OR REPLACE VIEW social_shown_novels AS
    SELECT s.user_id, e.novel_id FROM social_shared_shelf s
        JOIN social_preference p ON p.user_id = s.user_id AND p.share_library
        JOIN member_category c ON c.id = s.shelf_id AND c.deleted_at IS NULL
        JOIN member_novel_category x ON x.category_id = c.id AND x.member
        JOIN member_novel mn ON mn.id = x.member_novel_id AND mn.favorite_at IS NOT NULL
        JOIN novel_editions e ON e.id = mn.edition_id
    UNION SELECT user_id, novel_id FROM social_showcase
    UNION SELECT user_id, novel_id FROM review
    UNION SELECT c.user_id, ch.novel_id FROM chapter_comment c JOIN chapters ch ON ch.id = c.chapter_id
        WHERE c.deleted_at IS NULL
    UNION SELECT author_id, novel_id FROM social_post
        WHERE novel_id IS NOT NULL AND hidden_at IS NULL AND deleted_at IS NULL;

-- The bell leaves out the members its owner hides, and the whole threads they opened, as the discussion does. A line whose
-- comment is gone keeps the test on its actor alone.
CREATE OR REPLACE FUNCTION notification_visible(recipient bigint, actor bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(recipient, actor)
        AND NOT EXISTS (SELECT 1 FROM comment_authors(source, message) author WHERE social_hidden(recipient, author))
$$;

COMMIT;
