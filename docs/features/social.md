# The feed and members

The **Fil** tab (the feed) is where members share what they read: a few words about a book, a quote with its card, a review. Around it, members follow each other, discover readers close to their tastes and open public profiles with their shelves and their reading stats. This page explains the posts and how the feed is built and veiled, then the replies, the follows and the profiles. It ends with the images of the posts and how the app delivers a post even when the network fails. The `social` module of the API owns all of it; the feed and the profiles exist in the Android app only.

## Posts and the feed

A post is a row of `social_post`: the author's words, up to 1,000 characters, and at most one attachment, which is a quote, a review or one to four images. The server derives the kind of the post from its attachment, `NOTE`, `QUOTE` or `REVIEW`, and a check constraint of the table ties each kind to what it must carry. A post may name its book, a novel or one of its chapters. A quote post always hangs on the chapter of its quote and a review post on its novel, so that a card or a review never shows without its book. The author may declare the post a spoiler, and a post whose quote is marked as a spoiler counts as one too.

Publishing and attaching images follow the [community rules and limits](../architecture/security.md#community-contributions) from the first day of membership. The composer helps anchor a post: the pickers of the app offer the novels of the phone's library. `GET /api/social/composer` says whether the member accepted the rules and may attach an image; its three suggestions stay null, for the apps already installed that expect their fields.

`POST /api/social/posts` publishes a post under an `Idempotency-Key` header, the key of the draft on the device. The API keeps a receipt of each key in `social_post_receipt`, with a fingerprint of the request, so that a retry after a lost answer returns the post already published instead of a second one. A key replayed with another content answers `409`, and a key whose post was deleted since answers `410`. [The post outbox](#the-post-outbox) shows how the app relies on this.

`GET /api/social/feed` reads the feed by pages, with an opaque cursor built from the time and the id of the last post, so that a page never repeats or skips a post published meanwhile. The app shows two feeds: **Abonnements** (Following) holds the posts of the members the viewer follows and their own, and **Communauté** (Community) every post the viewer may read. New posts found while a feed is open wait behind a pill above the posts, and those a pull brings show at once. `GET /api/members/{id}/posts` reads the posts of one member, for their profile; with `preview=true`, the owner reads them as a member who does not follow them.

A refresh of the feed reads it again from its first page, at most 60 posts down, and leaves the posts under them as they were, as [Offline and cache](../architecture/mobile.md#offline-and-cache) explains, so that a page still on its way or failed at the end of the list never keeps the newest posts away. That page has a **Réessayer** (retry) of its own. A post the server takes appears at once on top of the open lists and of its author's **Activité**, whatever published it: the composer, a review or a quote shared from the reader.

A post anchored to a chapter passes the spoiler gate that [Reading](reading.md#the-spoiler-gate) explains. A post the gate closes is veiled rather than hidden. The response always carries the book, but replaces the content with a veil that gives only the shape it would take: the kind of its attachment, its ratio and its dominant colour. The feed thus keeps its room and does not jump when the viewer reveals the post with `POST /api/social/posts/{id}/reveal`. The title of the chapter, which may give away what happens there, shows only once the post is open. Until then a chapter is named by its number, and a chapter its source does not number, which `chapterUnnumbered` tells, reads **Un chapitre que vous n’avez pas lu** (a chapter you have not read). The post page, the comments of a profile and the bell name a veiled chapter the same way.

The Activity tab shares the feed's post body, image grid and spoiler veil. Tapping an image opens the same gallery at the selected image, which shows a spinner while the image loads and a broken picture when it cannot. A tap on the veil reveals a locally veiled post or requests its content when the server withheld it. On the post page, a spoiler veil covers the text, replies and reply field together. If the author marked the post as a spoiler, the reader still taps to reveal the discussion after the post is withdrawn, even when the server allows access. Tapping Reply waits for the reader to lift the veil before focusing the reply field.

While a post is veiled, by the gate or by its author's mark, the app dims its heart and offers neither sending nor sharing, and its menu leaves out **Télécharger** (download) and **Copier le texte** (copy the text). Revealing the post brings them back. The author's own post is never veiled for them.

Hiding a post writes a row of `social_hidden_post` for that reader. Reporting a post also hides it from the reporter. Once the API confirms a hide, report, mute or block on the post page, the app updates the feed so the change is visible on return. A post hidden from its page leaves **Annuler** (undo) on the screen the member comes back to, as **Masquer** (hide) does in the feed: the root of the app draws that notice (`HiddenPostsScreen`). The feed keeps a hidden post in its place, out of sight, when it reads its posts again, so that **Annuler** shows it at once. The menu of the post page has the entries of the feed, **Épingler au profil** (pin to profile) for a quote included.

An administrator can move a misplaced spoiler to a chapter of its novel (`PUT /api/admin/social/posts/{id}/chapter`) or take the post down. Only the author can still read a post marked `takenDown`. The feed, post page and Activity tab show the author **Masquée par la modération** (hidden by moderation). [Security and privacy](../architecture/security.md#reports-and-moderation) explains how reports are reviewed.

## Replies and reactions

Removing a review or quote also removes its attachment from the feed. A separate caption remains a post with its own likes and replies. The API returns the original kind and sets `attachmentDeleted` so the app can label the missing attachment. A withdrawn quote leaves the profile grid and loses its pin. The discussion keeps its original audience and spoiler protection.

When the author withdraws the whole post, or removing an attachment leaves no caption, the post loses its contents and likes. A reader who can see a reply still sees the thread in the feed, with a neutral placeholder (`deleted`) instead of the original post. Replies remain open. The placeholder disappears with the last visible reply and never appears as a publication on the author's profile. Removing a post alone leaves the original review or saved quote intact.

A post gathers replies of up to 2,000 characters in one flat list, newest first (`GET /api/social/posts/{id}/replies`). New replies inherit the audience of the post, even when the person replying has a private profile. [Replies protected before the migration](../architecture/data.md#feed) keep their additional audience check. The list and count exclude replies from blocked or muted members and replies the reader reported. The app reads the older replies as the reader nears the end of those shown, says when a post has none, and offers **Réessayer** (retry) under the last reply when a page fails. Pulling the page down reads the post and its newest replies again.

The author of the post can remove any reply visible to them. The reply's author and an administrator can also remove it. Only an administrator's removal settles the reports of a reply: one its author or the author of the post removes stays in the queue, with the copy the report kept.

A reaction on a post is a single gesture, a like, stored as one row of `social_reaction` per member and post: `PUT /api/social/posts/{id}/reaction` puts it and `DELETE` takes it back. Unlike the reactions of the discussions, it carries no emoji.

The app also sends an `Idempotency-Key` for chapter and passage comments and feed replies. The API records the author, operation, key, request fingerprint and result together in `creation_receipt`. A replay returns the existing result, rejects different content under that key and cannot recreate a deleted comment. Older clients may omit the header.

The app keeps the reply being written under a post on the phone, for the account and the post, with the key of a submission the server has not confirmed. It comes back when the member leaves the page, and after Android closed the app. A reply already sent goes on when its page closes, as a comment does, and its words come back only if it failed. When a reply does not leave, its words stay in the field with the reason above them, and the send button is the only way to send it again: it sends what the field shows.

## Follows and suggestions

A block starts from a profile, a post or the confirmation of a report, and all three ask through `BlockMemberDialog`, which states every consequence, stays open until the server agrees and says why it refused. Blocking a member from a conversation or the mailbox uses the same relationship update, with a confirmation of its own. Suggestions, searches and open member lists react to the change. `RelationshipRepository` announces each block or mute, set or lifted, on one flow, `restrictionChanges`. The feed and the page of a post drop the member's posts and replies, and the open discussions and reviews are read again. A reported comment follows the same path through `reportedComments`, and a reported review leaves the open lists and the posts that share it through `PostChange.ReviewReported`.

Following a public profile creates a `FOLLOWING` row in `social_follow`. A private profile receives a `REQUESTED` row that its owner can accept (`PUT /api/me/follow-requests/{memberId}/accept`) or decline. A request is answered from the bell or from the list of requests: declining it waits for **Annuler** (undo) in both, and `RelationshipRepository` announces every answer on `answeredRequests`, so that the bell, its count and the list drop the request together. Making the profile public accepts pending requests from active, unblocked members in the same transaction. New follows, requests and acceptances publish a `MemberFollowEvent` for [social notices](notifications.md#social-notices).

**Masquer ses contenus** (mute) filters a member out of both feeds and suggestions. They remain searchable and appear with `muted` set in member lists. Their follow requests still count and the recipient can accept or decline them without receiving a notice. A reader can visit a muted profile within its normal audience and restore its content there or under **Sécurité et confidentialité** (security and privacy), **Membres en sourdine** (muted members).

Reporting a member sends the report to moderation. The action returns to the profile once [the report is settled](../architecture/security.md#reports-and-moderation), and it stays available after a block. The confirmation screen offers separate choices to mute the member, block them or finish. A block also prevents [direct messages](messaging.md#settings-and-reports).

Member lists, mentions, the search of the conversations and that of the recipients of a message share the same case and accent folding in PostgreSQL. The query `theo` finds `Théo`, while `%` and `_` match those characters literally. Member search (`GET /api/members/search`) ranks the exact pseudos first, then the prefixes, then the members the viewer follows, then those who follow the viewer. In the app, the search icon of the Fil's bar opens it, with a follow button on each result; Explorer searches novels only. A profile also lists its followers, the members it follows and the followers the viewer knows.

The suggestions of readers to follow are computed on read by `MemberSuggestionService`, with no table of results. A member is suggested for the strongest of four reasons. Their shared categories hold novels of the viewer's library, each weighing more while the viewer reads it, members the viewer follows follow them, they follow the viewer, or they were recently active. Each suggestion shows its reason with up to three novels or faces, and the list stops at the hundredth rank, past which a suggestion says little. Shared novels count only when the viewer may read the member, so that a private profile is never suggested through its books. A dismissed suggestion is stored in `social_suggestion_dismissal`. The Android app removes it from the suggestions without a confirmation banner. The member remains available through search. A long press on a suggested reader offers the same three choices in every carousel and list, which `suggestionMenu` in `core/ui/person` builds: **Envoyer un message** (send a message), **Ne plus suggérer** (stop suggesting) and **Signaler** (report).

## Public profiles

The Android profile editor stores unfinished pseudo, bio and customization changes on the device under the signed-in account. Saving or explicitly discarding a draft clears the corresponding changes. Drafts stay on the phone after a sign-out and come back at the next sign-in, unless the member asks to remove the data of the phone. Unsaved avatar and banner files are outside this recovery path.

A tap on the veil of a quote, a comment or a publication of a profile asks the server for its words. When that request fails, the reason shows under the veil, which stays in place for another tap. The pinned quote, which the grid shows apart from its pages, is revealed like the others.

The publication count in the profile header matches the notes and reviews visible to that visitor in **Activité**. Quotes have their own tab. The count excludes withdrawn threads and posts the visitor hid or reported. A post taken down by moderation counts only for its author.

`GET /api/members/{id}/profile` returns what a visitor sees of a member: their header, up to three novels in their showcase (`social_showcase`), the categories of their synced library they chose to share (`social_shared_shelf`), each with the novels of their library filed there, those the catalogue holds located at the edition the member reads them in, and the others shown by the snapshot their devices synced with the source and the address, by which a visitor's phone opens them before a report links them, a pinned post, which can only be one of their own published quotes, and their accent colour. A private profile shows all of this to its followers only. Its owner sets these choices through `PATCH /api/me/social-preferences`, kept in `social_preference`, which also holds the spoiler mode of the member.

**Voir comme un membre** (view as a member) shows the owner their profile with `preview=true`, taken by every route of the profile whose answer depends on the reader. `SocialAccessService.profileViewer` then answers as for a member who does not follow them: the header, the posts, the comments, the stats and the pinned quote, which `GET /api/social/posts/{id}` gives, all read with the same rights. A tab the visitors do not see carries **Visible par vous seul** (only visible to you) above its content for the owner.

The **Stats** tab shows the visitors every figure, but only the most read novels the member already shows elsewhere: on a shared shelf, among their favourites, or through a review, a chapter comment or a post. The view `social_shown_novels` holds this one definition, which the suggestions of readers and of contacts also use. A member who shows none of the novels they read has no **Romans les plus lus** (most read novels) section, and the owner alone sees them all.

The server decides the tabs of a profile and their order, and the app shows exactly those, so that no visitor meets an empty tab. The following table gives them:

| Tab | Label in the app | Who sees it |
|---|---|---|
| `QUOTES` | **Citations** | everyone who may read the profile; its owner also sees their unpublished quotes |
| `COMMENTS` | **Commentaires** | its owner, and visitors when the owner turned `show_comments` on |
| `ACTIVITY` | **Activité** | everyone who may read the profile |
| `LIBRARY` | **Bibliothèque** | everyone who may read the profile, when the owner shares at least one shelf |
| `STATS` | **Stats** | its owner, and visitors when the owner turned `show_stats` on |

The app reads the tab shown again when the member comes back to the profile, without an indicator and in its place, so that what they wrote or deleted elsewhere shows without a pull. A failure of that reading leaves the rows as they were.

The comments of a profile come from `GET /api/members/{id}/comments`, which merges the comments under chapters and on passages by date and passes each through the spoiler gate. While the gate is closed, the title of the chapter stays out with the text, `chapterRef` included, which keeps the address that opens the chapter. A visitor does not see the replies written in the thread of a member they blocked or who blocked them, nor a comment they reported or the replies of the thread it opened, and mentions link to the same members as in the discussion. The stats come from `GET /api/members/{id}/stats` for a period and the time zone of the viewer: the chapters read, the novels completed, the reading days, the time spent reading (`readingTimeMs`) and the months of the period. They are computed from the chapters the member's devices synced as read, each dated by the SQL function `member_read_at`, which the suggestions of readers and the novels in common of a conversation also use: its last finished reading, else its last reading, else, once the member cleared their history, the date of the position they reached in it, else the time it was marked read. A chapter read again to its end keeps the days it was finished before: `member_chapter_finish` holds every finish, and the reading days, the streaks, the calendar and the hours count each one. The chapter still counts once in each total: the chapters read in the period, those of each month and those of each novel. A chapter marked read without being opened has no finish and counts on the date `member_read_at` gives it; opened on a later day without being finished, it counts on the day it was marked and on that of its last reading. When the member then reads it to its end, the app sends the day it was marked with that finish, so that this day stays a reading day too. The time spent reading adds the `read_duration_ms` every device synced for the chapters dated in the period, a chapter started but not read included, dated the same way; one the history was cleared of before the member scrolled it has no date, and its time counts in the whole history alone; a chapter of a novel the catalogue does not hold yet counts, but brings no work or completion, and a novel is completed once an edition the member reads it in is read to its last chapter the catalogue holds; the streaks, the calendar and the hours of reading are given to the owner only, and the streaks and the calendar span the years, whatever the period. The app reads the stats again each time the member comes back to the tab, after sending the readings that wait on the phone.

## Media

The images of a post are uploaded before the post, one at a time, through `POST /api/social/media`. Whatever the client sends, the API stores a fresh JPEG of at most 2,048 pixels on its longest side, without metadata or location, and returns its id with its size and its dominant colour. A row of `social_media` keeps the image with its owner, its place in the post and a description for screen readers of up to 500 characters; publishing the post attaches the images it names. The size limits of an upload are those of [Security and privacy](../architecture/security.md#uploads).

An image can lose its post: the composer was closed before publishing, or the post was deleted. `MediaOrphanJob` runs every hour at minute 20 and removes the images that no post carries a day after their upload. It deletes the files only once the deletion of their rows has committed, so that a file is never served without its row. A sweep that rolls back therefore keeps the files of the rows it restores.

## The post outbox

The composer keeps the post being written in `ComposerDraftStore` at every change, in the folder of drafts of the account that opened it, so that neither a session that ends nor an app closed by Android loses it. The gallery offers only the places left of the four pictures of a post, and the app says how many it left out when a gallery without a limit gives more. Pictures that no draft and no waiting post names, left by a composer closed while it prepared them, are deleted at the next start.

Publishing from a phone means uploading several images on an unreliable network, and a member who pressed **Publier** (publish) expects the post to arrive. The app therefore hands the post to `PostOutboxRepository`, which sends it in the scope of the application, after the composer has closed. The post is saved on the device first, in the queue of `PostDraftStore`, and stays there until the server has it. Each image uploaded records its media id in the draft, so that a retry never uploads it twice. The server drops an image that no post took within a day: when it answers `IMAGE_EXPIRED`, the outbox uploads the files it kept once more and publishes under the same key. The post goes out under the key of its draft, which the idempotency of [Posts and the feed](#posts-and-the-feed) turns into at most one post. The composer picks the book of a post among the novels and chapters of the phone, and the draft keeps their local ids: just before it publishes, the outbox flushes the sync, then asks the server's ids of the novel and of its chapter through the link lane, expedited, as [Sync](sync.md#locators) explains. A novel the server cannot link yet keeps the post in the outbox for a retry, and a draft saved before this change loses its book rather than naming a novel by an id the server never gave.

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
  else IMAGE_EXPIRED
    Outbox->>API: Every image again, then the same request under the same key
  else Lost connection or refusal
    API-->>Outbox: Error
    Member->>Outbox: retry()
    Outbox->>API: The same request under the same key
  end
```

The feed shows upload progress and lets the author retry, discard or edit a failed draft. Discarding can be undone for a few seconds. A retry keeps its key. An answer of success that this version of the app cannot read means that the server has the post: the draft goes and the feed reloads. If the API confirms that an earlier version was accepted under that key, the app keeps the edits under a fresh key, clears the previous upload references and waits for an explicit new submission. The author must remove a quote that was already shared. Removing a quote also removes its chapter link when only the quote could supply it. If the API answers that the post was published under that key and removed since, no retry can succeed: the draft takes a fresh key and waits for the author to review it and publish it again.

A review shared from its novel opens the composer with the review attached, under the words of the member, who may write a sentence, mark the post as a spoiler or take the review off. The review joins the draft that waited there: its words and its mark stay, while its pictures, its card or its novel wait behind the review and come back once it is taken off. Once the review is published, only the pictures or the card come back, with their novel: a novel alone is not a post. The post goes through the same outbox: it leaves even if the member closes the reviews, and a failure shows its reason and its retry both in the feed and beside the review. When the API answers `REVIEW_ALREADY_POSTED`, another device shared it first: the post leaves the queue without a failure when it holds the review alone, and stays there with the reason when the member wrote words, which they can publish without the review.

A post cut short by the end of the process comes back as a failed post at the next start. The outbox belongs to the account that sent the post. A sign-out stops the delivery before its next request and leaves the draft in that account's slot, which the next sign-in of that account finds again. Messages have an outbox of their own, which [Direct messages](messaging.md#delivery-and-the-outbox) explains, and [record 0009](../decisions/0009-publish-events-in-memory-and-keep-outboxes-on-the-client.md) explains why the reliability of delivery lives in the app.
