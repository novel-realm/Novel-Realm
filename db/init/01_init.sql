-- =====================================================================
--  Script d'initialisation de la base Novel Realm (PostgreSQL).
--
--  Exécuté AUTOMATIQUEMENT par le conteneur Postgres, UNE SEULE FOIS :
--  à la première création de la base (quand le volume de données est vide).
--  → Pour repartir de zéro : `make clean` (supprime le volume), puis
--    `make dev` / `make db`.
--
--  Convention : fichiers préfixés (01_, 02_, …), exécutés dans l'ordre
--  alphabétique. Les CREATE TABLE sont ordonnés selon les dépendances (FK).
--
--  Timestamps : created_at/updated_at ne sont posés QUE là où une
--  fonctionnalité ou un audit en a besoin.
-- =====================================================================

-- Explicit casts on the older checks preserve the expression PostgreSQL stores after a dump and restore.

-- ─────────────────────────── Utilisateurs ───────────────────────────
CREATE TABLE IF NOT EXISTS users (
    id          BIGSERIAL PRIMARY KEY,
    pseudo      VARCHAR(255) NOT NULL,
    email       VARCHAR(255) UNIQUE,
    password    VARCHAR(255),                          -- NULL pour un compte OAuth
    provider    VARCHAR(20)  DEFAULT 'LOCAL'
                CHECK (provider IN ('LOCAL', 'GOOGLE')),
    bio         TEXT,                                  -- bio courte du profil (nullable)
    avatar_url  VARCHAR(500),                          -- /uploads/avatars/… ou URL Google
    banner_url  VARCHAR(500),                          -- bannière de profil (optionnelle)
    language    VARCHAR(16)
                CONSTRAINT users_language_check CHECK (language ~ '^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$'),
    created_at  TIMESTAMP NOT NULL,
    updated_at  TIMESTAMP NOT NULL,
    -- the tokens issued before are refused: set at creation and at each password change (2026-12-08_17_session_validity)
    sessions_valid_from TIMESTAMPTZ NOT NULL DEFAULT 'epoch',
    deleted_at TIMESTAMPTZ,
    CONSTRAINT users_account_check CHECK (
        (deleted_at IS NULL AND email IS NOT NULL AND provider IS NOT NULL)
        OR (deleted_at IS NOT NULL AND email IS NULL AND provider IS NULL AND password IS NULL
            AND pseudo = 'Deleted account' AND bio IS NULL AND avatar_url IS NULL AND banner_url IS NULL AND language IS NULL)
    )
);

-- One account per address whatever its case (#115): the API looks every address up with lower(email).
CREATE UNIQUE INDEX IF NOT EXISTS users_email_lower_key ON users (lower(email));

-- One member per pseudo whatever its case; deleted accounts all share one label (2026-12-22_41_unique_pseudo).
CREATE UNIQUE INDEX IF NOT EXISTS users_pseudo_lower_key ON users (lower(pseudo)) WHERE deleted_at IS NULL;

-- ──────────────────────────── Catalogue ─────────────────────────────
-- The works of the catalogue, permanent anchors of what the members write: the app reads their text from the sources.
CREATE TABLE IF NOT EXISTS novels (
    id              BIGSERIAL PRIMARY KEY,
    title           VARCHAR(255) NOT NULL,
    author          VARCHAR(255) NOT NULL,
    cover_image_url VARCHAR(500),
    created_at      TIMESTAMP NOT NULL,
    updated_at      TIMESTAMP NOT NULL
);

-- The editions of a work, one per source that publishes it, keyed by the source and the address of the novel there
-- (2026-12-14_21_works_and_editions): its path on the site, as the app's extension of the source names it, such as
-- /novels/<slug> on chikari. The source 'legacy' holds the novels stored before the catalogue had a source. A source of
-- a repository of extensions goes by its fixed name, <repository>:<id> (2027-01-01_60_source_names).
CREATE TABLE IF NOT EXISTS novel_editions (
    id               BIGSERIAL PRIMARY KEY,
    novel_id         BIGINT NOT NULL REFERENCES novels(id) ON DELETE RESTRICT,
    source           VARCHAR(200) NOT NULL,
    address          VARCHAR(512) NOT NULL,
    language         VARCHAR(16) NOT NULL,
    reported_by      BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_reported_at TIMESTAMPTZ,
    merged_at        TIMESTAMPTZ,                       -- when a merge brought it into its work; null for its own
    CONSTRAINT novel_editions_source_address_uq UNIQUE (source, address)
);

CREATE INDEX IF NOT EXISTS idx_novel_editions_novel ON novel_editions (novel_id);

-- The merges of two works by an administrator (2026-12-14_25_work_merge): the absorbed work's editions went to the kept
-- work and its row went, and the reads of a novel follow its id to the kept work. kept_novel_id has no foreign key,
-- since the kept work may be absorbed in its turn.
CREATE TABLE IF NOT EXISTS work_merge (
    id                BIGSERIAL PRIMARY KEY,
    kept_novel_id     BIGINT NOT NULL,
    absorbed_novel_id BIGINT NOT NULL,
    absorbed_title    VARCHAR(255) NOT NULL,
    merged_by         BIGINT REFERENCES users(id) ON DELETE SET NULL,
    merged_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT work_merge_absorbed_uq UNIQUE (absorbed_novel_id),
    CONSTRAINT work_merge_two_works_check CHECK (kept_novel_id <> absorbed_novel_id)
);

-- The chapters of an edition, without their text, which the app reads at the address. novel_id repeats the work of the
-- edition, which the queries by novel read.
CREATE TABLE IF NOT EXISTS chapters (
    id             BIGSERIAL PRIMARY KEY,
    novel_id       BIGINT NOT NULL REFERENCES novels(id) ON DELETE RESTRICT,
    edition_id     BIGINT NOT NULL REFERENCES novel_editions(id) ON DELETE RESTRICT,
    chapter_number INT NOT NULL,                       -- ordre dans le roman
    title          VARCHAR(255) NOT NULL,
    source_number  NUMERIC(10,2),                      -- n° réel chez la source (float, ex. 1.5)
    address        VARCHAR(512) NOT NULL,              -- its path at its source as the app names it
    published_at   TIMESTAMPTZ,                        -- when the source published it, once reported
    -- The member who reported it, for an administrator alone (2026-12-16_26_local_first).
    reported_by    BIGINT REFERENCES users(id) ON DELETE SET NULL,
    -- Added by a report before chapters the edition held: its number comes after chapters it precedes on the site.
    listed_late    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMP NOT NULL,
    -- The key of a chapter within its edition: two editions of a merged work may hold the same number.
    CONSTRAINT chapters_edition_chapter_uq UNIQUE (edition_id, chapter_number)
);

-- One chapter per address within an edition, the key of the chapters a sheet report adds.
CREATE UNIQUE INDEX IF NOT EXISTS chapters_edition_address_uq
    ON chapters (edition_id, address) WHERE address IS NOT NULL;

-- The chapters of a work, which a merge of works moves.
CREATE INDEX IF NOT EXISTS idx_chapters_novel ON chapters (novel_id);

-- The reads of an edition past a chapter id (POST /api/editions/chapters), and the chapters of a member whose account
-- goes (2026-12-16_26_local_first).
CREATE INDEX IF NOT EXISTS idx_chapters_edition_id ON chapters (edition_id, id) WHERE address IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_chapters_reported_by ON chapters (reported_by) WHERE reported_by IS NOT NULL;

-- ──────────────────────── Avis sur un roman ─────────────────────────
-- Une note (1 à 5 étoiles) + un commentaire facultatif. UN SEUL avis par
-- couple (utilisateur, roman) : on modifie le sien, on n'en empile pas.
CREATE TABLE IF NOT EXISTS review (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT   NOT NULL REFERENCES users(id)  ON DELETE CASCADE,
    novel_id    BIGINT   NOT NULL REFERENCES novels(id) ON DELETE RESTRICT,
    rating      SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    body        TEXT,                                    -- commentaire (facultatif)
    created_at  TIMESTAMP NOT NULL,
    updated_at  TIMESTAMP NOT NULL,
    hidden_at   timestamptz,
    hidden_body text,
    is_spoiler  BOOLEAN NOT NULL DEFAULT FALSE,
    moderator_spoiler boolean NOT NULL DEFAULT false,
    spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL,
    UNIQUE (user_id, novel_id)
);

-- Liste des avis d'un roman, les plus récents d'abord (page « fiche »).
CREATE INDEX IF NOT EXISTS idx_review_novel_created
    ON review (novel_id, created_at DESC);

-- ─────────────────── Commentaires de fin de chapitre ────────────────
-- Messages laissés sous un chapitre (#41). Contrairement à `review`, un
-- lecteur peut en écrire autant qu'il veut sur le même chapitre.
--
-- parent_id : NULL = le message ouvre un fil ; sinon il pointe TOUJOURS
-- vers un message racine. Le service refuse d'aller plus profond — au-delà
-- d'un niveau, l'indentation devient illisible sur un téléphone.
--
-- deleted_at : suppression DOUCE. Effacer la ligne détacherait les réponses
-- accrochées dessus. Un message supprimé sans réponse sort simplement de la
-- liste ; s'il en porte encore, il y reste en « pierre tombale ».
CREATE TABLE IF NOT EXISTS chapter_comment (
    id          BIGSERIAL PRIMARY KEY,
    chapter_id  BIGINT NOT NULL REFERENCES chapters(id)     ON DELETE RESTRICT,
    user_id     BIGINT NOT NULL REFERENCES users(id)        ON DELETE CASCADE,
    parent_id   BIGINT          REFERENCES chapter_comment(id),
    body        TEXT NOT NULL,
    is_spoiler  BOOLEAN NOT NULL DEFAULT FALSE,
    -- GIF joint (issue #45, §5) : deux URL du fournisseur (animée + image figée),
    -- jamais un fichier chez nous. NULL = message texte ordinaire ; quand
    -- gif_url est posée, body PEUT être vide (règle tenue par le service).
    gif_url         VARCHAR(500),
    gif_preview_url VARCHAR(500),
    gif_id          VARCHAR(100),                     -- the provider's id, NULL before 2026-12-16
    gif_width       INT CHECK (gif_width >= 0),
    gif_height      INT CHECK (gif_height >= 0),
    created_at  TIMESTAMP NOT NULL,
    updated_at  TIMESTAMP NOT NULL,
    deleted_at  TIMESTAMP,
    hidden_at   timestamptz,
    moderator_spoiler boolean NOT NULL DEFAULT false,
    spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL
);

-- Fils d'un chapitre, les plus récents d'abord (liste du lecteur).
CREATE INDEX IF NOT EXISTS idx_chapter_comment_chapter_created
    ON chapter_comment (chapter_id, created_at DESC);

-- Réponses d'un fil : chargées en UN appel pour toute une page de fils.
CREATE INDEX IF NOT EXISTS idx_chapter_comment_parent
    ON chapter_comment (parent_id);

-- Garde-fou anti-rafale : « cet utilisateur a-t-il écrit ces 15 dernières secondes ? »
CREATE INDEX IF NOT EXISTS idx_chapter_comment_user_created
    ON chapter_comment (user_id, created_at DESC);

-- ──────────────────── Annotations de passage (#41) ──────────────────
-- Tout ce qui s'accroche à un PASSAGE d'un chapitre : citation, réaction,
-- surlignage, commentaire de passage. Une seule table car tous partagent
-- exactement la même chose — l'ancre. Seul `kind = 'QUOTE'` est produit
-- aujourd'hui ; les autres valeurs sont posées d'avance pour ne pas avoir
-- à migrer quand elles arriveront.
--
-- L'ANCRE = block_index + text_hash. L'index seul se décale dès qu'un
-- chapitre est ré-ingéré avec un bloc de plus ; l'empreinte permet de
-- retrouver le bloc ailleurs, ou de constater qu'il a disparu.
--
-- quoted_text est FIGÉ à la capture : la collection de citations doit
-- rester lisible même si le chapitre change ou disparaît. L'ancre n'est
-- qu'un bonus, elle sert le bouton « aller au passage ».
CREATE TABLE IF NOT EXISTS passage_annotation (
    id            BIGSERIAL PRIMARY KEY,
    chapter_id    BIGINT NOT NULL REFERENCES chapters(id) ON DELETE RESTRICT,
    user_id       BIGINT NOT NULL REFERENCES users(id)    ON DELETE CASCADE,
    block_index   INT NOT NULL,                            -- position du bloc
    text_hash     VARCHAR(32) NOT NULL,                    -- empreinte du bloc
    start_offset  INT NOT NULL,                            -- début dans le bloc (inclus)
    end_offset    INT NOT NULL,                            -- fin dans le bloc (exclu)
    kind          VARCHAR(20) NOT NULL
                  CHECK (kind IN ('REACTION', 'COMMENT', 'HIGHLIGHT', 'QUOTE')),
    quoted_text   TEXT,                                    -- figé à la capture
    emoji         VARCHAR(16),                             -- réservé aux réactions
    body          TEXT,                                    -- réservé aux commentaires/notes
    is_private    BOOLEAN NOT NULL DEFAULT TRUE,
    is_spoiler    BOOLEAN NOT NULL DEFAULT FALSE,
    -- GIF joint (issue #45, §5 — commentaires uniquement) : mêmes règles
    -- qu'en fin de chapitre.
    gif_url         VARCHAR(500),
    gif_preview_url VARCHAR(500),
    gif_id          VARCHAR(100),                     -- the provider's id, NULL before 2026-12-16
    gif_width       INT CHECK (gif_width >= 0),
    gif_height      INT CHECK (gif_height >= 0),
    -- One level of replies. A withdrawn root only holds the place of the discussion.
    parent_id     BIGINT REFERENCES passage_annotation(id),
    created_at    TIMESTAMP NOT NULL,
    -- Une citation peut couvrir plusieurs paragraphes : elle va de
    -- (block_index, start_offset) à (end_block_index, end_offset), et
    -- quote_range_hash est l'empreinte du texte cité, qui retrouve l'ancre
    -- après une ré-ingestion. Les deux restent NULL pour une citation d'un
    -- seul paragraphe et pour tout ce qui n'est pas une citation.
    end_block_index  INT,
    quote_range_hash VARCHAR(32),
    -- The neighbours of the anchored paragraph, frozen when the row is written: the hash of the paragraph before
    -- (NULL on the first one) and after (NULL on the last one). A comment also keeps the first 150 characters of its
    -- paragraph, shown once the paragraph is gone (db/migrations/2026-12-14_22_passage_three_hashes.sql).
    prev_hash        VARCHAR(32),
    next_hash        VARCHAR(32),
    excerpt          VARCHAR(150),
    deleted_at       TIMESTAMP,
    hidden_at        timestamptz,
    moderator_spoiler boolean NOT NULL DEFAULT false,
    spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL,
    edited boolean NOT NULL DEFAULT false,
    -- The app sends the text of a quote, which the API and the database both cap at 500 characters.
    CONSTRAINT passage_annotation_quoted_text_length_check CHECK (length(quoted_text) <= 500),
    CONSTRAINT passage_annotation_quote_range_check CHECK (
        (end_block_index IS NULL AND quote_range_hash IS NULL)
        OR (kind = 'QUOTE' AND end_block_index IS NOT NULL AND end_block_index > block_index
            AND quote_range_hash IS NOT NULL)
    )
);

-- Page « Mes citations » : les miennes, les plus récentes d'abord.
CREATE INDEX IF NOT EXISTS idx_passage_annotation_user_kind_created
    ON passage_annotation (user_id, kind, created_at DESC);

-- Résolution d'ancre (« aller au passage »).
CREATE INDEX IF NOT EXISTS idx_passage_annotation_chapter_block
    ON passage_annotation (chapter_id, block_index);

-- Agrégats par bloc (#41, §4) : l'écran de lecture demande en UN appel
-- l'activité de tous les blocs du chapitre. `kind` en deuxième position
-- rend réactions et commentaires contigus, sans relire les citations.
CREATE INDEX IF NOT EXISTS idx_passage_annotation_chapter_kind_block
    ON passage_annotation (chapter_id, kind, block_index);

-- Block reactions are multi-emoji, as on Discord: a reader may put 👍 and 🔥 on
-- the same paragraph, one REACTION row per emoji, so there is no "one reaction
-- per passage" index any more (db/migrations/2026-08-22_block_reactions_multi.sql).
-- The same emoji twice on one anchor is refused here, as the last guard behind
-- the service, which locks the reader and toggles: two taps at once would
-- otherwise both insert (db/migrations/2026-12-08_15_block_reaction_once.sql). The
-- block index is part of the key, so two paragraphs with the same text each hold
-- their own reaction. The emoji is compared without its presentation selectors:
-- ❤ and ❤️ are one reaction. The tallies use idx_passage_annotation_chapter_kind_block.
CREATE UNIQUE INDEX IF NOT EXISTS uq_passage_annotation_reaction_once
    ON passage_annotation (chapter_id, user_id, block_index, text_hash,
                           (regexp_replace(emoji, U&'[\FE0E\FE0F]', '', 'g')))
    WHERE kind = 'REACTION';

-- Fil d'un passage, du plus ancien au plus récent : une discussion se lit
-- dans l'ordre où elle s'est tenue. Interrogé par EMPREINTE — cherché à
-- l'index, un fil reviendrait vide après une ré-ingestion alors que les
-- messages sont toujours là (#41, §2 : jamais de passage perdu en silence).
CREATE INDEX IF NOT EXISTS idx_passage_annotation_thread
    ON passage_annotation (chapter_id, text_hash, kind, created_at);

-- Les réponses d'un message racine (#41, §4). Sans cet index, afficher un fil
-- parcourt toute la table pour retrouver les réponses de chaque message.
--
-- Il manquait ici alors que db/migrations/2026-08-05_passage_replies.sql le
-- crée : une base neuve avait donc la colonne parent_id — déclarée plus haut
-- dans le CREATE TABLE — mais pas son index. Exemple concret de ce que coûte
-- de décrire le même schéma à deux endroits ; « make check-schema » compare
-- désormais les deux chemins pour que ça ne repasse plus inaperçu.
CREATE INDEX IF NOT EXISTS idx_passage_annotation_parent
    ON passage_annotation (parent_id);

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

CREATE TABLE IF NOT EXISTS quote_card (
    quote_id   bigint PRIMARY KEY REFERENCES passage_annotation (id) ON DELETE CASCADE,
    print_id   bigint NOT NULL REFERENCES quote_print DEFERRABLE INITIALLY DEFERRED,
    design     text CHECK (length(design) <= 8192),
    photo_url  varchar(512),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS quote_card_print ON quote_card (print_id);
CREATE OR REPLACE TRIGGER print_android_card BEFORE INSERT OR UPDATE OF design, photo_url ON quote_card
    FOR EACH ROW WHEN (NEW.design IS NOT NULL) EXECUTE FUNCTION print_android_card();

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

-- ──────────────── Mentions @pseudo (issue #45, §2) ──────────────────
-- Résolues à la PUBLICATION : le texte garde « @pseudo » tel que tapé,
-- cette table fige QUI était visé (l'id) et SOUS QUEL NOM (handle).
-- Un renommage ultérieur ne casse donc ni le lien ni la mise en évidence.
--
-- The key spans chapter comments, passage annotations and post comments.
-- Deleting a message removes its mentions and feedback in the same transaction.
CREATE TABLE IF NOT EXISTS comment_mention (
    id                 BIGSERIAL PRIMARY KEY,
    source_kind        VARCHAR(20) NOT NULL
                       CHECK (source_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'POST_COMMENT', 'POST')),
    source_id          BIGINT NOT NULL,
    mentioned_user_id  BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    handle             VARCHAR(255) NOT NULL,               -- pseudo tel que tapé
    created_at         TIMESTAMP NOT NULL,
    -- Mentionner deux fois la même personne dans un message = une mention.
    CONSTRAINT comment_mention_once_uq UNIQUE (source_kind, source_id, mentioned_user_id)
);

-- Les mentions d'une page de fils passent par l'index de la contrainte
-- unique ; celui-ci sert la cascade d'un compte supprimé.
CREATE INDEX IF NOT EXISTS idx_comment_mention_user
    ON comment_mention (mentioned_user_id);

-- ──────────────── Réactions emoji sur les commentaires ───────────────
-- Le pendant, sur les COMMENTAIRES, des réactions déjà présentes sur les
-- PASSAGES (passage_annotation.emoji). Plusieurs emojis par lecteur sont
-- permis (façon Discord) ; poser deux fois le même n'en compte qu'un.
--
-- L'emoji est stocké tel quel : le bouton « + » ouvre le clavier complet,
-- la validation est côté service, pas en base.
-- Détail complet et rationale : db/migrations/2026-08-22_comment_reactions.sql
CREATE TABLE IF NOT EXISTS comment_reaction (
    id           BIGSERIAL PRIMARY KEY,
    source_kind  VARCHAR(20) NOT NULL
                 CHECK (source_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'POST_COMMENT')),
    source_id    BIGINT NOT NULL,
    user_id      BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    emoji        VARCHAR(16) NOT NULL,
    created_at   TIMESTAMP NOT NULL,
    CONSTRAINT comment_reaction_once_uq
        UNIQUE (source_kind, source_id, user_id, emoji)
);

-- Les réactions d'une page de fils passent par l'index de la contrainte
-- unique ; celui-ci sert les réactions fréquentes d'un lecteur et la
-- cascade d'un compte supprimé.
CREATE INDEX IF NOT EXISTS idx_comment_reaction_user
    ON comment_reaction (user_id, created_at DESC);

-- Votes (pouce vert / pouce rouge) sur les commentaires.
-- Polymorphe comme comment_reaction : source_kind + source_id désignent la
-- ligne, pas de FK possible — les services purgent les votes des commentaires
-- supprimés. value ∈ {-1, +1} : « neutre » = absence de ligne, jamais 0.
-- UNIQUE (source_kind, source_id, user_id) : un seul vote par lecteur et par
-- message (changer d'avis met à jour la ligne, revoter le même sens la retire).
-- Détail complet et rationale : db/migrations/2026-08-23_comment_votes.sql
CREATE TABLE IF NOT EXISTS comment_vote (
    id           BIGSERIAL PRIMARY KEY,
    source_kind  VARCHAR(20) NOT NULL
                 CHECK (source_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'POST_COMMENT')),
    source_id    BIGINT NOT NULL,
    user_id      BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    value        SMALLINT NOT NULL CHECK (value IN (-1, 1)),
    created_at   TIMESTAMP NOT NULL,
    CONSTRAINT comment_vote_once_uq
        UNIQUE (source_kind, source_id, user_id)
);

-- Les votes d'une page de fils passent par l'index de la contrainte
-- unique ; celui-ci sert la cascade d'un compte supprimé.
CREATE INDEX IF NOT EXISTS idx_comment_vote_user
    ON comment_vote (user_id);

-- ──────────────────────────── GIF favoris ───────────────────────────
-- The favourite GIFs of a member, kept by the server so that they follow
-- the member to a new phone. The whole GIF is kept, not its id alone: the
-- search may never return a favourite again. Provider URLs only, and at
-- most 200 per member, both held by the service.
-- Detail: db/migrations/2026-12-08_10_gif_favorites.sql
CREATE TABLE IF NOT EXISTS gif_favorite (
    user_id      BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    gif_id       VARCHAR(100) NOT NULL,                 -- the provider's id of the GIF
    url          VARCHAR(500) NOT NULL,                 -- the animated GIF
    preview_url  VARCHAR(500) NOT NULL,                 -- its still image
    width        INT NOT NULL CHECK (width >= 0),
    height       INT NOT NULL CHECK (height >= 0),
    title        VARCHAR(200),
    added_at     TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (user_id, gif_id)
);

-- The picker lists a member's favourites, the most recent first.
CREATE INDEX IF NOT EXISTS idx_gif_favorite_user_added
    ON gif_favorite (user_id, added_at DESC);

-- ──────────────── Notifications (issue #45, §3) ──────────────────────
-- La cloche : réponses à mes commentaires, mentions, réactions. The app announces new chapters itself, so the
-- NEW_CHAPTER type is gone (2026-12-16_26_local_first).
--
-- The excerpt is captured at creation. Withdrawing the target removes its alerts, leaving those of replies intact.
-- comment_id est sans FK (table polymorphe) ; actor/novel/chapter sont
-- nullables. A deleted account takes its notifications with it; a work or a chapter is never deleted, and its delete
-- is refused while a notification names it (2026-12-16_26_local_first).
-- seq ordonne les notifications et sert de curseur aux clients ; une
-- notification groupée (les réactions à un commentaire) prend un nouveau
-- seq quand elle grandit. Détail : db/migrations/2026-12-04_push_notifications.sql
CREATE SEQUENCE IF NOT EXISTS notification_seq;

CREATE TABLE IF NOT EXISTS notification (
    id            BIGSERIAL PRIMARY KEY,
    seq           BIGINT NOT NULL DEFAULT nextval('notification_seq'),
    user_id       BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type          VARCHAR(30) NOT NULL
                  CHECK (type IN ('COMMENT_REPLY', 'MENTION', 'REACTION')),
    actor_id      BIGINT REFERENCES users(id)    ON DELETE CASCADE,
    novel_id      BIGINT REFERENCES novels(id)   ON DELETE RESTRICT,
    chapter_id    BIGINT REFERENCES chapters(id) ON DELETE RESTRICT,
    comment_kind  VARCHAR(20)
                  CHECK (comment_kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT')),
    comment_id    BIGINT,
    block_index   INT,                                     -- passages : index à l'événement
    excerpt       VARCHAR(200),
    is_read       BOOLEAN NOT NULL DEFAULT FALSE,
    event_count   INT NOT NULL DEFAULT 1,                  -- réactions ou chapitres d'un groupe
    created_at    TIMESTAMP NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER SEQUENCE notification_seq OWNED BY notification.seq;

-- Le badge : COUNT des non-lues, à chaque retour de l'app au premier plan.
CREATE INDEX IF NOT EXISTS idx_notification_user_read
    ON notification (user_id, is_read);

-- La liste et le curseur : les miennes, par seq.
CREATE INDEX IF NOT EXISTS idx_notification_user_seq
    ON notification (user_id, seq DESC);

CREATE INDEX IF NOT EXISTS idx_notification_comment
    ON notification (comment_kind, comment_id) WHERE comment_id IS NOT NULL;

-- Le groupe non lu des réactions à un commentaire, que rejoint une nouvelle réaction.
CREATE INDEX IF NOT EXISTS idx_notification_open_reaction
    ON notification (user_id, comment_kind, comment_id)
    WHERE type = 'REACTION' AND NOT is_read;

-- Les appareils qu'on sonne par FCM. Un jeton est unique : l'enregistrer
-- depuis un autre compte le réattribue. L'appareil dit s'il affiche les
-- notifications et quels canaux sont actifs.
CREATE TABLE IF NOT EXISTS push_device (
    id                     BIGSERIAL PRIMARY KEY,
    user_id                BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token                  VARCHAR(512) NOT NULL UNIQUE,
    notifications_enabled  BOOLEAN NOT NULL DEFAULT TRUE,
    social_enabled         BOOLEAN NOT NULL DEFAULT TRUE,   -- réponses et mentions
    reactions_enabled      BOOLEAN NOT NULL DEFAULT TRUE,
    app_version            VARCHAR(20),
    created_at             TIMESTAMPTZ NOT NULL,
    last_seen_at           TIMESTAMPTZ NOT NULL,
    -- The sync device of the app (2026-12-16_26_local_first), which the sync of its own batch does not ring.
    sync_device_id         UUID
);

CREATE INDEX IF NOT EXISTS idx_push_device_user
    ON push_device (user_id);

-- Social preferences are opt-in. An absent row means a public identity and a private library.
CREATE TABLE IF NOT EXISTS social_preference (
    user_id bigint PRIMARY KEY REFERENCES users ON DELETE CASCADE,
    private_profile boolean NOT NULL DEFAULT false,
    share_library boolean NOT NULL DEFAULT false
);

CREATE TABLE IF NOT EXISTS social_showcase (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    position smallint NOT NULL CHECK (position BETWEEN 1 AND 3),
    novel_id bigint NOT NULL REFERENCES novels ON DELETE RESTRICT,
    PRIMARY KEY (user_id, position),
    UNIQUE (user_id, novel_id)
);

CREATE TABLE IF NOT EXISTS social_follow (
    id bigserial PRIMARY KEY,
    follower_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    followed_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    status varchar(12) NOT NULL CHECK (status IN ('REQUESTED', 'FOLLOWING')),
    alerts varchar(17) NOT NULL DEFAULT 'POSTS' CHECK (alerts IN ('POSTS', 'POSTS_AND_REPLIES', 'REVIEWS', 'OFF')),
    alerts_since timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (follower_id <> followed_id),
    UNIQUE (follower_id, followed_id)
);
CREATE INDEX IF NOT EXISTS social_follow_incoming ON social_follow (followed_id, status, id DESC);
CREATE INDEX IF NOT EXISTS social_follow_outgoing ON social_follow (follower_id, status, id DESC);

-- created_at orders the list of the members a reader blocked, where the block is undone.
-- Detail: db/migrations/2026-12-08_18_social_privacy.sql
CREATE TABLE IF NOT EXISTS social_restriction (
    owner_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    member_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    kind varchar(5) NOT NULL CHECK (kind IN ('BLOCK', 'MUTE')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (owner_id <> member_id),
    PRIMARY KEY (owner_id, member_id, kind)
);

-- A post carries a note, a frozen quote or a live review. The book is optional
-- for a note, and the chapter veils it for the readers behind; is_spoiler, its author's declaration, veils it for every
-- other member until they reveal it. hidden_at is the admin's takedown.
CREATE TABLE IF NOT EXISTS social_post (
    id bigserial PRIMARY KEY,
    author_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    kind varchar(16) NOT NULL CONSTRAINT social_post_kind_check CHECK (kind IN ('NOTE', 'QUOTE', 'REVIEW')),
    novel_id bigint REFERENCES novels ON DELETE RESTRICT,
    chapter_id bigint REFERENCES chapters ON DELETE RESTRICT,
    quote_id bigint REFERENCES passage_annotation ON DELETE SET NULL,
    print_id bigint REFERENCES quote_print DEFERRABLE INITIALLY DEFERRED,
    review_id bigint REFERENCES review,
    body text,
    rating smallint CHECK (rating BETWEEN 1 AND 5),
    is_spoiler BOOLEAN NOT NULL DEFAULT FALSE,
    published_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    hidden_at timestamptz,
    deleted_at timestamptz,
    removed_attachment varchar(16),
    gif_url varchar(500),
    gif_preview_url varchar(500),
    gif_id varchar(100),
    gif_width integer CHECK (gif_width >= 0),
    gif_height integer CHECK (gif_height >= 0),
    updated_at timestamptz,
    moderator_anchored boolean NOT NULL DEFAULT false,
    CONSTRAINT social_post_gif_check CHECK (
        (gif_url IS NULL AND num_nonnulls(gif_preview_url, gif_id, gif_width, gif_height) = 0)
        OR (gif_url IS NOT NULL AND gif_preview_url IS NOT NULL AND kind = 'NOTE' AND deleted_at IS NULL)),
    CONSTRAINT social_post_removed_check CHECK (
        (removed_attachment IS NULL OR (kind = 'NOTE' AND removed_attachment IN ('REVIEW', 'QUOTE')))
        AND (deleted_at IS NULL OR (kind = 'NOTE' AND body IS NULL AND rating IS NULL))),
    CONSTRAINT social_post_shape_check CHECK ((kind = 'NOTE' AND quote_id IS NULL AND print_id IS NULL AND review_id IS NULL)
        OR (kind = 'QUOTE' AND print_id IS NOT NULL AND chapter_id IS NOT NULL AND review_id IS NULL)
        OR (kind = 'REVIEW' AND review_id IS NOT NULL AND quote_id IS NULL AND print_id IS NULL)),
    CONSTRAINT social_post_book_check CHECK ((kind = 'NOTE' OR novel_id IS NOT NULL)
        AND (chapter_id IS NULL OR novel_id IS NOT NULL))
);
CREATE OR REPLACE TRIGGER social_post_print BEFORE INSERT ON social_post
    FOR EACH ROW WHEN (NEW.kind = 'QUOTE') EXECUTE FUNCTION bind_quote_print();
CREATE INDEX IF NOT EXISTS social_post_print ON social_post (print_id) WHERE print_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS social_post_feed ON social_post (published_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS social_post_author ON social_post (author_id, published_at DESC, id DESC);
CREATE UNIQUE INDEX IF NOT EXISTS social_post_quote_once ON social_post (quote_id) WHERE quote_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_post_review_once ON social_post (review_id) WHERE review_id IS NOT NULL;

-- An uploaded image waits without a post until one binds it; a post that goes leaves its images to the orphan job.
CREATE TABLE IF NOT EXISTS social_media (
    id bigserial PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    post_id bigint REFERENCES social_post ON DELETE SET NULL,
    position smallint CHECK (position BETWEEN 0 AND 3),
    url varchar(512) NOT NULL,
    width int NOT NULL CHECK (width > 0),
    height int NOT NULL CHECK (height > 0),
    colour int NOT NULL,
    alt varchar(500),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (post_id, position)
);
CREATE INDEX IF NOT EXISTS social_media_owner ON social_media (owner_id, created_at DESC);
CREATE INDEX IF NOT EXISTS social_media_orphan ON social_media (created_at) WHERE post_id IS NULL;

-- « Masquer »: the posts a member no longer wants to see.
CREATE TABLE IF NOT EXISTS social_hidden_post (
    owner_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    post_id bigint NOT NULL REFERENCES social_post ON DELETE CASCADE,
    PRIMARY KEY (owner_id, post_id)
);

-- The profile's customisation, here because the pinned quote refers to social_post.
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS show_comments boolean NOT NULL DEFAULT false;
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS show_stats boolean NOT NULL DEFAULT false;
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS accent varchar(16)
    CHECK (accent IN ('none', 'crimson', 'ember', 'amber', 'emerald', 'azure', 'violet'));
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS pinned_post_id bigint REFERENCES social_post ON DELETE SET NULL;
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS terms_accepted_at timestamptz;
-- How far a member lets the spoiler gate go: by their reading, on every novel, or only on what is marked.
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS spoiler_mode varchar(8) NOT NULL DEFAULT 'READING'
    CHECK (spoiler_mode IN ('READING', 'ALWAYS', 'NEVER'));

-- Keep the result id after removal so a retry never writes a deleted message again.
CREATE TABLE IF NOT EXISTS creation_receipt (
    author_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    operation varchar(32) NOT NULL,
    request_key varchar(128) NOT NULL,
    fingerprint varchar(64) NOT NULL,
    result_id bigint NOT NULL,
    PRIMARY KEY (author_id, operation, request_key)
);

-- Retain the key after withdrawal so an offline retry cannot publish the text again.
CREATE TABLE IF NOT EXISTS social_post_receipt (
    author_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    request_key varchar(128) NOT NULL,
    fingerprint varchar(64) NOT NULL,
    post_id bigint REFERENCES social_post ON DELETE SET NULL,
    PRIMARY KEY (author_id, request_key)
);
CREATE INDEX IF NOT EXISTS social_post_receipt_post ON social_post_receipt (post_id);

CREATE TABLE IF NOT EXISTS social_reaction (
    post_id bigint NOT NULL REFERENCES social_post ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    PRIMARY KEY (post_id, user_id)
);

CREATE TABLE IF NOT EXISTS social_reply (
    id bigserial PRIMARY KEY,
    post_id bigint NOT NULL REFERENCES social_post,
    author_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    body varchar(2000) NOT NULL,
    published_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    -- Older writers omit this flag and must keep the original profile check.
    legacy_private boolean NOT NULL DEFAULT true,
    hidden_at timestamptz,
    parent_id bigint REFERENCES social_reply,
    gif_url varchar(500),
    gif_preview_url varchar(500),
    gif_id varchar(100),
    gif_width integer CHECK (gif_width >= 0),
    gif_height integer CHECK (gif_height >= 0),
    is_spoiler boolean NOT NULL DEFAULT false,
    moderator_spoiler boolean NOT NULL DEFAULT false,
    spoiler boolean GENERATED ALWAYS AS (is_spoiler OR moderator_spoiler) VIRTUAL,
    edited_at timestamptz,
    deleted_at timestamptz
);
CREATE INDEX IF NOT EXISTS social_reply_thread ON social_reply (post_id, id);
CREATE INDEX IF NOT EXISTS social_reply_roots ON social_reply (post_id, published_at DESC, id DESC) WHERE parent_id IS NULL;
CREATE INDEX IF NOT EXISTS social_reply_parent ON social_reply (parent_id, published_at, id) WHERE parent_id IS NOT NULL;

CREATE OR REPLACE FUNCTION social_post_marked(declared boolean, quote_mark boolean, review_mark boolean)
RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
    SELECT declared OR coalesce(quote_mark, false) OR coalesce(review_mark, false)
$$;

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

CREATE OR REPLACE TRIGGER social_detach_review BEFORE DELETE ON review
    FOR EACH ROW EXECUTE FUNCTION social_detach_source();

-- A report is about a member, a post, or a reply under a post, which keeps its post too; removed content leaves its
-- report with a NULL id. Detail of REPLY: db/migrations/2026-12-08_18_social_privacy.sql
CREATE TABLE IF NOT EXISTS social_report (
    id bigserial PRIMARY KEY,
    reporter_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    member_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    kind varchar(6) NOT NULL CONSTRAINT social_report_kind_check CHECK (kind IN ('MEMBER', 'POST', 'REPLY')),
    post_id bigint REFERENCES social_post ON DELETE SET NULL,
    reply_id bigint REFERENCES social_reply ON DELETE SET NULL,
    reason varchar(1000),
    reason_code varchar(16) CHECK (reason_code IN ('SPOILER', 'HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'OTHER')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    reviewed_at timestamptz,
    CONSTRAINT social_report_shape_check CHECK (reporter_id <> member_id
        AND (kind IN ('POST', 'REPLY') OR post_id IS NULL)
        AND (kind = 'REPLY' OR reply_id IS NULL)),
    CONSTRAINT social_report_reason_check CHECK (reason_code IS NOT NULL OR reason IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS report_reader_post ON social_report (reporter_id, post_id) WHERE kind = 'POST';
CREATE INDEX IF NOT EXISTS report_reader_reply ON social_report (reporter_id, reply_id) WHERE kind = 'REPLY';
-- The functions below hide a reported comment or review by its target, which the reports consolidated further down fill.
ALTER TABLE social_report ADD COLUMN IF NOT EXISTS target_id bigint;

CREATE TABLE IF NOT EXISTS social_notice (
    id bigserial PRIMARY KEY,
    seq bigint NOT NULL DEFAULT nextval('notification_seq'),
    follow_id bigint NOT NULL REFERENCES social_follow ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    actor_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    kind varchar(24) NOT NULL CHECK (kind IN ('NEW_FOLLOWER', 'FOLLOW_REQUEST', 'FOLLOW_REQUEST_ACCEPTED')),
    is_read boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX IF NOT EXISTS social_notice_bell ON social_notice (user_id, seq DESC);

-- The readers a member asked not to be suggested again; removing the row undoes it.
CREATE TABLE IF NOT EXISTS social_suggestion_dismissal (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    member_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    dismissed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (user_id <> member_id),
    PRIMARY KEY (user_id, member_id)
);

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

-- Approved readers retain access to a private author's posts after both sides of the follow have gone.
CREATE TABLE IF NOT EXISTS social_retained_reader (
    author_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    viewer_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    PRIMARY KEY (author_id, viewer_id),
    CHECK (author_id <> viewer_id)
);
CREATE INDEX IF NOT EXISTS social_retained_viewer ON social_retained_reader (viewer_id);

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

-- Limit the working set to ids and dates. For a single gesture only its target and root need checking.
CREATE OR REPLACE FUNCTION social_discussion(viewer bigint, post bigint, focus bigint DEFAULT NULL, deliberate boolean DEFAULT false)
RETURNS TABLE(id bigint, parent_id bigint, published_at timestamptz)
LANGUAGE sql STABLE AS $$
    WITH allowed AS MATERIALIZED (
        SELECT r.id, r.parent_id, r.published_at, r.deleted_at
        FROM social_reply r
        WHERE r.post_id = post
            AND (focus IS NULL OR r.id IN (focus, (SELECT x.parent_id FROM social_reply x WHERE x.id = focus)))
            AND r.author_id NOT IN (SELECT member_id FROM social_restrictions_for(viewer) WHERE NOT deliberate OR blocked)
            AND (r.hidden_at IS NULL OR r.author_id = viewer)
            AND (NOT r.legacy_private OR social_in_audience(viewer, r.author_id))
            AND (deliberate OR r.id NOT IN (
                SELECT reply_id FROM social_report WHERE reporter_id = viewer AND kind = 'REPLY' AND reply_id IS NOT NULL)))
    SELECT a.id, a.parent_id, a.published_at FROM allowed a
    WHERE a.deleted_at IS NULL AND (a.parent_id IS NULL OR a.parent_id IN (SELECT root.id FROM allowed root WHERE root.parent_id IS NULL))
$$;

-- A removed root anchors its replies, but its audience, blocks and reports still apply to the whole thread.
CREATE OR REPLACE FUNCTION social_reply_visible(viewer bigint, entry social_reply, reporting boolean DEFAULT false)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT FROM social_discussion(viewer, entry.post_id, entry.id, reporting) r WHERE r.id = entry.id)
$$;

-- Within an author's audience, apply the same moderation and personal restrictions to a post and its replies. A reported
-- review leaves with the posts that share it.
CREATE OR REPLACE FUNCTION social_post_allowed(viewer bigint, entry social_post) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT (entry.hidden_at IS NULL OR entry.author_id = viewer)
        AND NOT EXISTS (SELECT 1 FROM social_report WHERE reporter_id = viewer AND post_id = entry.id AND kind = 'POST')
        AND (entry.review_id IS NULL OR NOT EXISTS (
            SELECT 1 FROM social_report WHERE reporter_id = viewer AND target_id = entry.review_id AND kind = 'REVIEW'))
        AND NOT EXISTS (SELECT 1 FROM social_hidden_post WHERE owner_id = viewer AND post_id = entry.id)
$$;

-- Only readers with at least one visible reply can still see the placeholder for a withdrawn thread.
CREATE OR REPLACE FUNCTION social_post_listed(viewer bigint, entry social_post) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT social_post_allowed(viewer, entry)
        AND (entry.deleted_at IS NULL OR EXISTS (
            SELECT FROM social_discussion(viewer, entry.id)))
$$;

-- A direct visit can open a muted profile. Automatic surfaces also respect mutes of the post author.
CREATE OR REPLACE FUNCTION social_post_access(viewer bigint, entry social_post, deliberate boolean)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT social_post_listed(viewer, entry)
        AND CASE WHEN deliberate AND EXISTS (SELECT FROM users WHERE id = entry.author_id AND deleted_at IS NULL)
            THEN social_can_visit(viewer, entry.author_id) ELSE social_can_read(viewer, entry.author_id) END
$$;

CREATE OR REPLACE FUNCTION social_comment_access(viewer bigint, message bigint, deliberate boolean)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT FROM social_reply r JOIN social_post p ON p.id = r.post_id
        WHERE r.id = message AND social_post_access(viewer, p, deliberate) AND social_reply_visible(viewer, r, deliberate))
$$;

-- The author of a live comment and the one of the thread it stands in: a discussion shows it to who sees them both.
CREATE OR REPLACE FUNCTION comment_authors(source text, message bigint) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT unnest(ARRAY[c.user_id, root.user_id]) FROM chapter_comment c LEFT JOIN chapter_comment root ON root.id = c.parent_id
    WHERE source = 'CHAPTER_COMMENT' AND c.id = message AND c.deleted_at IS NULL
    UNION ALL
    SELECT unnest(ARRAY[a.user_id, root.user_id]) FROM passage_annotation a LEFT JOIN passage_annotation root ON root.id = a.parent_id
    WHERE source = 'PASSAGE_COMMENT' AND a.id = message AND a.deleted_at IS NULL AND a.kind = 'COMMENT'
        AND NOT a.is_private
    UNION ALL
    SELECT unnest(ARRAY[r.author_id, root.author_id]) FROM social_reply r LEFT JOIN social_reply root ON root.id = r.parent_id
    WHERE source = 'POST_COMMENT' AND r.id = message AND r.deleted_at IS NULL
$$;

-- A reported comment leaves the reader who reported it, as a reported post does, and takes the thread it opened along.
CREATE OR REPLACE FUNCTION comment_reported(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM social_report WHERE reporter_id = viewer AND kind = CASE WHEN source = 'POST_COMMENT' THEN 'REPLY' ELSE source END
        AND target_id IN (message, CASE source
            WHEN 'POST_COMMENT' THEN (SELECT parent_id FROM social_reply WHERE id = message)
            WHEN 'CHAPTER_COMMENT' THEN (SELECT parent_id FROM chapter_comment WHERE id = message)
            WHEN 'PASSAGE_COMMENT' THEN (SELECT parent_id FROM passage_annotation WHERE id = message) END))
$$;

-- What shows by itself leaves out blocks, the viewer's own mutes and what they reported; nothing for a comment that is
-- gone.
CREATE OR REPLACE FUNCTION comment_can_read(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN source = 'POST_COMMENT' THEN social_comment_access(viewer, message, false)
        ELSE coalesce(bool_and(NOT social_hidden(viewer, author)), false) AND NOT comment_reported(viewer, source, message) END
    FROM comment_authors(source, message) author
$$;

-- A deliberate gesture, such as a reply, a reaction or a report, stops at a block only: a mute limits nothing.
CREATE OR REPLACE FUNCTION comment_can_visit(viewer bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN source = 'POST_COMMENT' THEN social_comment_access(viewer, message, true)
        ELSE coalesce(bool_and(NOT social_blocked(viewer, author)), false) END
    FROM comment_authors(source, message) author
$$;

-- A reply shown outside its thread keeps the protection of its live root.
CREATE OR REPLACE FUNCTION comment_marked(source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(CASE source
        WHEN 'POST_COMMENT' THEN (SELECT c.spoiler OR p.spoiler FROM social_reply c
            LEFT JOIN social_reply p ON p.id = c.parent_id AND p.deleted_at IS NULL WHERE c.id = message)
        WHEN 'CHAPTER_COMMENT' THEN (SELECT c.spoiler OR p.spoiler FROM chapter_comment c
            LEFT JOIN chapter_comment p ON p.id = c.parent_id AND p.deleted_at IS NULL WHERE c.id = message)
        WHEN 'PASSAGE_COMMENT' THEN (SELECT c.spoiler OR p.spoiler FROM passage_annotation c
            LEFT JOIN passage_annotation p ON p.id = c.parent_id AND p.deleted_at IS NULL WHERE c.id = message)
        END, false)
$$;

-- The bell leaves out the members its owner hides, what they reported, and the whole threads these opened, as the
-- discussion does. A line whose comment is gone keeps the test on its actor alone.
CREATE OR REPLACE FUNCTION notification_visible(recipient bigint, actor bigint, source text, message bigint) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT NOT social_hidden(recipient, actor)
        AND (source IS DISTINCT FROM 'POST_COMMENT' OR social_comment_access(recipient, message, false))
        AND NOT EXISTS (SELECT 1 FROM comment_authors(source, message) author WHERE social_hidden(recipient, author))
        AND NOT comment_reported(recipient, source, message)
$$;

CREATE TABLE IF NOT EXISTS dm_settings (
    user_id bigint PRIMARY KEY REFERENCES users ON DELETE CASCADE,
    audience varchar(12) CHECK (audience IN ('EVERYONE', 'FOLLOWING', 'NOBODY')),
    read_receipts boolean NOT NULL DEFAULT true,
    push_previews boolean NOT NULL DEFAULT true
);

CREATE TABLE IF NOT EXISTS dm_conversation (
    id bigserial PRIMARY KEY,
    kind varchar(8) NOT NULL DEFAULT 'DIRECT' CHECK (kind IN ('DIRECT', 'GROUP')),
    direct_low bigint REFERENCES users ON DELETE CASCADE,
    direct_high bigint REFERENCES users ON DELETE CASCADE,
    first_sender bigint REFERENCES users ON DELETE CASCADE,
    started_at timestamptz,
    stranger boolean NOT NULL DEFAULT false,
    CHECK ((kind = 'DIRECT' AND direct_low IS NOT NULL AND direct_high IS NOT NULL AND direct_low < direct_high)
        OR (kind = 'GROUP' AND direct_low IS NULL AND direct_high IS NULL)),
    CHECK ((first_sender IS NULL) = (started_at IS NULL)),
    UNIQUE (direct_low, direct_high)
);
CREATE INDEX IF NOT EXISTS dm_stranger_starts ON dm_conversation (first_sender, started_at) WHERE stranger;

CREATE TABLE IF NOT EXISTS dm_member (
    conversation_id bigint NOT NULL REFERENCES dm_conversation ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    role varchar(8) NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('OWNER', 'MEMBER')),
    state varchar(8) NOT NULL DEFAULT 'ACTIVE' CHECK (state IN ('ACTIVE', 'REQUEST', 'DECLINED')),
    muted boolean NOT NULL DEFAULT false,
    pinned boolean NOT NULL DEFAULT false,
    archived boolean NOT NULL DEFAULT false,
    read_id bigint NOT NULL DEFAULT 0,
    delivered_id bigint NOT NULL DEFAULT 0,
    seen_id bigint NOT NULL DEFAULT 0,
    alert_after_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (conversation_id, user_id)
);
CREATE INDEX IF NOT EXISTS dm_member_inbox ON dm_member (user_id, state, archived, pinned, conversation_id);

CREATE TABLE IF NOT EXISTS dm_message (
    id bigserial PRIMARY KEY,
    conversation_id bigint NOT NULL,
    sender_id bigint NOT NULL,
    client_id uuid NOT NULL,
    fingerprint char(64) NOT NULL,
    kind varchar(8) NOT NULL CONSTRAINT dm_message_kind_check
        CHECK (kind IN ('TEXT', 'GIF', 'NOVEL', 'CHAPTER', 'QUOTE', 'POST')),
    body varchar(2000),
    is_spoiler boolean NOT NULL DEFAULT false,
    gif_url varchar(2048),
    gif_preview_url varchar(2048),
    gif_id varchar(100),
    gif_width integer CHECK (gif_width >= 0),
    gif_height integer CHECK (gif_height >= 0),
    novel_id bigint,
    chapter_id bigint,
    quote_id bigint,
    print_id bigint REFERENCES quote_print DEFERRABLE INITIALLY DEFERRED,
    block_index integer,
    novel_title text,
    chapter_number integer,
    cover_url text,
    quote_text text,
    -- A shared post keeps only its id: each reader of the message reads it live, with their own rights to it.
    post_id bigint,
    reply_to_id bigint,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    edited_at timestamptz,
    removed_at timestamptz,
    UNIQUE (sender_id, client_id),
    UNIQUE (conversation_id, id),
    FOREIGN KEY (conversation_id, sender_id) REFERENCES dm_member ON DELETE CASCADE,
    FOREIGN KEY (conversation_id, reply_to_id) REFERENCES dm_message (conversation_id, id) ON DELETE CASCADE,
    -- A quote the team removed keeps its print, for the team to bring it back whole.
    CONSTRAINT dm_message_print_check CHECK ((quote_id IS NULL) = (print_id IS NULL)),
    CONSTRAINT dm_message_content_check CHECK (removed_at IS NOT NULL OR CASE kind
        WHEN 'TEXT' THEN body IS NOT NULL AND length(body) BETWEEN 1 AND 2000
        WHEN 'GIF' THEN gif_url IS NOT NULL
        WHEN 'NOVEL' THEN novel_id IS NOT NULL
        WHEN 'CHAPTER' THEN novel_id IS NOT NULL AND chapter_id IS NOT NULL
        WHEN 'QUOTE' THEN CASE WHEN post_id IS NULL
            THEN novel_id IS NOT NULL AND chapter_id IS NOT NULL AND quote_id IS NOT NULL AND quote_text IS NOT NULL
            ELSE novel_id IS NULL AND chapter_id IS NULL AND quote_id IS NULL AND quote_text IS NULL END
        WHEN 'POST' THEN post_id IS NOT NULL END)
);

CREATE OR REPLACE TRIGGER dm_message_print BEFORE INSERT ON dm_message
    FOR EACH ROW WHEN (NEW.kind = 'QUOTE' AND NEW.post_id IS NULL AND NEW.removed_at IS NULL) EXECUTE FUNCTION bind_quote_print();
CREATE INDEX IF NOT EXISTS dm_message_print ON dm_message (print_id) WHERE print_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS dm_message_quote ON dm_message (quote_id) WHERE quote_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS dm_message_post ON dm_message (post_id) WHERE post_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS dm_hidden (
    message_id bigint NOT NULL REFERENCES dm_message ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    PRIMARY KEY (message_id, user_id)
);

CREATE TABLE IF NOT EXISTS dm_reaction (
    message_id bigint NOT NULL REFERENCES dm_message ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    emoji text NOT NULL,
    PRIMARY KEY (message_id, user_id)
);

CREATE TABLE IF NOT EXISTS dm_mention (
    message_id bigint NOT NULL REFERENCES dm_message ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    handle varchar(255) NOT NULL, -- the pseudo as typed
    PRIMARY KEY (message_id, user_id)
);

-- The sync of a member's reading between their devices (module sync). Every member_* row is named by natural keys,
-- the family key of its source and its address, a category's uuid, a preference's key, so that nothing the catalogue
-- does removes or rewrites it; edition_id and chapter_id only cache the catalogue's row at that address. Each value
-- group carries the stamp of its last change (*_changed_at, a hybrid logical clock in epoch milliseconds, 0 = never
-- set), which the latest change wins by, and the device whose change of it won last (*_changed_by), which an equal
-- stamp falls to; a row of one group keeps it in changed_by. seq numbers the rows a member's syncs changed, one after
-- the other, so that a device pulls what changed after the last seq it saw; member_sync_state holds the last one, and
-- its row lock serialises the syncs of one member.
CREATE TABLE IF NOT EXISTS member_sync_state (
    user_id  bigint PRIMARY KEY REFERENCES users ON DELETE CASCADE,
    last_seq bigint NOT NULL DEFAULT 0
);

-- The batches applied in the last 14 days, so that a batch sent again after its answer was lost applies once, and
-- the last one each device saw acknowledged: a device that names a batch the server no longer knows was restored
-- from a backup and starts over.
CREATE TABLE IF NOT EXISTS sync_batch (
    user_id    bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    batch_id   uuid   NOT NULL,
    device_id  uuid   NOT NULL,
    applied_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, batch_id)
);

CREATE INDEX IF NOT EXISTS sync_batch_applied ON sync_batch (applied_at);

CREATE TABLE IF NOT EXISTS sync_device (
    user_id       bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    device_id     uuid   NOT NULL,
    last_batch_id uuid   NOT NULL,
    last_seen_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, device_id)
);

-- The novels of a member, with the snapshot a shelf shows before the catalogue knows them.
CREATE TABLE IF NOT EXISTS member_novel (
    id                       bigserial PRIMARY KEY,
    user_id                  bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    source                   varchar(200) NOT NULL,
    address                  varchar(512) NOT NULL,
    title                    varchar(255) NOT NULL,
    author                   varchar(255),
    cover_url                varchar(500),
    status                   smallint,
    favorite_at              timestamptz,
    favorite_changed_at      bigint NOT NULL DEFAULT 0,
    notes                    text NOT NULL DEFAULT '',
    notes_changed_at         bigint NOT NULL DEFAULT 0,
    chapter_flags            bigint NOT NULL DEFAULT 0,
    chapter_flags_changed_at bigint NOT NULL DEFAULT 0,
    moved_to_source          varchar(200),
    moved_to_address         varchar(512),
    moved_changed_at         bigint NOT NULL DEFAULT 0,
    custom_cover             char(64),
    custom_cover_changed_at  bigint NOT NULL DEFAULT 0,
    edition_id               bigint REFERENCES novel_editions ON DELETE SET NULL,
    favorite_changed_by      uuid,
    notes_changed_by         uuid,
    chapter_flags_changed_by uuid,
    moved_changed_by         uuid,
    custom_cover_changed_by  uuid,
    seq                      bigint NOT NULL,
    CONSTRAINT member_novel_address_uq UNIQUE (user_id, source, address)
);

CREATE INDEX IF NOT EXISTS member_novel_seq ON member_novel (user_id, seq);
CREATE INDEX IF NOT EXISTS member_novel_edition_in_library ON member_novel (edition_id) WHERE favorite_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS member_novel_edition ON member_novel (edition_id, user_id);
CREATE INDEX IF NOT EXISTS member_novel_custom_cover ON member_novel (user_id, custom_cover)
    WHERE custom_cover IS NOT NULL;
-- The novels the catalogue does not hold yet, which a report that creates their edition links
-- (2026-12-16_26_local_first).
CREATE INDEX IF NOT EXISTS member_novel_unlinked ON member_novel (source, address) WHERE edition_id IS NULL;

-- The chapters of a member's novels they marked, positioned, read or finished; read_duration_ms adds the reading
-- time of every device.
CREATE TABLE IF NOT EXISTS member_chapter (
    id                   bigserial PRIMARY KEY,
    member_novel_id      bigint NOT NULL REFERENCES member_novel ON DELETE CASCADE,
    user_id              bigint NOT NULL,
    address              varchar(2000) NOT NULL,
    name                 varchar(255) NOT NULL,
    number               real NOT NULL,
    read                 boolean NOT NULL DEFAULT false,
    read_changed_at      bigint NOT NULL DEFAULT 0,
    bookmark             boolean NOT NULL DEFAULT false,
    bookmark_changed_at  bigint NOT NULL DEFAULT 0,
    finished_at          timestamptz,
    finished_changed_at  bigint NOT NULL DEFAULT 0,
    block                int NOT NULL DEFAULT 0,
    block_offset         int NOT NULL DEFAULT 0,
    position_changed_at  bigint NOT NULL DEFAULT 0,
    last_read_at         timestamptz,
    last_read_changed_at bigint NOT NULL DEFAULT 0,
    read_duration_ms     bigint NOT NULL DEFAULT 0,
    chapter_id           bigint REFERENCES chapters ON DELETE SET NULL,
    read_changed_by      uuid,
    bookmark_changed_by  uuid,
    finished_changed_by  uuid,
    position_changed_by  uuid,
    last_read_changed_by uuid,
    seq                  bigint NOT NULL,
    chapter_ordinal      integer,
    CONSTRAINT member_chapter_address_uq UNIQUE (member_novel_id, address)
);

CREATE INDEX IF NOT EXISTS member_chapter_seq ON member_chapter (user_id, seq);
CREATE INDEX IF NOT EXISTS member_chapter_read ON member_chapter (user_id, chapter_id) WHERE read;
CREATE INDEX IF NOT EXISTS member_chapter_chapter ON member_chapter (chapter_id) WHERE chapter_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS member_chapter_finished ON member_chapter (user_id, finished_at DESC)
    WHERE finished_at IS NOT NULL;

-- The catalogue assigns an immutable ordinal within an edition. The device's own number may differ.
CREATE OR REPLACE FUNCTION member_chapter_position() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.chapter_id IS NULL THEN
        NEW.chapter_ordinal := NULL;
    ELSIF TG_OP = 'INSERT' OR NEW.chapter_id IS DISTINCT FROM OLD.chapter_id THEN
        NEW.chapter_ordinal := (SELECT chapter_number FROM chapters WHERE id = NEW.chapter_id);
    END IF;
    RETURN NEW;
END
$$;

CREATE OR REPLACE TRIGGER member_chapter_position BEFORE INSERT OR UPDATE OF chapter_id ON member_chapter
    FOR EACH ROW EXECUTE FUNCTION member_chapter_position();

CREATE INDEX IF NOT EXISTS member_chapter_read_position ON member_chapter (member_novel_id, chapter_ordinal DESC)
    INCLUDE (chapter_id) WHERE read;

-- Every finish of a member's chapters, which their reading days, streaks, calendar and hours count: member_chapter keeps
-- the last one alone (2026-12-23_44_chapter_finishes).
CREATE TABLE IF NOT EXISTS member_chapter_finish (
    member_chapter_id bigint NOT NULL REFERENCES member_chapter ON DELETE CASCADE,
    finished_at       timestamptz NOT NULL,
    PRIMARY KEY (member_chapter_id, finished_at)
);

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

-- The categories of a member. A deletion is final; merged_into names the category of the same name it was merged
-- into, and a category a membership named before its own row arrived waits with an empty name, stamped 0.
CREATE TABLE IF NOT EXISTS member_category (
    id                  bigserial PRIMARY KEY,
    user_id             bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    uuid                uuid NOT NULL,
    name                varchar(100) NOT NULL,
    name_changed_at     bigint NOT NULL DEFAULT 0,
    position            int NOT NULL,
    position_changed_at bigint NOT NULL DEFAULT 0,
    flags               bigint NOT NULL DEFAULT 0,
    flags_changed_at    bigint NOT NULL DEFAULT 0,
    deleted_at          bigint,
    merged_into         uuid,
    name_changed_by     uuid,
    position_changed_by uuid,
    flags_changed_by    uuid,
    seq                 bigint NOT NULL,
    CONSTRAINT member_category_uuid_uq UNIQUE (user_id, uuid),
    -- The pair a shared shelf names: one of its member's own categories (2026-12-16_26_local_first).
    CONSTRAINT member_category_user_id_uq UNIQUE (user_id, id)
);

CREATE INDEX IF NOT EXISTS member_category_seq ON member_category (user_id, seq);

-- The categories a member shows on their profile; deleting one, or merging it into another, unshares it.
CREATE TABLE IF NOT EXISTS social_shared_shelf (
    user_id bigint NOT NULL,
    shelf_id bigint NOT NULL,
    PRIMARY KEY (user_id, shelf_id),
    FOREIGN KEY (user_id, shelf_id) REFERENCES member_category (user_id, id) ON DELETE CASCADE
);

-- Whether a novel is filed under a category; a removal stays as member = false, so that it reaches every device.
CREATE TABLE IF NOT EXISTS member_novel_category (
    member_novel_id bigint NOT NULL REFERENCES member_novel ON DELETE CASCADE,
    category_id     bigint NOT NULL REFERENCES member_category ON DELETE CASCADE,
    user_id         bigint NOT NULL,
    member          boolean NOT NULL,
    changed_at      bigint NOT NULL,
    changed_by      uuid,
    seq             bigint NOT NULL,
    PRIMARY KEY (member_novel_id, category_id)
);

CREATE INDEX IF NOT EXISTS member_novel_category_seq ON member_novel_category (user_id, seq);
CREATE INDEX IF NOT EXISTS member_novel_category_category ON member_novel_category (category_id);

-- The clears of a member's history: every reading stamped before at is cleared, those a device sends late included.
-- An empty source and address clear the whole history.
CREATE TABLE IF NOT EXISTS member_history_clear (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    source  varchar(200) NOT NULL DEFAULT '',
    address varchar(512) NOT NULL DEFAULT '',
    at      bigint NOT NULL,
    seq     bigint NOT NULL,
    PRIMARY KEY (user_id, source, address)
);

CREATE INDEX IF NOT EXISTS member_history_clear_seq ON member_history_clear (user_id, seq);

-- The settings that follow a member between their devices.
CREATE TABLE IF NOT EXISTS member_preference (
    user_id    bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    key        varchar(40) NOT NULL,
    value      jsonb NOT NULL,
    changed_at bigint NOT NULL,
    changed_by uuid,
    seq        bigint NOT NULL,
    PRIMARY KEY (user_id, key)
);

CREATE INDEX IF NOT EXISTS member_preference_seq ON member_preference (user_id, seq);

-- The images of a member's custom covers, by the SHA-256 of their bytes, which member_novel.custom_cover names; an
-- image no novel names any more goes a day after its upload.
CREATE TABLE IF NOT EXISTS member_cover (
    user_id    bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    sha256     char(64) NOT NULL,
    path       varchar(255) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, sha256)
);

CREATE INDEX IF NOT EXISTS member_cover_created ON member_cover (created_at);

-- Only a chapter can cause a refusal. Check the work across editions, then seek the read positions of this edition.
CREATE OR REPLACE FUNCTION spoiler_open(viewer bigint, author bigint, chapter bigint) RETURNS boolean
LANGUAGE plpgsql STABLE AS $$
BEGIN
    IF chapter IS NULL OR viewer = author THEN
        RETURN true;
    END IF;

    RETURN (
        SELECT CASE
            WHEN pref.spoiler_mode = 'NEVER' THEN true
            WHEN coalesce(pref.spoiler_mode, 'READING') = 'READING' AND NOT EXISTS (
                SELECT 1 FROM novel_editions e JOIN member_novel n ON n.edition_id = e.id AND n.user_id = viewer
                WHERE e.novel_id = place.novel_id AND (n.favorite_at IS NOT NULL OR (
                    SELECT true FROM member_chapter m WHERE m.member_novel_id = n.id AND m.read
                    ORDER BY m.chapter_ordinal DESC LIMIT 1
                ))
            ) THEN true
            ELSE EXISTS (
                SELECT 1 FROM member_novel n
                CROSS JOIN LATERAL (
                    SELECT 1 FROM member_chapter m
                    WHERE m.member_novel_id = n.id AND m.read AND m.chapter_ordinal >= place.chapter_number
                        AND (m.chapter_id = place.id OR (
                            SELECT later.edition_id = place.edition_id AND NOT later.listed_late
                                AND (later.source_number IS NULL OR place.source_number IS NULL
                                    OR later.source_number >= place.source_number)
                            FROM chapters later WHERE later.id = m.chapter_id
                        ))
                    ORDER BY m.chapter_ordinal DESC LIMIT 1
                ) progress
                WHERE n.edition_id = place.edition_id AND n.user_id = viewer
            )
        END
        FROM (VALUES (viewer, chapter)) AS target(reader_id, chapter_id)
        LEFT JOIN chapters place ON place.id = target.chapter_id
        LEFT JOIN social_preference pref ON pref.user_id = target.reader_id
    );
END
$$;

-- A preview has no reveal action. Even a reader past the chapter may only see their own marked words.
CREATE OR REPLACE FUNCTION spoiler_excerpt_open(viewer bigint, author bigint, chapter bigint, marked boolean)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT viewer = author OR (NOT marked AND spoiler_open(viewer, author, chapter))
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
        WHEN entry.post_id IS NOT NULL THEN EXISTS (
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

ALTER TABLE push_device ADD COLUMN IF NOT EXISTS direct_enabled boolean NOT NULL DEFAULT true;
ALTER TABLE push_device ADD COLUMN IF NOT EXISTS disabled_kinds varchar(512);

-- An unread reminder belongs in the inbox, but must never trigger delivery a second time.
ALTER TABLE notification ADD COLUMN IF NOT EXISTS reminder boolean NOT NULL DEFAULT false;
ALTER TABLE social_notice
    ALTER COLUMN follow_id DROP NOT NULL,
    DROP CONSTRAINT IF EXISTS social_notice_kind_check,
    ADD COLUMN IF NOT EXISTS post_id bigint REFERENCES social_post ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS reply_id bigint REFERENCES social_reply ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS conversation_id bigint REFERENCES dm_conversation ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS message_id bigint REFERENCES dm_message ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS reminder boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS review_id bigint REFERENCES review ON DELETE CASCADE;

ALTER TABLE social_notice ADD CONSTRAINT social_notice_kind_check CHECK (
    CASE kind
        WHEN 'FOLLOWED_POST' THEN follow_id IS NOT NULL AND num_nonnulls(post_id, review_id) = 1 AND reply_id IS NULL
        WHEN 'FOLLOWED_REPLY' THEN follow_id IS NOT NULL AND post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_MENTION' THEN post_id IS NOT NULL AND num_nonnulls(follow_id, review_id, reply_id) = 0
        WHEN 'POST_REPLY' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_COMMENT_REPLY' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_COMMENT_MENTION' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_COMMENT_REACTION' THEN post_id IS NOT NULL AND reply_id IS NOT NULL
        WHEN 'POST_LIKE' THEN post_id IS NOT NULL
        WHEN 'DM_REACTION' THEN conversation_id IS NOT NULL AND message_id IS NOT NULL
        WHEN 'DM_ACCEPTED' THEN conversation_id IS NOT NULL
        ELSE kind IN ('NEW_FOLLOWER','FOLLOW_REQUEST','FOLLOW_REQUEST_ACCEPTED') AND follow_id IS NOT NULL
    END
);

CREATE INDEX IF NOT EXISTS social_notice_unread ON social_notice (user_id, seq) WHERE NOT is_read;
CREATE INDEX IF NOT EXISTS social_notice_post ON social_notice (post_id) WHERE post_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS social_notice_conversation ON social_notice (conversation_id) WHERE conversation_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_follow ON social_notice (follow_id, kind)
    WHERE kind IN ('NEW_FOLLOWER', 'FOLLOW_REQUEST', 'FOLLOW_REQUEST_ACCEPTED');
CREATE INDEX IF NOT EXISTS social_notice_subscription ON social_notice (follow_id) WHERE follow_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_recipient_reply ON social_notice (reply_id, user_id) WHERE reply_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_publication ON social_notice (post_id, user_id)
    WHERE kind IN ('FOLLOWED_POST', 'POST_MENTION');
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_review ON social_notice (review_id, user_id) WHERE review_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_message ON social_notice (message_id) WHERE message_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS social_notice_like ON social_notice (post_id) WHERE kind = 'POST_LIKE' AND NOT is_read AND NOT reminder;

-- A reaction belongs to exactly one alert group. Removing it also removes its contribution to that group.
ALTER TABLE social_reaction ADD COLUMN IF NOT EXISTS notice_id bigint REFERENCES social_notice ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS social_reaction_notice ON social_reaction (notice_id, user_id) WHERE notice_id IS NOT NULL;

-- A reaction or a vote for belongs to the line of the bell that announced it, as a like does: the line names and counts
-- the people still behind it, instead of adding one at each gesture.
ALTER TABLE comment_reaction ADD COLUMN IF NOT EXISTS notice_id bigint REFERENCES notification ON DELETE SET NULL;
ALTER TABLE comment_vote ADD COLUMN IF NOT EXISTS notice_id bigint REFERENCES notification ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS comment_reaction_notice ON comment_reaction (notice_id, user_id) WHERE notice_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS comment_vote_notice ON comment_vote (notice_id, user_id) WHERE notice_id IS NOT NULL;

-- A follow edge is deleted on unfollow. The alert window must survive that deletion.
CREATE TABLE IF NOT EXISTS social_follow_alert (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    actor_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    kind varchar(24) NOT NULL,
    sent_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (user_id, actor_id, kind)
);

CREATE INDEX IF NOT EXISTS social_follow_alert_expiry ON social_follow_alert (sent_at);

CREATE OR REPLACE FUNCTION social_like_actors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT r.user_id FROM social_reaction r JOIN users u ON u.id = r.user_id
    WHERE r.notice_id = n.id AND u.deleted_at IS NULL AND NOT social_hidden(n.user_id, r.user_id)
$$;

-- Publication notices use the same audience at insertion, in the inbox and on a retry.
CREATE OR REPLACE FUNCTION social_publication_visible(viewer bigint, actor bigint, post bigint, reply bigint, book_review bigint)
RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT viewer <> actor AND social_can_read(viewer, actor) AND NOT social_muted(actor, viewer)
        AND EXISTS (SELECT FROM users WHERE id = actor AND deleted_at IS NULL)
        AND CASE WHEN post IS NULL THEN
            EXISTS (SELECT FROM review v WHERE v.id = book_review AND v.user_id = actor
                AND NOT EXISTS (SELECT FROM social_report WHERE reporter_id = viewer AND kind = 'REVIEW' AND target_id = v.id))
        ELSE
            EXISTS (SELECT FROM social_post p JOIN users u ON u.id = p.author_id
                WHERE p.id = post AND u.deleted_at IS NULL AND p.deleted_at IS NULL AND p.author_id <> viewer
                    AND social_post_allowed(viewer, p)
                    AND (p.author_id = actor OR (social_can_read(viewer, p.author_id) AND NOT social_muted(p.author_id, viewer))))
            AND (reply IS NULL OR EXISTS (SELECT FROM social_reply r WHERE r.id = reply AND r.post_id = post
                AND r.author_id = actor AND social_reply_visible(viewer, r)))
        END
$$;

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
            CASE WHEN r.id IS NULL THEN social_post_marked(p.is_spoiler, q.spoiler, v.spoiler)
                ELSE comment_marked('POST_COMMENT', r.id) END)
$$;

-- The vote for is the heart of a comment under a post. An emoji put there stands behind no line.
CREATE OR REPLACE FUNCTION social_comment_contributors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT u.id FROM comment_vote v JOIN users u ON u.id = v.user_id
    WHERE v.source_kind = 'POST_COMMENT' AND v.source_id = n.reply_id AND v.value > 0
        AND u.deleted_at IS NULL AND u.id <> n.user_id
$$;

CREATE OR REPLACE FUNCTION social_comment_reactors(n social_notice) RETURNS SETOF bigint
LANGUAGE sql STABLE AS $$
    SELECT actor FROM social_comment_contributors(n) actor WHERE NOT social_hidden(n.user_id, actor)
$$;

CREATE OR REPLACE FUNCTION social_notice_visible(n social_notice) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN n.reply_id IS NOT NULL AND EXISTS (
            SELECT FROM social_reply r JOIN social_reply root ON root.id = r.parent_id
            WHERE r.id = n.reply_id AND root.hidden_at IS NOT NULL) THEN false
        WHEN n.kind IN ('FOLLOWED_POST', 'FOLLOWED_REPLY', 'POST_MENTION') THEN
            social_publication_visible(n.user_id, n.actor_id, n.post_id, n.reply_id, n.review_id)
        WHEN n.reply_id IS NOT NULL THEN
            social_comment_access(n.user_id, n.reply_id, false)
            AND EXISTS (SELECT FROM social_reply r JOIN social_post p ON p.id = r.post_id
                WHERE r.id = n.reply_id AND p.id = n.post_id AND p.hidden_at IS NULL AND r.hidden_at IS NULL)
            AND CASE WHEN n.kind = 'POST_COMMENT_REACTION' THEN EXISTS (SELECT FROM social_comment_reactors(n))
                     ELSE NOT social_hidden(n.user_id, n.actor_id) END
            AND (n.kind <> 'POST_COMMENT_MENTION' OR EXISTS (
                SELECT FROM comment_mention WHERE source_kind = 'POST_COMMENT' AND source_id = n.reply_id AND mentioned_user_id = n.user_id))
        WHEN n.conversation_id IS NOT NULL THEN NOT social_blocked(n.user_id, n.actor_id)
            AND EXISTS (SELECT 1 FROM dm_member d WHERE d.user_id = n.user_id AND d.conversation_id = n.conversation_id
                        AND d.state = 'ACTIVE' AND NOT d.muted)
            AND (n.message_id IS NULL OR EXISTS (SELECT 1 FROM dm_message m JOIN dm_reaction r ON r.message_id = m.id
                WHERE m.id = n.message_id AND r.user_id = n.actor_id AND m.removed_at IS NULL
                    AND NOT EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = m.id AND h.user_id = n.user_id)))
        ELSE (CASE WHEN n.kind = 'POST_LIKE' THEN EXISTS (SELECT FROM social_like_actors(n))
                   ELSE NOT social_hidden(n.user_id, n.actor_id) END)
            AND (n.post_id IS NULL OR EXISTS (SELECT 1 FROM social_post p WHERE p.id = n.post_id
                AND social_post_listed(n.user_id, p) AND (n.kind <> 'POST_LIKE' OR p.deleted_at IS NULL)))
        END
$$;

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

-- Community safeguards and reports.
ALTER TABLE social_preference ADD COLUMN IF NOT EXISTS terms_version integer NOT NULL DEFAULT 1;

CREATE TABLE IF NOT EXISTS community_usage (
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    action varchar(32) NOT NULL,
    resets_at timestamptz NOT NULL,
    used integer NOT NULL,
    PRIMARY KEY (user_id, action)
);

-- Keep the existing visibility predicates while consolidating all reports on a durable target key.
ALTER TABLE social_report
    DROP CONSTRAINT IF EXISTS social_report_kind_check,
    DROP CONSTRAINT IF EXISTS social_report_reason_code_check,
    ALTER COLUMN kind TYPE varchar(24),
    ADD COLUMN IF NOT EXISTS target_id bigint,
    ADD COLUMN IF NOT EXISTS conversation_id bigint,
    ADD COLUMN IF NOT EXISTS legacy_dm_id bigint,
    ADD COLUMN IF NOT EXISTS evidence jsonb,
    ADD COLUMN IF NOT EXISTS expired_at timestamptz;
ALTER TABLE social_report ADD CONSTRAINT social_report_kind_check CHECK (
    kind IN ('MEMBER','POST','REPLY','CHAPTER_COMMENT','PASSAGE_COMMENT','REVIEW','MESSAGE','CONVERSATION')
);
ALTER TABLE social_report ADD CONSTRAINT social_report_reason_code_check CHECK (
    reason_code IN ('SPOILER','HARASSMENT','INAPPROPRIATE','SPAM','OTHER','IMPERSONATION')
);
UPDATE social_report SET target_id = CASE kind
    WHEN 'MEMBER' THEN member_id WHEN 'POST' THEN coalesce(post_id, -id) WHEN 'REPLY' THEN coalesce(reply_id, -id) END
WHERE target_id IS NULL;

-- An earlier report has no historical snapshot. Do not misrepresent today's content as the original.
DO $$
BEGIN
    IF to_regclass('dm_report') IS NOT NULL THEN
        LOCK TABLE dm_report IN ACCESS EXCLUSIVE MODE;
        PERFORM setval(pg_get_serial_sequence('social_report','id'),
            greatest((SELECT last_value FROM social_report_id_seq), coalesce((SELECT max(id) FROM dm_report), 1)));
        INSERT INTO social_report(reporter_id, member_id, kind, target_id, conversation_id, legacy_dm_id, reason, created_at, reviewed_at)
        SELECT r.reporter_id, CASE WHEN d.direct_low = r.reporter_id THEN d.direct_high ELSE d.direct_low END,
            CASE WHEN r.message_id IS NULL THEN 'CONVERSATION' ELSE 'MESSAGE' END,
            coalesce(r.message_id, r.conversation_id), r.conversation_id, r.id, r.reason, r.created_at, r.reviewed_at
        FROM dm_report r JOIN dm_conversation d ON d.id = r.conversation_id;
        IF (SELECT count(*) FROM dm_report) <> (SELECT count(*) FROM social_report WHERE legacy_dm_id IS NOT NULL) THEN
            RAISE EXCEPTION 'Incomplete message report migration';
        END IF;
        DROP TABLE dm_report;
    END IF;
END $$;

ALTER TABLE social_report ALTER COLUMN target_id SET NOT NULL;
-- One open report per reader and target. Detail: db/migrations/2026-12-21_35_repeat_reports.sql
CREATE UNIQUE INDEX IF NOT EXISTS report_one_per_reader ON social_report (reporter_id, kind, target_id)
    WHERE reviewed_at IS NULL AND expired_at IS NULL;
-- What a reader reported leaves them. Detail: db/migrations/2026-12-23_45_reported_contributions.sql
CREATE INDEX IF NOT EXISTS report_reader_content ON social_report (reporter_id, kind, target_id)
    WHERE kind IN ('CHAPTER_COMMENT', 'PASSAGE_COMMENT', 'REVIEW');
CREATE INDEX IF NOT EXISTS report_case ON social_report(kind, target_id, id DESC);
CREATE INDEX IF NOT EXISTS report_pending ON social_report(id DESC) WHERE reviewed_at IS NULL;
CREATE INDEX IF NOT EXISTS report_retention ON social_report(coalesce(reviewed_at, created_at)) WHERE expired_at IS NULL;

-- A private copy is shared only by reports of the same immutable URL.
CREATE TABLE IF NOT EXISTS report_image (
    source varchar(512) PRIMARY KEY,
    jpeg bytea NOT NULL
);
CREATE TABLE IF NOT EXISTS report_attachment (
    report_id bigint NOT NULL REFERENCES social_report ON DELETE CASCADE,
    source varchar(512) NOT NULL REFERENCES report_image ON DELETE RESTRICT,
    position smallint NOT NULL,
    PRIMARY KEY (report_id, position)
);
CREATE INDEX IF NOT EXISTS report_attachment_source ON report_attachment(source);

-- What each day added to the reading of a novel. member_chapter only holds the total of a chapter, so the time a member
-- read on a given day is lost unless it is written when their device sends it. A day is a day in UTC.
CREATE TABLE IF NOT EXISTS member_reading_day (
    member_novel_id  bigint NOT NULL REFERENCES member_novel ON DELETE CASCADE,
    day              date   NOT NULL,
    read_duration_ms bigint NOT NULL CHECK (read_duration_ms >= 0),
    PRIMARY KEY (member_novel_id, day)
);
CREATE INDEX IF NOT EXISTS member_reading_day_day_idx ON member_reading_day (day);

-- The accounts of the team and its friends, which the figures of the admin space can leave out.
ALTER TABLE users ADD COLUMN IF NOT EXISTS team boolean NOT NULL DEFAULT false;

-- A suspended member still reads, and publishes nothing until the end. One without an end is final.
CREATE TABLE IF NOT EXISTS member_suspension (
    id           bigserial PRIMARY KEY,
    user_id      bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    reason_code  varchar(16) NOT NULL
                 CHECK (reason_code IN ('SPOILER', 'HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'OTHER', 'IMPERSONATION')),
    started_at   timestamptz NOT NULL DEFAULT now(),
    ends_at      timestamptz CHECK (ends_at > started_at),
    lifted_at    timestamptz
);
CREATE INDEX IF NOT EXISTS member_suspension_user_idx ON member_suspension (user_id) WHERE lifted_at IS NULL;

-- What the team did, for its log, for the author it tells and to undo it. before_state holds what the action replaced.
CREATE TABLE IF NOT EXISTS moderation_action (
    id            bigserial PRIMARY KEY,
    kind          varchar(24) NOT NULL CHECK (kind IN ('DISMISSED', 'MARKED_SPOILER', 'HID_MESSAGE', 'HID_UNTIL_CHAPTER',
                      'CLEARED_PROFILE', 'WARNED', 'SUSPENDED', 'LIFTED_SUSPENSION', 'RENAMED', 'RESET_PASSWORD')),
    member_id     bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    admin_id      bigint REFERENCES users ON DELETE SET NULL,
    target_kind   varchar(24),
    target_id     bigint,
    reason_code   varchar(16)
                  CHECK (reason_code IN ('SPOILER', 'HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'OTHER', 'IMPERSONATION')),
    detail        varchar(255),
    before_state  jsonb,
    suspension_id bigint REFERENCES member_suspension ON DELETE SET NULL,
    message       varchar(1000),
    done_at       timestamptz NOT NULL DEFAULT now(),
    undone_at     timestamptz,
    mailed_at     timestamptz
);
CREATE INDEX IF NOT EXISTS moderation_action_member_idx ON moderation_action (member_id, id DESC);
CREATE INDEX IF NOT EXISTS moderation_action_unmailed_idx ON moderation_action (done_at)
    WHERE message IS NOT NULL AND mailed_at IS NULL AND undone_at IS NULL;

-- The views the figures of the admin space read, so that every page counts the same things. All days are days in UTC, and
-- a deleted account counts nowhere.

-- What a member read of a novel on a day, since they joined: an imported history is older than that. novel_key names a
-- novel the catalogue does not hold yet by its source and address.
CREATE OR REPLACE VIEW insight_reading AS
SELECT u.id AS user_id, u.team, mn.id AS member_novel_id, coalesce(e.source, mn.source) AS source, e.novel_id,
    coalesce(e.novel_id::text, mn.source || ':' || mn.address) AS novel_key, mn.title,
    fact.day, sum(fact.read_ms)::bigint AS read_ms, sum(fact.finished)::bigint AS finished
FROM (
    SELECT member_novel_id, day, read_duration_ms AS read_ms, 0 AS finished FROM member_reading_day
    UNION ALL
    SELECT mc.member_novel_id, (f.finished_at AT TIME ZONE 'UTC')::date, 0, 1
    FROM member_chapter_finish f JOIN member_chapter mc ON mc.id = f.member_chapter_id
) fact
JOIN member_novel mn ON mn.id = fact.member_novel_id
JOIN users u ON u.id = mn.user_id AND u.deleted_at IS NULL
LEFT JOIN novel_editions e ON e.id = mn.edition_id
WHERE fact.day >= u.created_at::date
GROUP BY u.id, mn.id, e.id, fact.day;

-- What members wrote for others to read, hidden messages included and withdrawn ones left out.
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

-- When each member last showed up, from their devices, their reading and their messages. The clock of a phone may run ahead.
CREATE OR REPLACE VIEW insight_presence AS
SELECT u.id AS user_id, u.team, u.created_at AT TIME ZONE 'UTC' AS joined_at, least(now(), greatest(u.created_at AT TIME ZONE 'UTC',
    (SELECT max(d.last_seen_at) FROM sync_device d WHERE d.user_id = u.id),
    (SELECT max(d.last_seen_at) FROM push_device d WHERE d.user_id = u.id),
    (SELECT max(mc.last_read_at) FROM member_chapter mc WHERE mc.user_id = u.id),
    (SELECT max(w.written_at) AT TIME ZONE 'UTC' FROM insight_writing w WHERE w.user_id = u.id))) AS last_seen_at
FROM users u WHERE u.deleted_at IS NULL;

-- Two sheets are one novel when their titles are the same letters: case, spaces and punctuation differ between sites.
CREATE OR REPLACE FUNCTION novel_title_key(title text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
    SELECT lower(regexp_replace(translate(title, '’‘“”«»–—…·', ''), '[[:space:][:punct:]]', '', 'g'))
$$;

-- The works another work of the catalogue doubles, which a merge makes one.
CREATE OR REPLACE VIEW duplicated_novel AS
SELECT keyed.novel_id, keyed.title_key FROM (
    SELECT id AS novel_id, novel_title_key(title) AS title_key, count(*) OVER (PARTITION BY novel_title_key(title)) AS sheets
    FROM novels
) keyed WHERE keyed.sheets > 1 AND keyed.title_key <> '';

CREATE TABLE IF NOT EXISTS schema_migration (
    name text PRIMARY KEY,
    applied_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO schema_migration (name) VALUES
    ('2026-12-16_26_local_first.sql'),
    ('2026-12-19_27_deleted_authors.sql'),
    ('2026-12-19_28_retained_replies.sql'),
    ('2026-12-19_29_creation_receipts.sql'),
    ('2026-12-19_30_review_spoilers.sql'),
    ('2026-12-19_31_direct_alerts.sql'),
    ('2026-12-19_32_social_visibility.sql'),
    ('2026-12-21_33_inbox_delivery.sql'),
    ('2026-12-21_34_community.sql'),
    ('2026-12-21_35_repeat_reports.sql'),
    ('2026-12-22_36_comment_visibility.sql'),
    ('2026-12-22_37_shown_novels.sql'),
    ('2026-12-22_38_comment_reactors.sql'),
    ('2026-12-22_39_member_read_at.sql'),
    ('2026-12-22_40_direct_mention_handle.sql'),
    ('2026-12-22_41_unique_pseudo.sql'),
    ('2026-12-22_42_report_rules.sql'),
    ('2026-12-22_43_longer_addresses.sql'),
    ('2026-12-23_44_chapter_finishes.sql'),
    ('2026-12-23_45_reported_contributions.sql'),
    ('2026-12-24_46_reading_days.sql'),
    ('2026-12-24_47_member_supervision.sql'),
    ('2026-12-24_48_moderation.sql'),
    ('2026-12-24_49_insight_views.sql'),
    ('2026-12-27_50_spoiler_gate.sql'),
    ('2026-12-27_51_follow_alerts.sql'),
    ('2026-12-27_52_post_edits.sql'),
    ('2026-12-27_53_post_comments.sql'),
    ('2026-12-27_54_message_spoilers.sql'),
    ('2026-12-29_55_answer_hearts.sql'),
    ('2026-12-30_56_quote_prints.sql'),
    ('2026-12-31_57_published_cards.sql'),
    ('2026-12-31_58_comment_spoilers.sql'),
    ('2026-12-31_59_message_cards.sql'),
    ('2027-01-01_60_source_names.sql')
ON CONFLICT (name) DO NOTHING;
