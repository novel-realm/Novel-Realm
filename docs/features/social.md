# The feed and members

The **Fil** tab (the feed) is where members share what they read: a few words about a book, a quote with its card, a review. Around it, members follow each other, discover readers close to their tastes and open public profiles with their shelves and their reading stats. This page explains the posts and how the feed is built and veiled, then the replies, the follows and the profiles. It ends with the images of the posts and how the app delivers a post even when the network fails. The `social` module of the API owns all of it; the feed and the profiles exist in the Android app only.

## Posts and the feed

A post is a row of `social_post`: the author's words, up to 1,000 characters, and at most one attachment, which is a quote, a review or one to four images. The server derives the kind of the post from its attachment, `NOTE`, `QUOTE` or `REVIEW`, and a check constraint of the table ties each kind to what it must carry. A post may name its book, a novel or one of its chapters. A quote post always hangs on the chapter of its quote and a review post on its novel, so that a card or a review never shows without its book. The author may declare the post a spoiler, and a post whose quote is marked as a spoiler counts as one too.

Publishing and attaching images follow the [community rules and limits](../architecture/security.md#community-contributions) from the first day of membership. The composer helps anchor a post: `GET /api/social/composer` suggests the last chapter the member read and the novel they finished, and the pickers of the app offer the novels of the phone's library.

`POST /api/social/posts` publishes a post under an `Idempotency-Key` header, the key of the draft on the device. The API keeps a receipt of each key in `social_post_receipt`, with a fingerprint of the request, so that a retry after a lost answer returns the post already published instead of a second one. A key replayed with another content answers `409`, and a key whose post was deleted since answers `410`. [The post outbox](#the-post-outbox) shows how the app relies on this.

`GET /api/social/feed` reads the feed by pages, with an opaque cursor built from the time and the id of the last post, so that a page never repeats or skips a post published meanwhile. The app shows two feeds: **Abonnements** (Following) holds the posts of the members the viewer follows and their own, and **Communauté** (Community) every post the viewer may read. `GET /api/members/{id}/posts` reads the posts of one member, for their profile.

A post anchored to a chapter passes the spoiler gate that [Reading](reading.md#the-spoiler-gate) explains. A post the gate closes is veiled rather than hidden. The response always carries the book, but replaces the content with a veil that gives only the shape it would take: the kind of its attachment, its ratio and its dominant colour. The feed thus keeps its room and does not jump when the viewer reveals the post with `POST /api/social/posts/{id}/reveal`. The title of the chapter, which may give away what happens there, shows only once the post is open.

The Activity tab shares the feed's post body, image grid and spoiler veil. Tapping an image opens the same gallery at the selected image. A tap on the veil reveals a locally veiled post or requests its content when the server withheld it. On the post page, a spoiler veil covers the text, replies and reply field together. If the author marked the post as a spoiler, the reader still taps to reveal the discussion after the post is withdrawn, even when the server allows access. Tapping Reply waits for the reader to lift the veil before focusing the reply field.

Hiding a post writes a row of `social_hidden_post` for that reader. Reporting a post also hides it from the reporter. Once the API confirms a hide, report, mute or block on the post page, the app updates the feed so the change is visible on return.

An administrator can move a misplaced spoiler to a chapter of its novel (`PUT /api/admin/social/posts/{id}/chapter`) or take the post down. Only the author can still read a post marked `takenDown`. The feed, post page and Activity tab show the author **Masquée par la modération** (hidden by moderation). [Security and privacy](../architecture/security.md#reports-and-moderation) explains how reports are reviewed.

## Replies and reactions

Removing a review or quote also removes its attachment from the feed. A separate caption remains a post with its own likes and replies. The API returns the original kind and sets `attachmentDeleted` so the app can label the missing attachment. A withdrawn quote leaves the profile grid and loses its pin. The discussion keeps its original audience and spoiler protection.

When the author withdraws the whole post, or removing an attachment leaves no caption, the post loses its contents and likes. A reader who can see a reply still sees the thread in the feed, with a neutral placeholder (`deleted`) instead of the original post. Replies remain open. The placeholder disappears with the last visible reply and never appears as a publication on the author's profile. Removing a post alone leaves the original review or saved quote intact.

A post gathers replies of up to 2,000 characters in one flat list, newest first (`GET /api/social/posts/{id}/replies`). New replies inherit the audience of the post, even when the person replying has a private profile. [Replies protected before the migration](../architecture/data.md#feed) keep their additional audience check. The list and count exclude replies from blocked or muted members and replies the reader reported.

The author of the post can remove any reply visible to them. The reply's author and an administrator can also remove it. Removing a reply settles its reports.

A reaction on a post is a single gesture, a like, stored as one row of `social_reaction` per member and post: `PUT /api/social/posts/{id}/reaction` puts it and `DELETE` takes it back. Unlike the reactions of the discussions, it carries no emoji.

The app also sends an `Idempotency-Key` for chapter and passage comments and feed replies. The API records the author, operation, key, request fingerprint and result together in `creation_receipt`. A replay returns the existing result, rejects different content under that key and cannot recreate a deleted comment. Older clients may omit the header.

## Follows and suggestions

Blocking a member from a conversation or the mailbox uses the same relationship update as blocking from a profile. Suggestions, searches and open member lists react to the change.

Following a public profile creates a `FOLLOWING` row in `social_follow`. A private profile receives a `REQUESTED` row that its owner can accept (`PUT /api/me/follow-requests/{memberId}/accept`) or decline. Making the profile public accepts pending requests from active, unblocked members in the same transaction. New follows, requests and acceptances publish a `MemberFollowEvent` for [social notices](notifications.md#social-notices).

**Masquer ses contenus** (mute) filters a member out of both feeds and suggestions. They remain searchable and appear with `muted` set in member lists. Their follow requests still count and the recipient can accept or decline them without receiving a notice. A reader can visit a muted profile within its normal audience and restore its content there or under **Sécurité et confidentialité** (security and privacy), **Membres en sourdine** (muted members).

Reporting a member sends the report to moderation. The action returns to the profile once [the report is settled](../architecture/security.md#reports-and-moderation), and it stays available after a block. The confirmation screen offers separate choices to mute the member, block them or finish. A block also prevents [direct messages](messaging.md#settings-and-reports).

Member lists, mentions and direct message recipient search share the same case and accent folding in PostgreSQL. The query `theo` finds `Théo`, while `%` and `_` match those characters literally. Member search (`GET /api/members/search`) ranks the exact pseudos first, then the prefixes, then the members the viewer follows, then those who follow the viewer. In the app, the search icon of the Fil's bar opens it, with a follow button on each result; Explorer searches novels only. A profile also lists its followers, the members it follows and the followers the viewer knows.

The suggestions of readers to follow are computed on read by `MemberSuggestionService`, with no table of results. A member is suggested for the strongest of four reasons. Their shared categories hold novels of the viewer's library, each weighing more while the viewer reads it, members the viewer follows follow them, they follow the viewer, or they were recently active. Each suggestion shows its reason with up to three novels or faces, and the list stops at the hundredth rank, past which a suggestion says little. Shared novels count only when the viewer may read the member, so that a private profile is never suggested through its books. A dismissed suggestion is stored in `social_suggestion_dismissal`. The Android app removes it from the suggestions without a confirmation banner. The member remains available through search.

## Public profiles

The Android profile editor stores unfinished pseudo, bio and customization changes on the device under the signed-in account. Saving or explicitly discarding a draft clears the corresponding changes. Signing out clears that account's drafts. Unsaved avatar and banner files are outside this recovery path.

The publication count in the profile header matches the notes and reviews visible to that visitor in **Activité**. Quotes have their own tab. The count excludes withdrawn threads and posts the visitor hid or reported. A post taken down by moderation counts only for its author.

`GET /api/members/{id}/profile` returns what a visitor sees of a member: their header, up to three novels in their showcase (`social_showcase`), the categories of their synced library they chose to share (`social_shared_shelf`), each with the novels of their library filed there, those the catalogue holds located at the edition the member reads them in, and the others shown by the snapshot their devices synced with the source and the address, by which a visitor's phone opens them before a report links them, a pinned post, which can only be one of their own published quotes, and their accent colour. A private profile shows all of this to its followers only. Its owner sets these choices through `PATCH /api/me/social-preferences`, kept in `social_preference`, which also holds the spoiler mode of the member.

The server decides the tabs of a profile and their order, and the app shows exactly those, so that no visitor meets an empty tab. The following table gives them:

| Tab | Label in the app | Who sees it |
|---|---|---|
| `QUOTES` | **Citations** | everyone who may read the profile; its owner also sees their unpublished quotes |
| `COMMENTS` | **Commentaires** | its owner, and visitors when the owner turned `show_comments` on |
| `ACTIVITY` | **Activité** | everyone who may read the profile |
| `LIBRARY` | **Bibliothèque** | everyone who may read the profile, when the owner shares at least one shelf |
| `STATS` | **Stats** | its owner, and visitors when the owner turned `show_stats` on |

The comments of a profile come from `GET /api/members/{id}/comments`, which merges the comments under chapters and on passages by date and passes each through the spoiler gate. The stats come from `GET /api/members/{id}/stats` for a period and the time zone of the viewer: the chapters read, the novels completed, the reading days, the time spent reading (`readingTimeMs`) and the months of the period. They are computed from the chapters the member's devices synced as read, each dated by its last finished reading, else its last reading, else the time it was marked read; the time spent reading adds the `read_duration_ms` every device synced for the chapters dated in the period, a chapter started but not read included, dated then by its last reading; a chapter of a novel the catalogue does not hold yet counts, but brings no work or completion, and a novel is completed once an edition the member reads it in is read to its last chapter the catalogue holds; the streaks, the calendar and the hours of reading are given to the owner only.

## Media

The images of a post are uploaded before the post, one at a time, through `POST /api/social/media`. Whatever the client sends, the API stores a fresh JPEG of at most 2,048 pixels on its longest side, without metadata or location, and returns its id with its size and its dominant colour. A row of `social_media` keeps the image with its owner, its place in the post and a description for screen readers of up to 500 characters; publishing the post attaches the images it names. The size limits of an upload are those of [Security and privacy](../architecture/security.md#uploads).

An image can lose its post: the composer was closed before publishing, or the post was deleted. `MediaOrphanJob` runs every hour at minute 20 and removes the images that no post carries a day after their upload. It deletes the files only once the deletion of their rows has committed, so that a file is never served without its row. A sweep that rolls back therefore keeps the files of the rows it restores.

## The post outbox

Publishing from a phone means uploading several images on an unreliable network, and a member who pressed **Publier** (publish) expects the post to arrive. The app therefore hands the post to `PostOutboxRepository`, which sends it in the scope of the application, after the composer has closed. The draft is saved on the device first, in `PostDraftStore`, and stays there until the server has the post. Each image uploaded records its media id in the draft, so that a retry never uploads it twice. The post goes out under the key of its draft, which the idempotency of [Posts and the feed](#posts-and-the-feed) turns into at most one post. The composer picks the book of a post among the novels and chapters of the phone, and the draft keeps their local ids: just before it publishes, the outbox flushes the sync, then asks the server's ids of the novel and of its chapter through the link lane, expedited, as [Sync](sync.md#locators) explains. A novel the server cannot link yet keeps the post in the outbox for a retry, and a draft saved before this change loses its book rather than naming a novel by an id the server never gave.

The following diagram shows a post with images, from the composer to the feed:

```mermaid
sequenceDiagram
  accTitle: Delivery of a post through the outbox
  accDescr: The outbox saves the draft, uploads each image not yet uploaded, gives the server the quote card it lacks, flushes the sync and asks the server ids of the book, then publishes under the key of the draft. A failure keeps the draft for a retry under the same key.
  actor Member
  participant Composer
  participant Outbox as PostOutboxRepository
  participant Drafts as PostDraftStore
  participant API
  Member->>Composer: Publishes
  Composer->>Outbox: send(draft)
  Outbox->>Drafts: save(draft)
  loop Each image without a media id
    Outbox->>API: POST /api/social/media
    API-->>Outbox: Media id
    Outbox->>Drafts: save(draft with the media id)
  end
  opt The post carries a quote card the server lacks
    Outbox->>API: PUT /api/quotes/{quoteId}/card
  end
  opt The post names a novel of the phone
    Outbox->>API: Sync flush, then the expedited link of the novel
    API-->>Outbox: The server ids of the novel and its chapter
  end
  Outbox->>API: POST /api/social/posts with the Idempotency-Key of the draft
  alt Published
    API-->>Outbox: The post
    Outbox->>Drafts: discard(draft)
  else Lost connection or refusal
    API-->>Outbox: Error
    Member->>Outbox: retry()
    Outbox->>API: The same request under the same key
  end
```

The feed shows upload progress and lets the author retry, discard or edit a failed draft. A retry keeps its key. If the API confirms that an earlier version was accepted under that key, the app keeps the edits under a fresh key, clears the previous upload references and waits for an explicit new submission. The author must remove a quote that was already shared. Removing a quote also removes its chapter link when only the quote could supply it.

A post cut short by the end of the process comes back as a failed post at the next start. The outbox belongs to the account that sent the post. A sign-out stops the delivery before its next request and leaves the draft in that account's slot, which the next sign-in of that account finds again. Messages have an outbox of their own, which [Direct messages](messaging.md#delivery-and-the-outbox) explains, and [record 0009](../decisions/0009-publish-events-in-memory-and-keep-outboxes-on-the-client.md) explains why the reliability of delivery lives in the app.
