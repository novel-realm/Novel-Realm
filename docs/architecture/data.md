# The data model

The API keeps everything it knows in one PostgreSQL 18 database, whose schema is written by hand in SQL under `db/`. This page describes how that schema is built and changed, which module of the API writes each application table and the tables of each domain with their keys. The modules themselves are explained in [The API and its modules](api.md), and the reasons for a hand-written schema in [decision record 0006](../decisions/0006-write-the-schema-by-hand-with-replayable-migrations.md).

## Schema and migrations

`db/init/01_init.sql` creates the whole schema: the tables, their indexes and constraints, the sequence `notification_seq` and the SQL functions described below. Compose mounts `db/init/` as the init folder of the `postgres` service, so PostgreSQL plays its files once, in alphabetical order, when it creates an empty data volume, and never again on an existing database. Hibernate creates and alters nothing: `spring.jpa.hibernate.ddl-auto` is `none` in `apps/api/src/main/resources/application.yml`, a setting the reviewer rule `backend-sql-reviewed` holds.

A database in service changes through dated SQL files in `db/migrations/`. The local-first rebuild combined the earlier migrations into `2026-12-16_26_local_first.sql`. After a backup, `mise db:migrate` opens one PostgreSQL session, takes an advisory lock and runs the files in name order, skipping every name already in `schema_migration`. A second run waits for the lock before checking the table. The deployment uses the same task before starting the new images.

The database tasks own `schema_migration`. Its primary key `name` is the full filename without the directory, and `applied_at` records when the name was inserted. A database at migration 49 has no table yet. The task creates it and runs the directory once more, recording each file after it succeeds. A failure stops the run. A file interrupted before its name is recorded runs again from the beginning, even if some statements committed. [Record 0017](../decisions/0017-record-each-migration-once.md) explains why retries still need idempotent SQL.

To add a migration, write the dated SQL file and mirror its effect in `db/init/01_init.sql`. Include its filename in the insert at the end of the init so a fresh database skips it on the first deployment. The Weaver check `change-scan` applies `applied-migrations-frozen` and `schema-changes-flagged`.

Run `mise db:check-schema` by hand. It builds two throwaway databases from the init, drops the history table in the second and runs the migration task there. The fingerprint in `db/schema_snapshot.sql` compares columns, indexes, constraints, selected functions and triggers, and the exact migration names. A missing or extra name appears in the diff. Both paths start from the init, so also test the upgrade on a backup of the previous release.

> [!IMPORTANT]
> During the rollout of `2026-12-19_27_deleted_authors.sql`, keep `DELETE /api/users/me` unavailable. Apply the migration, then deploy the updated API to every instance. Verify that no instance still deletes the `users` row before reopening the endpoint and releasing the clients. An older API can cascade deletes through conversations and replies. The migration cannot recover rows already removed.

## Tables by module

The table below maps each application table to its writer using the entities (`@Table`) and native writes of each module. For example, `sync` writes `member_chapter` and `member_chapter_finish`, while `social` reads them for profile statistics. The reviewer rule `backend-modules-and-libraries` covers table ownership.

| Module | Tables it writes | Section |
|---|---|---|
| `account` | `users`, `member_suspension` | [Accounts and notifications](#accounts-and-notifications) |
| `activity` | none: it reads the comments of `discussion` and `passage` through their services | |
| `catalog` | `novels`, `novel_editions`, `chapters`, `work_merge` | [Catalogue](#catalogue) |
| `discussion` | `chapter_comment`, `comment_mention`, `comment_reaction`, `comment_vote`, `gif_favorite` | [Discussion and passages](#discussion-and-passages) |
| `insight` | none: it counts from the tables of the others, through the views `insight_reading`, `insight_writing`, `insight_mark`, `insight_presence` and `duplicated_novel` | |
| `messaging` | `dm_settings`, `dm_conversation`, `dm_member`, `dm_message`, `dm_hidden`, `dm_reaction`, `dm_mention` | [Messaging](#messaging) |
| `moderation` | `moderation_action` | [Accounts and notifications](#accounts-and-notifications) |
| `notification` | `notification`, `push_device`, `social_notice` | [Accounts and notifications](#accounts-and-notifications) |
| `passage` | `passage_annotation`, `quote_card`, `quote_print`, `card_style` | [Discussion and passages](#discussion-and-passages) |
| `release` | none: it answers from its configuration with the release the server runs | |
| `review` | `review` | [Catalogue](#catalogue) |
| `sync` | `member_sync_state`, `sync_batch`, `sync_device`, `member_novel`, `member_chapter`, `member_chapter_finish`, `member_reading_day`, `member_category`, `member_novel_category`, `member_history_clear`, `member_preference`, `member_cover` | [Sync](#sync) |
| `social` | `social_post`, `social_media`, `social_hidden_post`, `social_post_receipt`, `social_reaction`, `social_reply`, `social_report`, `report_attachment`, `report_image`, `community_usage`, `social_preference`, `social_shared_shelf`, `social_showcase`, `social_follow`, `social_retained_reader`, `social_restriction`, `social_suggestion_dismissal` | [Feed](#feed), [Members and follows](#members-and-follows) |

The diagrams below show keys and the columns that give a table its shape, not every column. A table of another domain appears as an empty box, and almost every table also names a member in `users`, so a diagram leaves out the links to `users` that would add nothing to its shape. A solid line is a foreign key; a dotted line is a reference the schema does not enforce, which the text beside the diagram explains.

## Catalogue

The catalogue holds the novels members report from the sources the app reads, and those the ingestion mirrored from chikari.moe until the local-first rebuild removed it, as [Novel ingestion](../features/ingestion.md) recalls. It keeps no text and no genre: the app reads them on the sites. Nothing deletes a chapter or an edition but the merge of two works, which moves them, and the foreign keys hold it: every key of the catalogue and of the community to `novels`, `novel_editions` and `chapters` is `ON DELETE RESTRICT`, so that a delete that would take what members wrote with it fails instead. A row of `novels` is a work: its title, author and cover, and everything members attach to it, such as reviews. A review belongs here because it rates a novel: a member reviews a novel once, which a unique constraint on `user_id` and `novel_id` holds.

A row of `novel_editions` is an edition: the work as one source publishes it, at an `address` of that source and in one `language`. The pair of `source` and `address` is unique, so a source page is one edition. The `address` is the one the extension of the source in the app gives the page, such as `/novels/<slug>` on chikari, so that every member's report of a page finds one edition. The `source` is a key of the index of the extensions, or the fixed name of a source of a repository, such as `lnreader:royalroad`, as [Sheet reports](../features/sheets.md#the-source-and-its-addresses) explains. A novel stored before the editions has an edition of the reserved source `legacy`, which no client may send. A chapter belongs to one edition through `edition_id` and is numbered by `chapter_number`, unique within its edition only: two editions of a work may hold the same number, so the numbers of a work are always read in one edition. `novel_id` repeats the work of the edition so that the queries by novel need no join, and the chapter keeps the number the source gives it in `source_number`, its `address` at the source, which every chapter has, and the time the source published it.

An administrator may merge two works that are the same book, as [Merge two works](../runbooks/merge-two-works.md) shows. The editions of the absorbed work move to the kept work with their chapters, and each module moves what it holds of the absorbed work in the same transaction, from the reviews to the notifications; then the row of the absorbed work goes. An edition a merge brought in records when in `merged_at`, which stays null for the editions the work had of its own, and the editions of a work are listed with its own first, so that its default edition does not change. `work_merge` keeps one row per merge, unique by `absorbed_novel_id`, with the title of the absorbed work and the administrator who merged it. Its `kept_novel_id` has no foreign key, which the dotted line shows: the kept work may itself be absorbed later, and the reads of a novel by id follow the chain of merges from an absorbed id to the work that holds its editions now. The reads of a novel's reviews, of the counts of its comments and of the quotes a member keeps of it do too, so that a link the app kept from before the merge still loads. A count of the chapters of a work for a member takes one edition, the one the member reads it in, since the chapters of two editions are the same story twice: the finished novels of the stats of a profile.

Members fill the catalogue, by reporting the sheet of a novel the app read on a source, as [Sheet reports](../features/sheets.md) explains. The first report of a page creates its work and its edition, whose `reported_by` names the member and whose `last_reported_at` says when a report last wrote the fields of the sheet. Only that member's reports write the fields again, at most once every 6 hours. Once their account is deleted, `reported_by` is null, and the next member to report the edition takes it over, then writes the fields in turn. The `language` is that of the variant of the source that lists the novel, which a report under the key of a variant corrects. A chapter is stored without its text, which the app reads from the source, and the reactions, comments and quotes of its passages keep the anchor the app sends, as [Reading](../features/reading.md#passage-anchors) explains. Its `address` is its key within the edition, which the unique index `chapters_edition_address_uq` holds, and the server gives it the next `chapter_number` after the last one of the edition, in the order the report lists the chapters, which is the order of the site, so that `chapter_number` is an ordinal while `source_number` keeps the decimals, such as 1.5. `listed_late` marks a chapter a report added before chapters the edition held, and `reported_by` names the member who reported a chapter first, null once that member's account is deleted; the partial index `idx_chapters_reported_by` serves that deletion. The index `idx_chapters_edition_id`, on the edition and the id of the chapters, serves the chapter lists of the app. The chapters of a novel are read in the order of `source_number`, else `chapter_number`, then `chapter_number` and `id`.

```mermaid
erDiagram
  accTitle: Tables of the catalogue
  accDescr: A novel is published by editions, each with its chapters and the member who reported it, receives reviews, one per member, and keeps the merges that absorbed other works into it.
  novels ||--o{ novel_editions : "is published by"
  novel_editions ||--o{ chapters : "has"
  novels ||--o{ chapters : "has"
  novels ||--o{ review : "receives"
  users ||--o{ review : "writes"
  users |o--o{ novel_editions : "reports"
  novels ||..o{ work_merge : "absorbed through"
  novels {
    bigint id PK
    varchar title
    varchar author
    varchar cover_image_url
  }
  novel_editions {
    bigint id PK
    bigint novel_id FK
    varchar source "chikari, lnreader:royalroad, or legacy for a novel without source"
    varchar address "unique with source"
    varchar language
    bigint reported_by FK "the member who writes its fields, null until the next report takes it over"
    timestamptz last_reported_at "when a report last wrote the fields of its sheet"
    timestamptz merged_at "null for the work's own editions"
  }
  chapters {
    bigint id PK
    bigint novel_id FK "the work of the edition"
    bigint edition_id FK
    int chapter_number "the ordinal, unique within the edition"
    numeric source_number "the number at the source, decimals included"
    varchar address "at the source, unique within the edition"
    bigint reported_by FK "the member who reported it first"
    boolean listed_late "added before chapters the edition held"
  }
  review {
    bigint id PK
    bigint user_id FK
    bigint novel_id FK
    smallint rating "1 to 5"
    boolean is_spoiler
    boolean moderator_spoiler
  }
  work_merge {
    bigint id PK
    bigint kept_novel_id "the kept work, not enforced"
    bigint absorbed_novel_id UK "the id the merge absorbed"
    varchar absorbed_title
    bigint merged_by FK "the administrator"
  }
```

## Discussion and passages

Apply `2026-12-19_28_retained_replies.sql` before rolling out the API. A self-reference on each comment table protects replies against physical deletion of the parent. Deletion clears the message and sets `deleted_at`. Only live comments count, and a deleted root appears only to readers with visible replies.

Members write about a chapter in two places. `chapter_comment` holds the threads under a chapter, where `parent_id` names the root of the thread. `passage_annotation` holds what is anchored to a passage of the text: reactions, comments and their replies, and quotes, distinguished by `kind`. A passage is found by the index of its block, a hash of the block's text and offsets within it, and a quote may run to `end_block_index`. The hashes of the blocks before and after it, `prev_hash` and `next_hash`, tell identical blocks apart, and a comment keeps the start of its block in `excerpt`. [Reading](../features/reading.md#passage-anchors) explains how the app locates an anchored paragraph after the source edits the chapter, and [decision record 0003](../decisions/0003-anchor-passages-by-block-index-and-text-hash.md) why it works that way. A quote can carry the card a member designed for it in `quote_card`.

Mentions, reactions and votes serve chapter, passage and post comments. Their rows identify a message by `source_kind` (`CHAPTER_COMMENT`, `PASSAGE_COMMENT` or `POST_COMMENT`) and `source_id`. A unique constraint keeps one reaction per emoji, one vote and one mention per member and message. On a post comment, a vote of 1 is a heart: `2026-12-29_55_answer_hearts.sql` gave one, with the date of the emoji, to each member who had put a heart emoji there without voting, and kept every reaction. As there is no foreign key across the three sources, deletion explicitly clears that message's feedback. `comment_mention` also accepts `POST` as its source. The handle preserves what the author typed across a rename. `gif_favorite` holds the GIFs a member keeps by provider id.

[The spoiler gate](../features/reading.md#the-spoiler-gate) uses `spoiler_open(viewer, author, chapter)`. The trigger `member_chapter_position` copies the catalogue ordinal into `member_chapter.chapter_ordinal` whenever a reading is linked to a chapter and clears it when unlinked. The partial index `member_chapter_read_position` lets the gate seek a read chapter at or beyond that ordinal within an edition. `member_read_at(reading)` gives the time a member read a chapter, from a row of `member_chapter`, to the stats of a profile, the suggestions of readers and the novels in common of a conversation.

```mermaid
erDiagram
  accTitle: Tables of the discussion and the passages
  accDescr: Chapter comments and passage annotations belong to a chapter and answer each other. These comments and post comments share mentions, reactions and votes. A quote may have a card.
  chapters ||--o{ chapter_comment : "is discussed in"
  chapter_comment |o--o{ chapter_comment : "is answered by"
  chapters ||--o{ passage_annotation : "is annotated in"
  passage_annotation |o--o{ passage_annotation : "is answered by"
  passage_annotation ||--o| quote_card : "has a current card"
  passage_annotation |o--o{ quote_print : "supplied the words"
  quote_print ||--o| quote_card : "is current for"
  users ||--o{ card_style : "keeps"
  users ||--o{ quote_print : "printed"
  chapter_comment ||..o{ comment_reaction : "source"
  passage_annotation ||..o{ comment_reaction : "source"
  social_reply ||..o{ comment_reaction : "source"
  chapter_comment ||..o{ comment_vote : "source"
  passage_annotation ||..o{ comment_vote : "source"
  social_reply ||..o{ comment_vote : "source"
  chapter_comment ||..o{ comment_mention : "source"
  passage_annotation ||..o{ comment_mention : "source"
  social_reply ||..o{ comment_mention : "source"
  users ||--o{ gif_favorite : "keeps"
  chapter_comment {
    bigint id PK
    bigint chapter_id FK
    bigint user_id FK
    bigint parent_id FK
    boolean is_spoiler
    boolean moderator_spoiler
    timestamp deleted_at
  }
  passage_annotation {
    bigint id PK
    bigint chapter_id FK
    bigint user_id FK
    varchar kind "REACTION, COMMENT, HIGHLIGHT or QUOTE"
    int block_index
    varchar text_hash
    boolean edited "passage comment changed by its author"
    int end_block_index "last block of a quote"
    bigint parent_id FK
    boolean is_spoiler
    boolean moderator_spoiler
    timestamp deleted_at
  }
  quote_card {
    bigint quote_id PK, FK
    bigint print_id FK
    text design
  }
  quote_print {
    bigint id PK
    bigint owner_id FK
    bigint source_id
    bigint quote_id FK
    text quoted_text
    boolean spoiler
    varchar image_url
    jsonb recipe
  }
  card_style {
    bigint id PK
    bigint owner_id FK
    varchar name
    jsonb look
    varchar painting
    boolean first
  }
  comment_reaction {
    varchar source_kind
    bigint source_id
    bigint user_id FK
    varchar emoji
  }
  comment_vote {
    varchar source_kind
    bigint source_id
    bigint user_id FK
    smallint value "-1 or 1"
  }
  comment_mention {
    varchar source_kind
    bigint source_id
    bigint mentioned_user_id FK
  }
  gif_favorite {
    bigint user_id PK, FK
    varchar gif_id PK
  }
```

A saved quote can have many prints. `quote_card.print_id` selects the current one. `capture_quote_print` copies the passage and its hashes, chapter, novel and mark. A unique key on quote and fingerprint makes replaying a picture safe. `bind_quote_print` checks the owner when a post or message takes a print. It captures the passage even for a plain quote. `quote_print_mark` updates the veil on all copies while the source exists. Deletion clears the foreign key, leaving the original `source_id` for the clients and for counting a shared quote once in `insight_mark`. [Decision 0018](../decisions/0018-freeze-quotes-when-they-are-shared.md) covers retention and the one-time completion of older prints.

The member lock serialises style changes with other writes from the same account. A partial unique index on `card_style.owner_id` where `first` is true permits one starting style per member.

## Feed

`social_post_marked` combines the mark of the post with that of its attachment. Before a review is deleted, including during a work merge, `social_detach_source` calls `social_withdraw_post` in the same transaction. The function converts the post to a note and keeps the attachment kind in `removed_attachment`. Without a separate caption it applies the same rule as withdrawing a post directly. A post with replies keeps its id, author key, chapter and effective spoiler mark for access control, and `deleted_at` marks the cleared contents. The service removes that row when the final reply is deleted. A foreign key prevents accidental removal of a post that still has replies.

A post of the feed is a note, a quote or a review, its `kind`, and a check constraint ties each kind to its anchor: a quote post names its `quote_print` and chapter, a review post its `review`, and every post but a note names its novel. A quote or a review is posted once, which two partial unique indexes hold. Moderation hides a post by setting `hidden_at`, and a member hides a post from their own feed with `social_hidden_post`. The images of a post are uploaded before it exists, so `social_media.post_id` stays null until the post is published, and an hourly job purges the media nobody posted. `social_post_receipt` records the key of each publishing request, so that the app's outbox can send a post again without creating it twice. [The feed and members](../features/social.md) explains the feed itself.

Migration `2026-12-19_32_social_visibility.sql` marks existing replies with `social_reply.legacy_private` when their author's profile is private at migration time, including closed private accounts. Those replies keep the additional check against the reply author's audience. The column defaults to true for writes from an older API during rollout or rollback. The current API writes false so new replies inherit the post's audience. Replaying the migration preserves these choices.

A note can store one GIF in `gif_url`, `gif_preview_url`, `gif_id`, `gif_width` and `gif_height`. Withdrawing the post clears the GIF and its `comment_mention` rows. A surviving caption keeps its mentions. The publication fingerprint excludes absent GIF and mention fields so a retry from app 1.13 still finds its receipt.

An edit locks the writer and the live post before reading its attachment and changing its caption, book, spoiler choice and mentions. `moderator_anchored` protects a chapter set by the team. `updated_at` records an actual edit and stays null until then. `published_at` remains the feed cursor. Reports retain the words, links, GIF URL and location recorded at submission.

Migration `2026-12-27_53_post_comments.sql` keeps each existing `social_reply` as a root with its original id, `published_at` and audience. The self-reference `parent_id` points to the root even for an answer to another reply. The first resolved mention identifies the person addressed within the thread. Rows can carry a GIF and its preview, provider id and dimensions. The effective `spoiler` combines `is_spoiler` and `moderator_spoiler`. A null `edited_at` means the author has never revised the comment. Deleting clears the content and sets `deleted_at`, retaining the root for any surviving replies.

Within the post's audience, `social_post_allowed` checks moderation, personal hides and reports of the post. `social_discussion` selects visible live ids and their roots in one pass for counts, paging and location. The page query ranks roots and joins the full messages for the selected page. `social_reply_visible` limits the same checks to one comment and its root. `social_comment_access` also verifies access to the parent post through `social_post_access`, the check used when opening a post or suggesting readers to mention. `social_post_listed` keeps a withdrawn thread visible only while that reader can see a reply. A retry of a report on the last visible reply can still reach that exact reply under the same audience and member restrictions.

```mermaid
erDiagram
  accTitle: Tables of the feed
  accDescr: A post is anchored to a novel, a chapter, a quote or a review. It has media, reactions, replies, receipts and reports, and members may hide it.
  users ||--o{ social_post : "writes"
  novels |o--o{ social_post : "anchors"
  chapters |o--o{ social_post : "anchors"
  passage_annotation |o--o| social_post : "is posted once"
  quote_print |o--o{ social_post : "travels with"
  review |o--o| social_post : "is posted as"
  social_post ||..o{ comment_mention : "source"
  social_post |o--o{ social_media : "shows"
  social_post ||--o{ social_reaction : "receives"
  social_post ||--o{ social_reply : "receives"
  social_reply |o--o{ social_reply : "anchors"
  social_post ||--o{ social_hidden_post : "is hidden by"
  social_post |o--o{ social_post_receipt : "answers"
  social_post |o--o{ social_report : "is reported in"
  social_reply |o--o{ social_report : "is reported in"
  social_post {
    bigint id PK
    bigint author_id FK
    varchar kind "NOTE, QUOTE or REVIEW"
    bigint novel_id FK
    bigint chapter_id FK
    bigint quote_id FK, UK
    bigint print_id FK
    bigint review_id FK, UK
    varchar gif_url
    boolean moderator_anchored
    timestamptz published_at
    timestamptz updated_at
    timestamptz hidden_at "set by moderation"
    timestamptz deleted_at
    varchar removed_attachment
  }
  social_media {
    bigint id PK
    bigint owner_id FK
    bigint post_id FK "null until published"
    smallint position
  }
  social_post_receipt {
    bigint author_id PK, FK
    varchar request_key PK
    bigint post_id FK
  }
  social_reaction {
    bigint post_id PK, FK
    bigint user_id PK, FK
  }
  social_reply {
    bigint id PK
    bigint post_id FK
    bigint author_id FK
    bigint parent_id FK
    boolean legacy_private "also check the reply author's audience"
    boolean is_spoiler
    boolean moderator_spoiler
    timestamptz published_at
    timestamptz edited_at
    timestamptz deleted_at
  }
  social_hidden_post {
    bigint owner_id PK, FK
    bigint post_id PK, FK
  }
  social_report {
    bigint id PK
    bigint reporter_id FK
    bigint member_id FK
    varchar kind
    bigint target_id
    jsonb evidence
    timestamptz expired_at
    timestamptz reviewed_at
  }
```

## Members and follows

What a member shows of themselves lives in `social_preference`: a private profile, a shared library, the comments and statistics shown, the accent, the pinned post and the `spoiler_mode` the spoiler gate reads. A member shares chosen categories of their synced library through `social_shared_shelf`, whose composite foreign key to `member_category (user_id, id)` limits it to their own, and which loses a category its member deletes or merges into another, and shows up to three novels in `social_showcase`. A follow is `REQUESTED` while a private member has not accepted it and `FOLLOWING` after. The follower chooses `alerts` on that row. Its `alerts_since` dates acceptance or the last change of level so a delayed publication cannot reach a later subscription. `social_restriction` holds the blocks and mutes, and `social_suggestion_dismissal` the members a member no longer wants suggested.

`social_restrictions_for` gathers blocks in either direction and the viewer's own mutes. `social_blocked` checks blocks alone and `social_hidden` checks both restrictions. Member reports stay in `social_report` for moderation.

`social_in_audience` checks profile privacy, including access to [retained publications](security.md#privacy-and-blocking). `social_can_visit` adds the block check for deliberate visits. `social_can_read` also excludes muted authors from feeds and keeps the previous API's filter for posts and replies during a rollback.

SQL functions hold the rules of the chapter and passage comments, for a `source` and an id. `comment_reported` tells whether the viewer reported the comment or the one that opened its thread, which `comment_can_read` and `notification_visible` leave out. `comment_can_read` and `comment_can_visit` ask the two questions above of the comment's author and of the one who opened its thread, as [Privacy and blocking](security.md#privacy-and-blocking) explains. `comment_marked` reads the effective mark on that comment alone. Comments and reviews expose `spoiler` as the logical OR of `is_spoiler` and `moderator_spoiler`. `notification_visible` decides whether a member still hears of a comment, and `notification_listed` which lines of [the bell](../features/notifications.md#the-bell) show.

The view `social_shown_novels` lists the novels a member shows anyone who may read their profile, through a shared shelf, a favourite, a review, a chapter comment or a post. [Public profiles](../features/social.md#public-profiles) tells what reads it.

Before removing follows, requests and their notices, the server copies a private author's approved followers into `social_retained_reader`. It keeps `private_profile` even when the approved audience is empty. Each grant belongs to the original viewer id and disappears when that viewer closes their account. Pending requests confer no access. The grants allow readers to see existing posts and replies without adding anyone to their follow lists.

```mermaid
erDiagram
  accTitle: Tables of the members and their follows
  accDescr: A member has preferences, shared shelves, a showcase of novels, follows, restrictions and dismissed suggestions. Approved readers retain access to a private author's publications after closure.
  users ||--o| social_preference : "sets"
  social_post |o--o{ social_preference : "is pinned in"
  users ||--o{ social_shared_shelf : "shares"
  member_category ||--o{ social_shared_shelf : "is shared in"
  users ||--o{ social_showcase : "shows"
  novels ||--o{ social_showcase : "is shown in"
  users ||--o{ social_follow : "follows"
  users ||--o{ social_follow : "is followed"
  users ||--o{ social_retained_reader : "wrote for"
  users ||--o{ social_retained_reader : "may still read"
  users ||--o{ social_restriction : "restricts"
  users ||--o{ social_suggestion_dismissal : "dismisses"
  social_preference {
    bigint user_id PK, FK
    boolean private_profile
    boolean share_library
    varchar spoiler_mode "READING, ALWAYS or NEVER"
    bigint pinned_post_id FK
  }
  social_shared_shelf {
    bigint user_id PK, FK
    bigint shelf_id PK, FK
  }
  social_showcase {
    bigint user_id PK, FK
    smallint position PK "1 to 3"
    bigint novel_id FK
  }
  social_follow {
    bigint id PK
    bigint follower_id FK, UK
    bigint followed_id FK, UK
    varchar status "REQUESTED or FOLLOWING"
    varchar alerts "POSTS by default"
    timestamptz alerts_since
  }
  social_retained_reader {
    bigint author_id PK, FK
    bigint viewer_id PK, FK
  }
  social_restriction {
    bigint owner_id PK, FK
    bigint member_id PK, FK
    varchar kind PK "BLOCK or MUTE"
  }
  social_suggestion_dismissal {
    bigint user_id PK, FK
    bigint member_id PK, FK
  }
```

## Messaging

A conversation is direct or a group, though the API opens direct ones only. A direct conversation names its two members in `direct_low` and `direct_high`, the lower id first, and a unique constraint on the pair keeps one conversation per two members. Each member has a row in `dm_member`, with its state (`REQUEST` for a recipient who does not follow the sender, until they accept), its pinned, muted and archived flags and the last message it read, received and saw. A message points at its sender through `dm_member`, so only a member of the conversation can write in it, and `client_id`, unique per sender, lets the app's outbox send a message again without doubling it.

A shared novel, chapter or quote carries its ids and a snapshot of the details shown in the message. A quote message retains its `print_id` until withdrawn for everyone. A link to a post carries only its post id, so the server can check access and refresh the preview each time. `dm_hidden` records what a member hid from their own view. `dm_settings` controls who may write and whether to show receipts and push previews. [Direct messages](../features/messaging.md) explains what remains visible after account closure.

```mermaid
erDiagram
  accTitle: Tables of the direct messages
  accDescr: A conversation has members and messages. A message is sent by a member, may answer another and has reactions, mentions and hides.
  users ||--o| dm_settings : "sets"
  users ||--o{ dm_member : "takes part as"
  dm_conversation ||--o{ dm_member : "has"
  dm_member ||--o{ dm_message : "sends"
  quote_print |o--o{ dm_message : "travels with"
  dm_message |o--o{ dm_message : "is answered by"
  dm_message ||--o{ dm_reaction : "receives"
  dm_message ||--o{ dm_mention : "mentions"
  dm_message ||--o{ dm_hidden : "is hidden by"
  dm_settings {
    bigint user_id PK, FK
    varchar audience "EVERYONE, FOLLOWING or NOBODY"
  }
  dm_conversation {
    bigint id PK
    varchar kind "DIRECT or GROUP"
    bigint direct_low FK, UK
    bigint direct_high FK, UK
  }
  dm_member {
    bigint conversation_id PK, FK
    bigint user_id PK, FK
    varchar state "ACTIVE, REQUEST or DECLINED"
    bigint read_id
  }
  dm_message {
    bigint id PK
    bigint conversation_id FK
    bigint sender_id FK
    uuid client_id UK "unique per sender"
    bigint print_id FK
    varchar kind "TEXT, GIF, NOVEL, CHAPTER, QUOTE or POST"
    bigint reply_to_id FK
  }
  dm_reaction {
    bigint message_id PK, FK
    bigint user_id PK, FK
  }
  dm_mention {
    bigint message_id PK, FK
    bigint user_id PK, FK
  }
  dm_hidden {
    bigint message_id PK, FK
    bigint user_id PK, FK
  }

```

## Sync

The sync keeps the copy of each member's library, reading, categories and settings that their devices share, as [Sync](../features/sync.md) explains. Its rows are named by natural keys, never by the catalogue's ids: a novel by its source, a family key or a fixed name, and its address there, a chapter by its address within the novel, a category by its `uuid`, a setting by its key. `edition_id` and `chapter_id` only cache the catalogue's row at that address once the catalogue holds it, and a deletion in the catalogue sets them to null without touching the member's row. A report that creates an edition or adds chapters to one fills them in the rows that waited for it, which the partial index `member_novel_unlinked` finds by their address. Each value group carries the stamp of its last change in a `*_changed_at` column and the device whose change of it won last in a `*_changed_by` column, or in `changed_by` for a row of one group, a membership or a setting, and each row the `seq` the member's syncs gave it when it last changed: `member_sync_state` holds the last one, and its row lock serialises the syncs of one member. `sync_batch` remembers the batches of the last two weeks, so that a batch sent again applies once, and `sync_device` the last batch each device saw acknowledged. A removal is a row too, a membership with `member` false or a category with `deleted_at`, so that it reaches every device; the member rows are never purged. `member_chapter_finish` holds every time a chapter was read to its end, of which `member_chapter.finished_at` keeps the last. `member_cover` holds the images of the custom covers by the SHA-256 that `member_novel.custom_cover` names.

```mermaid
erDiagram
  accTitle: Tables of the sync
  accDescr: A member has a sync state, batches and devices. Their novels hold chapters, with each time they were finished, the days they were read and memberships in categories; the clears of their history, their settings and the images of their covers stand beside them. A novel and a chapter may cache the edition and the chapter of the catalogue at their address.
  users ||--o| member_sync_state : "syncs under"
  users ||--o{ sync_batch : "sent"
  users ||--o{ sync_device : "syncs from"
  users ||--o{ member_novel : "keeps"
  member_novel ||--o{ member_chapter : "holds"
  member_chapter ||--o{ member_chapter_finish : "was finished at"
  member_novel ||--o{ member_reading_day : "was read on"
  member_novel ||--o{ member_novel_category : "is filed by"
  member_category ||--o{ member_novel_category : "files"
  users ||--o{ member_history_clear : "cleared"
  users ||--o{ member_preference : "sets"
  users ||--o{ member_cover : "uploaded"
  novel_editions |o--o{ member_novel : "is cached by"
  chapters |o--o{ member_chapter : "is cached by"
  member_sync_state {
    bigint user_id PK, FK
    bigint last_seq
  }
  sync_batch {
    bigint user_id PK, FK
    uuid batch_id PK
    timestamptz applied_at
  }
  sync_device {
    bigint user_id PK, FK
    uuid device_id PK
    uuid last_batch_id
  }
  member_novel {
    bigint id PK
    bigint user_id FK, UK
    varchar source UK
    varchar address UK
    bigint edition_id FK
    char custom_cover
    bigint seq
  }
  member_chapter {
    bigint id PK
    bigint member_novel_id FK, UK
    varchar address UK
    bigint read_duration_ms
    bigint chapter_id FK
    int chapter_ordinal
    bigint seq
  }
  member_chapter_finish {
    bigint member_chapter_id PK, FK
    timestamptz finished_at PK
  }
  member_reading_day {
    bigint member_novel_id PK, FK
    date day PK
    bigint read_duration_ms
  }
  member_category {
    bigint id PK
    bigint user_id FK, UK
    uuid uuid UK
    bigint deleted_at
    uuid merged_into
    bigint seq
  }
  member_novel_category {
    bigint member_novel_id PK, FK
    bigint category_id PK, FK
    boolean member
    bigint seq
  }
  member_history_clear {
    bigint user_id PK, FK
    varchar source PK "empty for the whole history"
    varchar address PK
    bigint at
  }
  member_preference {
    bigint user_id PK, FK
    varchar key PK
    jsonb value
  }
  member_cover {
    bigint user_id PK, FK
    char sha256 PK
    varchar path
  }
```

## Accounts and notifications

`users.deleted_at` is null for an active account. The unique index on `lower(email)` makes addresses unique regardless of case, and `users_pseudo_lower_key` does the same for the pseudos of active accounts. A pseudo is measured, compared and stored without the spaces around it, with one plain space for any run of spaces inside it, and without the characters that show nothing, so that two names never differ only by what nobody sees. The joiners and variation selectors stay where they draw something: in an emoji and in the scripts that use them. Letters of two alphabets that look alike, such as the Latin and the Cyrillic `a`, stay two different names. A pseudo stored before that rule stays as it is. `provider` is `LOCAL` for an account with a password, and `GOOGLE` for one that the former Google sign-in created without one. `sessions_valid_from` changes when a member resets their password. Administrator access comes from `app.admin-emails`. [Security and privacy](security.md) describes the checks.

Closing an account keeps its distinct `users.id` as the author of shared content. This preserves the foreign keys of discussions, reviews and conversations. For a former author, `users_account_check` requires the label `Deleted account` and null values for the email, password, provider, bio, avatar, banner and language. A new registration with the same address gets its own id.

The bell reads two tables. `notification` holds chapter and passage replies, mentions and reactions, and groups the reactions to one message on one unread row, which `comment_reaction` and `comment_vote` name in their `notice_id`. `social_notice` holds new followers, requests and acceptances once per follow and kind, as well as likes, replies, post mentions, direct message events and publications by followed members. Post comment notices share the unique key on `(reply_id, user_id)` with follower notices. The inbox derives the people behind the hearts of a comment from its live votes. A single unique index covers `POST_MENTION` and `FOLLOWED_POST` for a post and recipient, so a delayed follower alert cannot duplicate a mention. A publication references the follow and has a unique recipient per post, reply or standalone review. Sharing that review moves its receipt to the post without advancing its sequence. Both draw their `seq` from the sequence `notification_seq`, which orders the two in one list and lets a client ask for what came after the last number it saw. `push_device` holds the push token of each phone with the kinds of notification it accepts, and the id the sync knows the phone by, so that a change the phone pushed does not ring it back. [Notifications](../features/notifications.md) explains the bell and the push.

`users.team` marks the accounts of the team, which the admin space counts apart, and gives no right. A row of `member_suspension` is in force while it is not lifted and its end, if it has one, is to come. `moderation_action` is the log of the administrators, and names its message by `target_kind` and `target_id`, without a foreign key, since the message belongs to another module. [Administration](../features/administration.md#moderation) explains both.

```mermaid
erDiagram
  accTitle: Tables of the accounts and the notifications
  accDescr: A member receives comment alerts and social notices about follows, publications and messages. A member also registers push devices, and may be suspended by an action of the moderation.
  users ||--o{ notification : "receives"
  novels |o--o{ notification : "is the subject of"
  chapters |o--o{ notification : "is the subject of"
  users ||--o{ social_notice : "receives"
  social_follow |o--o{ social_notice : "provides"
  social_post |o--o{ social_notice : "appears in"
  social_reply |o--o{ social_notice : "appears in"
  review |o--o{ social_notice : "appears in"
  users ||--o{ push_device : "registers"
  users ||--o{ member_suspension : "is held by"
  users ||--o{ moderation_action : "is the subject of"
  member_suspension |o--o{ moderation_action : "comes from"
  users {
    bigint id PK
    varchar email UK "unique without regard to case"
    varchar pseudo UK "unique without regard to case, among active accounts"
    varchar provider "LOCAL or GOOGLE"
    timestamptz sessions_valid_from
    timestamptz deleted_at
  }
  notification {
    bigint id PK
    bigint seq "from notification_seq"
    bigint user_id FK
    varchar type "COMMENT_REPLY, MENTION or REACTION"
    bigint actor_id FK
    bigint novel_id FK
    bigint chapter_id FK
    boolean is_read
  }
  social_notice {
    bigint id PK
    bigint seq "from notification_seq"
    bigint follow_id FK
    bigint user_id FK
    bigint actor_id FK
    bigint post_id FK
    bigint reply_id FK
    bigint review_id FK
    bigint conversation_id FK
    bigint message_id FK
    varchar kind
    boolean is_read
  }
  push_device {
    bigint id PK
    bigint user_id FK
    varchar token UK
    boolean notifications_enabled
    varchar disabled_kinds
    uuid sync_device_id
  }
  member_suspension {
    bigint id PK
    bigint user_id FK
    varchar reason_code
    timestamptz ends_at "null for a final one"
    timestamptz lifted_at
  }
  moderation_action {
    bigint id PK
    varchar kind
    bigint member_id FK
    bigint admin_id FK
    bigint suspension_id FK
    jsonb before_state "what the undo puts back"
    timestamptz undone_at
    timestamptz mailed_at
  }
```
