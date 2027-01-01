# The feed and members

The **Fil** tab (the feed) is where members share what they read: a few words about a book, a quote with its card, a review. Around it, members follow each other, discover readers close to their tastes and open public profiles with their shelves and their reading stats. This page explains the posts and how the feed is built and veiled, then the replies, the follows and the profiles. It ends with the images of the posts and how the app delivers a post even when the network fails. The `social` module of the API owns all of it; the feed and the profiles exist in the Android app only.

## Posts and the feed

A post can contain up to 1,000 characters and one attachment. The attachment can be a GIF, a set of one to four photos, a quote or a review. A post needs words or an attachment. A note (`NOTE`) may name a novel or a chapter, with or without photos or a GIF. A quote (`QUOTE`) belongs to the chapter it comes from. A review (`REVIEW`) belongs to its novel and may also name a chapter.

Publishing and attaching images follow the [community rules and limits](../architecture/security.md#community-contributions) from the first day of membership. `GET /api/social/composer` says whether the member accepted the rules and may attach an image; its three suggestions stay null, for the apps already installed that expect their fields.

On Android, tap the quill in the bottom corner of the feed to write. The button widens into a field above the keyboard. Typing the first nonblank character or adding an attachment reveals the tools and **Publier**. Drag up or tap **Agrandir** to see the whole post. **Réduire** brings it back above the feed. The keyboard can close while the post stays open. Back or a tap outside the bubble returns to the same place and keeps the draft, even if it holds only the **Spoiler** choice. If Android stops the app in the background while the bubble is open, returning to the app reopens the same draft, edit or failed post. While writing, the feed stays still. With a keyboard, Tab and Shift+Tab move between controls, Escape dismisses the suggestions or the bubble, and Ctrl+Enter publishes.

Choose **Partager** on your quote, then **Publier dans le Fil**. The same bubble opens over the reader, La Forge or the card viewer. **Publier dans le Fil** on a review also opens it. The post outbox opens it with **Modifier**. Publishing from any of these places returns to the top of the feed, where the post or its outbox row appears.

In the small bubble, an attachment takes one line under the words. Tap **Roman entier** to choose a chapter. The full view shows the heading and cover background, the review with its stars and text, the printed quote or the photo grid. The cross removes the item. **Spoiler** marks the post. Photos, a GIF, a quote and a review are mutually exclusive. A quote or review supplies its own book. Tools that cannot apply are dimmed.

Use **GIF** to pick an animation. A GIF can stand alone. It fills the width of the post in the expanded bubble and feed. Tap **Lecteur** or type `@` to see readers above the tools. Choose a reader to link the name. Tap a highlighted name in the bubble, feed, opened post or profile activity to visit that reader. Removing a name from the caption removes its mention. The draft and the outbox keep the GIF and the chosen readers through a restart or a retry. The app sends both with the caption in one request.

On Android, press and hold your post in the feed, on its page or in **Activité**, then choose **Modifier**. The bubble opens with **Modifier la publication** and the current post. Change the words, mentions, spoiler setting or linked novel and chapter. A quote or review keeps its own novel and chapter. Photos, GIFs, quotes and reviews stay attached. The cross beside the title cancels the edit. Closing the bubble another way keeps the changes for the next time you edit the same version of that post.

**Enregistrer** updates the post in place, keeping its original time, hearts and comments. If the server refuses the edit or the network is unavailable, the previous post returns and the bubble reopens with your words and the reason. Tap **Enregistrer** to retry. Edits never enter the publishing outbox.

The post composer and [direct messages](messaging.md#shared-posts-and-quotes) share three attachment drawers in `core/ui/attachment`. The novel drawer lists the last five books read, then the rest of the library in title order. Search ignores case, accents and punctuation and also finds books opened without adding them. A tap links the whole novel. The chapter drawer opens near the reader's place and keeps the whole novel available during a search. It shows the chapters already on the phone. When the list is incomplete, chapters from the server and the site appear as they arrive, including in active search results. The drawer remembers the filters and sort order for each novel during the session. Sorting by title skips the chapter number.

The quote drawer shows the member's cards as printed by La Forge. It searches the words and titles regardless of case, accents or the shape of an apostrophe and pages through all matches. Choosing novels in the filter narrows the results immediately. Linking a novel in the composer leaves this filter alone. A published quote is labelled and remains available to share in a message. The reader’s **Mes citations** opens the same drawer. Tap a thumbnail to open the [full card](community.md#a-card-alone-on-the-screen) or the words to [go to the passage](reading.md#passage-anchors).

`POST /api/social/posts` publishes a post under an `Idempotency-Key` header, the key of the draft on the device. The API keeps a receipt of each key in `social_post_receipt`, with a fingerprint of the request, so that a retry after a lost answer returns the post already published instead of a second one. A key replayed with another content answers `409`, and a key whose post was deleted since answers `410`. [The post outbox](#the-post-outbox) shows how the app relies on this.

For a GIF, send `gifUrl` with optional `gifPreviewUrl`, `gifId`, `gifWidth` and `gifHeight`. The API checks both URLs and the sizes [as for comments](community.md#votes-mentions-and-gifs). An open post returns `content.gif` with `url`, `previewUrl`, `id`, `width` and `height`. The same GIF supplies a single preview in `content.media` for image-only views, including Android 1.13. Clients render `gif` first and use `media` only when there is no GIF. Without a still, the animation serves as its preview. A withheld GIF reserves the `IMAGES` shape and its display ratio. An unknown size reserves 4:3.

`GET /api/social/mention-suggestions?query=` returns up to eight members. Matches among the people the writer follows come first, followed by their followers and then other matching names. A blank search returns only the first two groups. The writer sends `mentionedUserIds` alongside the `@pseudo` handles in `text`. The API checks the [same handles and five-member limit as comments](community.md#votes-mentions-and-gifs). The reader receives the visible links in `content.mentions`.

The author may edit a live post at any time with `PATCH /api/social/posts/{id}`. Send the complete caption (`text`), book selection (`novelId` and `chapterId`), `spoiler` and `mentionedUserIds`. Omitting the caption or book clears it where allowed. Omitting `spoiler` preserves the author’s choice. A chapter identifies its novel. Attachments stay in place, including the book of a quote or review and the chapter of a quote. Only the team can move a chapter set by moderation. A post taken down or withdrawn is unavailable for editing.

The response is the post with `edited` and `updatedAt`. An untouched post has `edited=false` and `updatedAt` equal to `publishedAt`. Each change replaces the editable fields and mentions together. Repeating an edit leaves the timestamp and [notices](notifications.md#social-notices) alone. Likes, replies, feed position and the evidence of earlier reports survive edits.

The Android **Fil** shows every post the member may read, newest first, even before they follow anyone. It requests `GET /api/social/feed?scope=community`. Each page uses the time and id of its last post as an opaque cursor. A row of suggested readers follows the fifteenth post when there are more. Posts waiting to be sent and failed attempts stay at the top.

New arrivals wait behind a pill. Tap it or tap **Fil** again to bring them into view. Pulling down refreshes the list and shows arrivals immediately. The header and bottom bar slide together and settle fully in or out of view when scrolling stops. The publish button stays available. Opening a post and returning keeps the reader's place.

`GET /api/members/{id}/posts` reads the posts of one member for their profile. With `preview=true`, the owner reads them as a member who does not follow them.

A refresh of the feed reads it again from its first page, at most 60 posts down, and leaves the posts under them as they were, as [Offline and cache](../architecture/mobile.md#offline-and-cache) explains, so that a page still on its way or failed at the end of the list never keeps the newest posts away. That page has a **Réessayer** (retry) of its own. A post the server takes appears at once on top of the open lists and of its author's **Activité**, whatever published it: the composer, a review or a quote shared from the reader.

Each post behind [the spoiler gate](reading.md#the-spoiler-gate) or marked **Spoiler** keeps its own row. The author, novel, chapter number and rating remain visible. The words, images and chapter title stay hidden until **Afficher**. A single tap reveals both kinds of spoiler, asking the server only when it withheld content. The writer sees their own post. For an unnumbered chapter the label reads **Un chapitre que vous n’avez pas lu** (a chapter you have not read).

In the feed, profile activity and on the post page, **modifié** appears beside the original publication time after an edit. A GIF uses its preview when animations are off. A novel opens from its heading. **Ajouter à la bibliothèque** uses Explorer’s category choices and duplicate checks. A review follows the book and stars. A quote shows the print kept by the post at its original aspect ratio. Tap it to open the full card. **Afficher plus** expands long text in place. The opened post shows the full text. Hold your own caption for **Copier le texte** or select text in another member’s caption. When a quote has no caption, **Copier le texte** in the post menu copies the words on the card, including corrections and omissions.

The Activity tab keeps its timeline and shares the feed’s image grid and spoiler veil. Tapping an image opens the same gallery at the selected image, which shows a spinner while the image loads and a broken picture when it cannot. A veiled post keeps its discussion and reply bar hidden until the reader reveals it. A tap on the comment button waits for that reveal before scrolling to the discussion.

Opening a post on Android keeps the same text, cover and attachments as in the feed. The cover extends behind the back button. Scrolling fills the bar and brings in the author's name. A tap on the post opens at the top, while its comment button goes to **Commentaires** (comments) and the live count. Back returns to the same place in the feed.

The app shows the row tapped in the feed while the post loads. A failed refresh leaves the post and any loaded comments in place with a retry. While the page is visible, the app checks for changes every 30 seconds and when the reader returns. Opening a comment notification unfolds its thread and briefly highlights the message. An answer under a hidden comment waits for the reader to reveal that comment first. If that comment is gone the page says so above the remaining discussion.

While a post is veiled, the app disables its heart and offers neither sending nor sharing, and its menu leaves out **Télécharger** (download) and **Copier le texte** (copy the text). Revealing the post brings them back.

Hiding a post writes a row of `social_hidden_post` for that reader. Reporting a post also hides it from the reporter. Once the API confirms a hide, report, mute or block on the post page, the app updates the feed so the change is visible on return. A post hidden from its page leaves **Annuler** (undo) on the screen the member comes back to, as **Masquer** (hide) does in the feed: the root of the app draws that notice (`HiddenPostsScreen`). The feed keeps a hidden post in its place, out of sight, when it reads its posts again, so that **Annuler** shows it at once. The menu of the post page has the entries of the feed, **Épingler au profil** (pin to profile) for a quote included.

An administrator can move a misplaced spoiler to a chapter of its novel (`PUT /api/admin/social/posts/{id}/chapter`) or take the post down. Only the author can still read a post marked `takenDown`. The feed, post page and Activity tab show the author **Masquée par la modération** (hidden by moderation). [Security and privacy](../architecture/security.md#reports-and-moderation) explains how reports are reviewed.

## Replies and reactions

A quote post keeps the print selected at publication, including the passage, its chapter, the words and any image. Send `quoteId` and optionally `printId` to publish one of the author's prints for that quote. Without a print id the server takes the current card, or records a plain quote. Only one post can use a given saved quote. Changing the card or deleting the private quote leaves the post, its pin, replies and likes intact. The spoiler mark follows the quote until deletion, then keeps its last value. The [passage](reading.md#passage-anchors) remains available through `GET /api/social/posts/{id}/anchor`.

Removing a review detaches it from the feed. A separate caption remains a post with its own likes and replies. The API returns the original kind and sets `attachmentDeleted` so the app can label the missing review. The discussion keeps its original audience, chapter link and the last mark of the review.

When the author withdraws the whole post, or removing a review leaves no caption, the post loses its contents and likes. A reader who can see a reply still sees the thread in the feed, with a neutral placeholder (`deleted`) instead of the original post. Replies remain open. The placeholder disappears with the last visible reply and never appears as a publication on the author's profile. Removing a post alone leaves the original review or saved quote intact.

Anyone who can read the post can join its [discussion](community.md#post-comments) after accepting the community terms, within the usual comment limits. New comments inherit the audience of the post, even when their author has a private profile. [Replies protected before the migration](../architecture/data.md#feed) keep their additional audience check. A block, mute or report that hides a root also hides the replies under it. The feed's `replyCount` counts exactly the live messages the reader would see in the open discussion.

Clients using `GET /api/social/posts/{id}/replies` still receive a flat cursor page in descending id order. It includes answers to replies and skips deleted placeholders. A GIF alone reads as **GIF**. A comment by someone else with a mark on it or its thread starter reads as **Spoiler hidden** in English or **Spoiler masqué** in French. Posting to this path starts a root in the same discussion. It keeps the original body-only request fingerprint for retries.

The author of a comment, the author of the post who can see it and an administrator can remove it. A suspended member can remove only their own writing. The response exposes this decision as `removable`. Only an administrator removing someone else's comment settles its reports. Other removals leave the evidence in the moderation queue. The current report route and the installed clients' reply report route both identify the same `REPLY` case.

Tap the heart on a post or any of its comments to like it. Tap the heart again to take the like back. The count appears from the first like. On the open page, double-tapping the post or a comment shows a large heart over its button. This adds a like if needed and always leaves the heart on. In the feed, tapping the post opens it. Holding text on another member's post still selects it.

The API stores one like per member and post in `social_reaction`. Use `PUT /api/social/posts/{id}/reaction` to like the post and `DELETE` to withdraw the like. A [comment heart](community.md#post-comments) uses a positive vote. The migration `2026-12-29_55_answer_hearts.sql` also converted heart emoji on comments to positive votes where the member had no existing vote. Negative votes and other emoji remain in the database for app 1.15.

`GET /api/social/posts/{id}/likes` and `GET /api/social/comments/{id}/likes` page through the members who put a heart (`LikerResponse`). The reader comes first, marked `mine`. The others follow from the latest heart on a comment, and in the order of their ids on a post, whose hearts carry no date. The names and `totalElements` leave out the members the reader muted or blocked and those who blocked the reader, as the count beside the heart does. A closed account stays counted, with `authorDeleted` in place of its name. The lists follow the same access rules as the discussion. A post out of reach or a removed comment answers `404`, and a veiled post `POST_DISCUSSION_HIDDEN` until the request says `reveal=true`. A withdrawn post has lost its hearts and answers `404`, while the comments left under it keep theirs. `PostLikeControllerIntegrationTest` holds these answers.

In the app, holding a heart that has a count opens **J’aime · N** (Likes · N), from the feed, the open post or a comment. The reader comes first, with **Vous** (You) under their name. Tapping a name opens the profile, except for a closed account. `LikesPanel` loads the next page as the reader nears the end of the list, and the title follows `totalElements`. While it is open, the list is read again every 30 seconds and when the reader returns to the app, so a heart taken back leaves it. It closes once the post or the comment is gone. `LikesRepository` shares one lock per post or comment with the calls that change its heart, so a like the reader has just given or taken back reaches the server before the list is read.

The app sends an `Idempotency-Key` for chapter, passage and post comments. The older reply route also accepts a key. The API records the author, operation, key, request fingerprint and result together in `creation_receipt`. A replay returns the existing result, rejects different content under that key and cannot recreate a deleted comment. Older clients may omit the header.

Android keeps each comment draft for the account, post and writing target, including the chosen mentions, GIF and spoiler mark. Choosing **Spoiler** before typing keeps the mark for that reply across a change of target or an app restart. The mark alone cannot be sent. An unconfirmed submission keeps its key for a retry. If a send fails, the bar keeps the words and shows the reason. The reader chooses when to send again.

## Follows and suggestions

A block starts from a profile, a post or the confirmation of a report, and all three ask through `BlockMemberDialog`, which states every consequence, stays open until the server agrees and says why it refused. Blocking a member from a conversation or the mailbox uses the same relationship update, with a confirmation of its own. Suggestions, searches and open member lists react to the change. `RelationshipRepository` announces each block or mute, set or lifted, on one flow, `restrictionChanges`. The feed and the page of a post drop the member's posts and replies, and the open discussions and reviews are read again. A reported comment follows the same path through `reportedComments`, and a reported review leaves the open lists and the posts that share it through `PostChange.ReviewReported`.

Following a public profile creates a `FOLLOWING` row in `social_follow`. A private profile receives a `REQUESTED` row that its owner can accept (`PUT /api/me/follow-requests/{memberId}/accept`) or decline. A request is answered from the bell or from the list of requests: declining it waits for **Annuler** (undo) in both, and `RelationshipRepository` announces every answer on `answeredRequests`, so that the bell, its count and the list drop the request together. Making the profile public accepts pending requests from active, unblocked members in the same transaction. New follows, requests and acceptances publish a `MemberFollowEvent` for [social notices](notifications.md#social-notices).

On a followed member’s profile the bell sits between the message button and **Abonné** (following). Sharing stays in the top bar. When you follow a public profile, a five-second notice confirms that you will hear about new posts. Tap **Régler** (adjust) in the notice or tap the bell to open **Ne rien manquer** (don’t miss a thing). Choosing a level closes the sheet immediately. If saving fails, the bell returns to its previous setting and the app explains why. Search results, lists and suggestions keep the follow button alone.

A follower chooses what rings the bell for each member they follow. Existing and new follows start at **Toutes ses publications**. A private request starts there when accepted, including when the profile becomes public. Repeating a follow keeps its setting. Unfollowing forgets it and removes that follow's publication notices.

| Choice in **Ne rien manquer** | `alerts` | What reaches the bell |
|---|---|---|
| **Toutes ses publications** | `POSTS` | Every new feed post, whatever it carries |
| **Publications et réponses** | `POSTS_AND_REPLIES` | Every new feed post and every comment the member writes under a readable post |
| **Seulement ses avis** | `REVIEWS` | The first rating or review on a novel and a post sharing a review, once per review |
| **Désactivé** | `OFF` | No publication notices. The reader still follows this member and sees their posts in the feed. |

`PATCH /api/me/following/{memberId}` takes a body such as `{"alerts":"REVIEWS"}` and returns `{"relation":"FOLLOWING","alerts":"REVIEWS"}`. A missing or pending follow gives 404. The follow response, the profile's `member` and member summaries in lists and search all give the signed-in viewer's choice. A null `alerts` means there is no bell. A plus means `OFF` and a tick means any of the three active levels. A change applies to future publications. The [publication notices](notifications.md#publications-by-followed-members) have a separate switch on each phone.

**Masquer ses contenus** (mute) filters a member out of the feed and suggestions. They remain searchable and appear with `muted` set in member lists. Their follow requests still count and the recipient can accept or decline them without receiving a notice. A reader can visit a muted profile within its normal audience and restore its content there or under **Sécurité et confidentialité** (security and privacy), **Membres en sourdine** (muted members).

Reporting a member sends the report to moderation. The action returns to the profile once [the report is settled](../architecture/security.md#reports-and-moderation), and it stays available after a block. The confirmation screen offers separate choices to mute the member, block them or finish. A block also prevents [direct messages](messaging.md#settings-and-reports).

Member lists, mentions, the search of the conversations and that of the recipients of a message share the same case and accent folding in PostgreSQL. The query `theo` finds `Théo`, while `%` and `_` match those characters literally. Member search (`GET /api/members/search`) ranks the exact pseudos first, then the prefixes, then the members the viewer follows, then those who follow the viewer. In the app, the search icon of the Fil's bar opens it, with a follow button on each result; Explorer searches novels only. A profile also lists its followers, the members it follows and the followers the viewer knows.

The suggestions of readers to follow are computed on read by `MemberSuggestionService`, with no table of results. A member is suggested for the strongest of four reasons. Their shared categories hold novels of the viewer's library, each weighing more while the viewer reads it, members the viewer follows follow them, they follow the viewer, or they were recently active. Each suggestion shows its reason with up to three novels or faces, and the list stops at the hundredth rank, past which a suggestion says little. Shared novels count only when the viewer may read the member, so that a private profile is never suggested through its books. A dismissed suggestion is stored in `social_suggestion_dismissal`. The Android app removes it from the suggestions without a confirmation banner. The member remains available through search. A long press on a suggested reader offers the same three choices in every carousel and list, which `suggestionMenu` in `core/ui/person` builds: **Envoyer un message** (send a message), **Ne plus suggérer** (stop suggesting) and **Signaler** (report).

### Android 1.13

App 1.13 shows the latest caption with plain handles and a still image for a GIF. It has no edit indicator or post editor. Its [flat list of replies](#replies-and-reactions) includes answers without the thread controls.

All four alert levels look like the same active follow in 1.13. Opening a profile leaves the choice intact. The [bell](notifications.md#social-notices) and its unread count omit kinds this version cannot open. See the separate limits for [marked content](reading.md#the-spoiler-gate) and [messages with cards](messaging.md#app-113).

## Public profiles

While a profile is visible, the app checks its header, follow status and access every 30 seconds. The check waits for any follow or bell change in progress and leaves notifications unread. A profile that turns private drops its tabs for visitors outside its audience and shows its header above the private profile notice.

The Android profile editor stores unfinished pseudo, bio and customization changes on the device under the signed-in account. Saving or explicitly discarding a draft clears the corresponding changes. Drafts stay on the phone after a sign-out and come back at the next sign-in, unless the member asks to remove the data of the phone. Unsaved avatar and banner files are outside this recovery path.

The profile grid shows every card whole in cells of the same shape, a square or a story one over its own blurred picture. It reads the current card with `GET /api/members/{id}/posts?kind=QUOTE`. The pin and a revealed tile use `GET /api/social/posts/{id}/profile-quote` with optional `preview` and `reveal`. Both fall back to the published print after the quote is deleted. The feed, individual post and links sent in conversations always show the published print. A failed reveal leaves the veil in place.

The publication count in the profile header matches the notes and reviews visible to that visitor in **Activité**. Quotes have their own tab. The count excludes withdrawn threads and posts the visitor hid or reported. A post taken down by moderation counts only for its author.

`GET /api/members/{id}/profile` returns what a visitor sees of a member: their header, up to three novels in their showcase (`social_showcase`), the categories of their synced library they chose to share (`social_shared_shelf`), each with the novels of their library filed there, those the catalogue holds located at the edition the member reads them in, and the others shown by the snapshot their devices synced with the source and the address, by which a visitor's phone opens them before a report links them, except those of a source of a repository, which stay out of the shelf until a report does, as [Sync](sync.md#what-the-community-reads) explains, a pinned post, which can only be one of their own published quotes, and their accent colour. A private profile shows all of this to its followers only. Its owner sets these choices through `PATCH /api/me/social-preferences`, kept in `social_preference`, which also holds the spoiler mode of the member.

On Android, **Sécurité et confidentialité** (Security and privacy) opens **Visibilité du profil** (Profile visibility). Each switch takes effect immediately. If the server refuses a change, the app restores the confirmed value and shows the reason. **Compte** (Account) opens **Modifier le profil** (Edit profile), where the same choices wait for **Enregistrer** (Save). Both pages offer a preview of the saved profile.

Sharing the library requires at least one category. If none is selected, turning on **Bibliothèque** (Library) opens **Catégories partagées** (Shared categories). Cancelling leaves sharing off. Applying a selection preserves shared categories unavailable on this phone. Turn off the Library switch to hide the whole tab.

**Voir mon profil comme un membre** (View my profile as a member) shows the owner their profile with `preview=true`, taken by every route of the profile whose answer depends on the reader. `SocialAccessService.profileViewer` then answers as for a member who does not follow them: the header, the posts, the comments, the stats and the pinned quote, which `GET /api/social/posts/{id}` gives, all read with the same rights. A tab the visitors do not see carries **Visible par vous seul** (only visible to you) above its content for the owner.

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

The comments of a profile come from `GET /api/members/{id}/comments`, which merges the comments under chapters and on passages by date and follows [the spoiler gate](reading.md#the-spoiler-gate). A closed comment keeps a chapter locator without its title. A visitor does not see the replies written in the thread of a member they blocked or who blocked them, nor a comment they reported or the replies of the thread it opened, and mentions link to the same members as in the discussion. The stats come from `GET /api/members/{id}/stats` for a period and the time zone of the viewer: the chapters read, the novels completed, the reading days, the time spent reading (`readingTimeMs`) and the months of the period. They are computed from the chapters the member's devices synced as read, each dated by the SQL function `member_read_at`, which the suggestions of readers and the novels in common of a conversation also use: its last finished reading, else its last reading, else, once the member cleared their history, the date of the position they reached in it, else the time it was marked read. A chapter read again to its end keeps the days it was finished before: `member_chapter_finish` holds every finish, and the reading days, the streaks, the calendar and the hours count each one. The chapter still counts once in each total: the chapters read in the period, those of each month and those of each novel. A chapter marked read without being opened has no finish and counts on the date `member_read_at` gives it; opened on a later day without being finished, it counts on the day it was marked and on that of its last reading. When the member then reads it to its end, the app sends the day it was marked with that finish, so that this day stays a reading day too. The time spent reading adds the `read_duration_ms` every device synced for the chapters dated in the period, a chapter started but not read included, dated the same way; one the history was cleared of before the member scrolled it has no date, and its time counts in the whole history alone; a chapter of a novel the catalogue does not hold yet counts, but brings no work or completion, and a novel is completed once an edition the member reads it in is read to its last chapter the catalogue holds; the streaks, the calendar and the hours of reading are given to the owner only, and the streaks and the calendar span the years, whatever the period. The app reads the stats again each time the member comes back to the tab, after sending the readings that wait on the phone.

## Media

The images of a post are uploaded before the post, one at a time, through `POST /api/social/media`. Whatever the client sends, the API stores a fresh JPEG of at most 2,048 pixels on its longest side, without metadata or location, and returns its id with its size and its dominant colour. A row of `social_media` keeps the image with its owner, its place in the post and a description for screen readers of up to 500 characters; publishing the post attaches the images it names. The size limits of an upload are those of [Security and privacy](../architecture/security.md#uploads).

An image can lose its post: the composer was closed before publishing, or the post was deleted. `MediaOrphanJob` runs every hour at minute 20 and removes the images that no post carries a day after their upload. It deletes the files only once the deletion of their rows has committed, so that a file is never served without its row. A sweep that rolls back therefore keeps the files of the rows it restores.

## The post outbox

The bubble saves each change in the account's `ComposerDraftStore`, including a novel selected before the first word. A novel alone waits for content. Starting a post from outside the bubble puts an unfinished draft aside, including its words, mentions, attachments and Spoiler setting. Opening the quill brings it back intact after the new post is published, dismissed or left in the outbox. Words written on a shared quote or review stay with it when the bubble closes, and return the next time the member shares the same one. Choosing an attachment inside the bubble adds it to the current draft. Each account has one separate edit draft for an already published post. Editing a failed post writes to its own outbox row and leaves the ordinary draft alone.

The gallery offers only the places left of the four pictures of a post. The app says how many it left out when a gallery without a limit gives more. It keeps the pictures in the order selected. At the next start it deletes any files that no draft or waiting post names.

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
    Outbox->>API: POST /api/quotes/{quoteId}/card/prints
    API-->>Outbox: Print id for the post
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

A shared review goes through the same outbox. Delivery continues after leaving the reviews, and a failure shows its reason and its retry both in the feed and beside the review. When the API answers `REVIEW_ALREADY_POSTED`, another device shared it first: the post leaves the queue without a failure when it holds the review alone, and stays there with the reason when the member wrote words, which they can publish without the review.

A post queued offline leaves automatically when the network returns. The queue remembers this across restarts and waits for the same account. A delivery interrupted by the end of the process otherwise comes back as a failed post at the next start. The outbox belongs to the account that sent the post. A sign-out stops the delivery before its next request and leaves the draft in that account's slot, which the next sign-in of that account finds again. Messages have an outbox of their own, which [Direct messages](messaging.md#delivery-and-the-outbox) explains, and [record 0009](../decisions/0009-publish-events-in-memory-and-keep-outboxes-on-the-client.md) explains why the reliability of delivery lives in the app.
