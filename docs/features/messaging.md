# Direct messages

Members write to each other privately, from the envelope of the **Fil** tab (the feed). A conversation joins two members, carries text, GIFs and shared books, quotes and posts, and shows when the other member is typing and has read. This page explains who may write to whom, how a first message becomes a request and how the app delivers a message on a bad network without sending it twice. It then covers what a shared post or quote keeps, the reactions and mentions, the stream that keeps a conversation live, and the settings and reports. The `messaging` module of the API owns the conversations; the messages exist in the Android app only (`feature/messages`).

## Conversations and requests

A conversation is a row of `dm_conversation` with a row of `dm_member` for each of its members. Each member row keeps that member's view of the conversation: its state, whether they muted, pinned or archived it and the last message they received, read and saw. The schema knows two kinds of conversation, `DIRECT` and `GROUP`, but the API only opens direct ones, and a unique pair of members guarantees one direct conversation per pair. `POST /api/messaging/conversations` returns that conversation, opening it on first use, and `GET /api/messaging/conversations` lists the conversations of a member, pinned first. Its `filter` names one of four lists: `inbox`, `unread` for the conversations of the inbox with a message to read, muted ones included, `requests` and `archived`.

A message brings an archived conversation back to the inbox of its recipient, where it counts in the envelope and rings like any other. A conversation both muted and archived stays archived and silent. `MessagingAccessService.heardBy` states that rule once, for the counts of the envelope and for the alerts of the phone, so archiving a conversation with unread messages also withdraws its alert.

A member chooses who may write to them. The API checks that choice when opening an empty conversation and on every send or edit (`ConversationService.requireReachable`). It locks both accounts in id order and reads accepted follows directly from `social_follow` by member id. A pending follow request grants no messaging rights.

| Audience | Label in the app | Who may write |
|---|---|---|
| `EVERYONE` | **Tout le monde** | Any member |
| `FOLLOWING` | **Personnes que vous suivez** | The members the recipient follows |
| `FOLLOWERS` | **Vos abonnés · profil privé** | The followers of the recipient who may read their profile |
| `NOBODY` | **Personne** | No one |

A member who never chose an audience gets `EVERYONE` with a public profile and `FOLLOWERS` with a private one, so that a private profile is not open to strangers by default. `FOLLOWERS` is no choice the server stores: the app offers it to a private profile only, whatever the member chose before, and picking it gives the default back (`useProfileDefault`). The settings carry that default in `defaultAudience`, so the app knows when to offer it. The blocks between two members apply above all of this, as [Security and privacy](../architecture/security.md#privacy-and-blocking) explains.

What the next message of a member to another would meet has one rule, `ConversationService.reach`, which the opening of a conversation, the sending and the candidates (`GET /api/messaging/candidates`) share. The candidates carry it to the app before anything is written:

| Reach | What the next message meets |
|---|---|
| `OPEN` | It arrives in the conversation |
| `REQUEST` | It starts a request |
| `PENDING` | It is refused with `REQUEST_NOT_ACCEPTED`: a request, sent or received, still waits for its answer |
| `CLOSED` | It is refused with `RECIPIENT_REFUSES_MESSAGES`: the audience leaves the sender out |

`PENDING` does not say whose answer is missing, so it does not reveal a declined request. The sheet that sends a book or a post greys the people out of reach, `PENDING` and `CLOSED`. The search of a new message writes **Demande en attente** (request pending) under a name and still opens the conversation, where the request can be read or accepted.

An audience that closes also closes the conversations already open. The app checks who may write on entry, on reconnection and when the conversation changes. A change to the messaging audience or profile privacy refreshes the other member's open conversation. Their draft stays on the device. While it is `CLOSED`, a line says so in place of the field, and the messages offer neither reply nor edit. Each refresh of such a conversation reads the reach again, so the field comes back once the member takes messages again, such as after a message sent again got through. The reactions stay, as the API takes them from the two members of an accepted conversation. The profile of a member who is closed hides its **Message** button. The lists of members and the search always offer to write, since their rows do not carry the reach: the conversation then opens and gives the answer.

A first message to a member who does not follow the sender is a request. The conversation then waits on the recipient's side in the state `REQUEST`, under **Demandes** (requests), and the sender cannot add a second message until it is accepted (`PUT /api/messaging/conversations/{id}/accept`), since a request holds one message. The [community limits](../architecture/security.md#community-contributions) count the first message of each new request. Declining (`DELETE /api/messaging/conversations/{id}/request`) is silent: the sender is not told, and the conversation stays declined on the recipient's side until the recipient opens it again themselves, which brings it back as a request. Deleting a conversation hides all its messages for the member who deleted it only; a pending request cannot be deleted, only declined. Its message cannot be deleted for oneself either, since the request would leave the list while the sender still waits for an answer: the API refuses both with `REQUEST_DECLINE_REQUIRED`.

A request can carry a card, the sender's note and its mentions together. They count as one message and arrive under one `clientId`. Editing that message keeps the request pending. Its alert remains a generic invitation until acceptance.

A conversation becomes `closed` for a member when the other one closes their account or blocks them. The reader keeps the history they could already see, including replies and reactions. Existing moderation reports stay on file. The reader's own blocks, hidden messages, declined requests and mute and archive choices still apply. They can mark the conversation read, hide it, report it or report a message. They can report or decline a pending request, but cannot accept it, send a new message, edit a message or add a reaction. After an account closure they can still delete their own messages for everyone. After a block they cannot, since the member who placed it may lift it to report them. A retry of an already stored message with the same `clientId` and content still returns it. After an account closure the conversation shows `member.deleted` and has no profile link. Once the app learns of the closure, its outbox stops sending pending messages to that person.

A block takes the conversation away from the member who placed it only. The blocked member keeps it so that they can report what they received, and the other member is told nothing: no receipt, event or push follows from what the blocked member does there. The API leaves out the picture of the member who placed the block (`member.avatarUrl` is null), since they may change it later. The messages received before the block still count as unread but raise no alert. Lifting the block opens the conversation again for both.

## Delivery and the outbox

`POST /api/messaging/conversations/{id}/messages` sends one message of kind `TEXT`, `GIF`, `NOVEL`, `CHAPTER`, `QUOTE` or `POST`. The words go in `text` for every kind. The API also accepts `body` as an input alias. `TEXT` needs words. The other kinds take an optional note beside the GIF or the item named by `objectId`. Each message can carry up to 2,000 characters, five mentions in `mentionedUserIds`, a `replyToId` and a `spoiler` mark. The note, card and mark share a single row of `dm_message`.

On Android, the card or GIF sits above the note in one bubble. The **Spoiler** button appears to the left of the quick emoji as soon as the member types or attaches something. It covers the whole message. Removing or replacing an attachment keeps the words, mentions, reply and mark.

The client assigns one `clientId` per send. `DirectMessageService` matches a retry against the original fingerprint, even after an edit. An omitted or false `spoiler` keeps the fingerprint used by installed apps. A different note, mention list or mark under the same id gives `409`. A message hidden by its sender gives `410`. `MessageWriterService` stores the message and mentions together and publishes a `MessagingEvent` for each member's stream and a `DirectPushEvent` for the recipient.

`MessageOutboxRepository` (`core/data/messageoutbox`) keeps the field, the draft set aside during an edit and the pending messages of each conversation in a file per account beside the other drafts. Delivery runs in the scope of the application and waits for the file containing the message and its `clientId` to replace the old draft. If the write fails, delivery waits for a retry. If the app stops after the server accepts the message, the next attempt uses the same key.

A `MessageDraft` keeps the attachment, note, mentions, reply and spoiler mark together. For a book chosen on the phone, `DraftBook` keeps the local novel and chapter identifiers so the member can reopen the chapter picker after restarting the app. Only the server identifier goes into the request. A retry sends the whole message with its original key. Taking a refused message back restores the whole draft. Copying it puts the available attachment text or URL and the note on the clipboard together.

The messages of a conversation leave one after the other, in the order they were written, and the conversations do not wait for each other. A failure for now, such as a missing network or a server that is down, holds the message and those behind it. They leave again under the same ids when the app opens or finds the network again, from any screen, and otherwise after a pause that grows from five seconds to five minutes, which each conversation counts on its own. When the server asks for a wait (`Retry-After`), the app tries nothing again by itself before it is over, not even when it opens or when the job below runs. The API turns each id into at most one message, so a message whose answer was lost is sent again without arriving twice. When an update of the app no longer reads the card, the reply or the mentions of what was kept, a draft keeps its text and a message stops under **Non envoyé** (not sent) with its own, and the others are not touched. The outbox belongs to the account that wrote it: a sign-out stops the messages, and they leave at the next sign-in of that account.

The messages also leave while the app is closed. Whatever waits asks WorkManager for one job per account (`MessageWork`, `core/data/messagework`), which Android starts once the phone has a network. `MessageWorker` hands the account to the same outbox, waits for the answers and comes back later while something still waits. It sends nothing when another account is signed in, and the job goes with the data of its account. An app the member force-stops in the settings of Android sends nothing until it is opened again, since Android then runs none of its jobs.

The server can refuse one message while the next ones leave. The refused message stays under **Non envoyé**. Holding it, or its actions under TalkBack, offers to send it again, to take it back into an empty field, to copy it or to delete it from the phone, which can be undone for a few seconds. A message under **En attente** (waiting) offers the same without the retry, since it leaves on its own; taken back or deleted, it no longer leaves. Once a message is on its way it offers nothing until the server has it, then the actions of a stored message. The list of conversations says **Non envoyé** in place of the last message while a conversation keeps a refused one, and says nothing of one that waits. A `RECIPIENT_REFUSES_MESSAGES` closes the field. A conversation that closes keeps its unsent messages to copy or delete.

Deleting a conversation or declining a request shows a notice with **Annuler** (undo) on the screen the member comes back to, a profile included: the root of the app draws the notices of `MessageSessionViewModel` over every screen. Until the notice ends, the unsent messages of the conversation stay in the outbox marked as `removing`, so that none leaves. **Annuler** lets them go again, and so does a removal the server refuses or that cannot reach it; a removal the server accepts drops them, and what the member wrote in the conversation meanwhile leaves after it. The device does not keep the mark: when the app dies before the removal went, the conversation and its messages are still there at the next start. The conversation then leaves the lists and `MessagingCacheStore` at once, whether or not the messaging stream is connected.

`ConversationOutbox` (`feature/messages/draft`) shows that outbox on the open conversation. When a page of messages loads, it drops the pending messages whose id it finds there, so that a message delivered but never acknowledged does not show twice.

The following diagram shows a message from the composer to the other member:

```mermaid
sequenceDiagram
  accTitle: Delivery of a direct message
  accDescr: The outbox posts the message with its clientId. The API stores it in dm_message, then, once committed, the messaging stream tells the other member's app and the receiving phone checks current unread messages before displaying a notification.
  actor Sender
  participant Outbox as MessageOutboxRepository
  participant API as API, messaging module
  participant Store as dm_message
  participant Peer as Other member's app
  participant FCM as Firebase Cloud Messaging
  Sender->>Outbox: Sends the draft
  Outbox->>API: POST /api/messaging/conversations/{id}/messages with the clientId
  API->>Store: Insert the message and its mentions
  API-->>Outbox: The message
  Outbox->>Outbox: Drops the pending entry
  API-)Peer: MessagingEvent MESSAGE on GET /api/messaging/stream, after commit
  API-)FCM: DirectPushEvent, after commit
  FCM-)Peer: Signal a new direct message
  Peer->>API: GET /api/messaging/conversations/alerts
  Peer->>API: PUT /api/messaging/conversations/{id}/delivered
```

Hold a sent message and choose **Modifier** (edit). The phone puts the existing draft aside and restores it after saving or cancelling. The sender can edit the words, mentions and **Spoiler** of any message without a time limit. `PATCH /api/messaging/conversations/{id}/messages/{messageId}` takes the new `text`, `mentionedUserIds` and an optional `spoiler`. Use an empty string to clear a note or to change the mark on a card without words. Omitting the mark preserves it. The attachment and the reply target stay fixed. Only a change sets `editedAt`, which the app uses to show **Modifié** (edited) beside the time.

Deleting a message for everyone (`DELETE .../messages/{messageId}/everyone`) empties its content, mark, mentions and reactions, and leaves a trace that a message was removed. Deleting it for oneself only hides it from that member, in `dm_hidden`.

The app keeps the first page of the inbox and the latest thirty messages of the twenty conversations opened most recently in `MessagingCacheStore` (`core/data/messagecache`), a folder per account, so that the messages show at once and offline.

When a list of the inbox or the search of a new message cannot load, the reason and **Réessayer** (retry) take the place of the rows only: the folders and the search field stay, so the member can still go to a list the phone kept. A search that fails shows none of the rows of the previous one, and leaving a search shows at once the inbox the phone kept, until the server answers. The search of a new message and that of the sheet that sends a book or a post read on page after page, and keep the people already found while the member goes on typing. A conversation that could not refresh keeps its messages under a banner that offers the same retry. Archiving, muting, pinning, accepting or blocking from the inbox changes nothing when the server refuses it or cannot be reached, and a notice says why, on the folder the member is looking at by then (`MessageSessionViewModel`). A block refused inside a conversation closes its sheet for that notice to show. A conversation that rises to the top of the list shows at once when the member is at the top, and leaves the rows in place further down (`StayAtTopEffect`). A reaction shows at once. When it could not be sent, a notice says so and the message goes back to the last reaction the server accepted, even after several quick changes.

## Shared posts and quotes

Tap **+** in a conversation to choose **Roman** (novel), **Citation** (quote) or **GIF** from the same [attachment drawers](social.md#posts-and-the-feed) as the post composer. The selection appears on a removable line above the field. To choose a chapter, tap **Roman entier** (whole novel) on that line. Pick **Roman entier** again to return to the book. The phone resolves both server identifiers through `AwaitNovelLink` before attaching the chapter. If the link is pending, the member can retry without selecting it again.

A novel card shows its author and the library action. A chapter card shows the chapter beside a blue dot. Both open the novel page. Tap a quote to see the [full card](community.md#a-card-alone-on-the-screen), then **Ouvrir le roman** to go to its passage. A shared post uses the compact feed layout. Tapping its quote opens the card and tapping the rest opens the original post. The library action works directly on the card.

A member can send a novel, a chapter, a quote or a post from its share button (`feature/messages/sendto`). Check the preview, choose one or more members, then add an optional note and mark the message as a spoiler if needed. Each recipient gets one message, including when it starts a request. A retry only targets recipients who did not receive it. The **Envoyer** (send) sheet can use a conversation the phone already knows offline. It needs the network to open a new one. A refusal stays in the sheet with a retry. If the sheet has closed, a notice names the person the message did not reach and the conversation keeps it under **Non envoyé**.

The two sheets share the same recipient lookup. The app checks recent conversations against the permissions in the current directory page, then asks separately about anyone missing from that page.

Sharing your quote from the reader, La Forge or the card viewer shows the first four people in **Envoyer**, recent conversations first, then people the sender follows. The share sheet and **Envoyer** are two steps of one sheet. A tap on a face goes on to **Envoyer** with that person checked, and **Chercher** goes on to it with the search field focused and no selection. Opened with **Chercher**, the sheet leaves the card out so that the people have its room. Opened on a face, it shows the card, which folds away while the search field is in use and unfolds once the search is empty and the keyboard closed. When the window changes size, typing continues in the search or the note, whichever had focus. The square preview leaves the card's original format intact in the conversation and in other apps. After sending to one person, tap **Voir** (view) to open the conversation. Back returns to the same spot in the chapter with the quote card closed. If the line width or height changed, the reader restores the first visible line.

A direct quote (`kind=QUOTE`) carries its own print. Set `objectId` to the sender's quote id and optionally `printId` to a print of that quote. Without it the server selects the current card or takes a copy of the plain passage. `MessageShareResponse` carries the saved title, cover, author, chapter, source number, words and paragraph. Its optional `print` includes the finished image and recipe. A schema 2 design remains readable in `card`. After a merge the locator still opens the surviving work.

The sender must own the quote and any explicit print. Retrying a delivered message with the same key and content returns the stored message even after the quote is deleted. The recipient can open the passage through the message's `/anchor` route. This grants no access to the sender's private collection.

Changing the card, deleting the quote or closing the sender's account preserves the shared words, image and anchor. The author's spoiler mark follows the quote until deletion. The last mark then stays with the print. The sender can still mark the message separately. A protected preview omits the image and recipe along with the excerpt. Search, reply excerpts and alerts check `dm_preview_open`. A message that had already lost its source before migration keeps its saved details, with a veil if the mark was unknown. The server cannot recover a missing block hash.

Withdrawing a direct quote for everyone releases its print. A message of kind `POST` follows the original post instead. If the post is missing, withdrawn, taken down or out of the sender's reach at send time, the API returns `404 RESOURCE_UNAVAILABLE`. When the post is withdrawn after delivery, the message loses its thumbnail and card. `SharedSourceListener` asks both open conversations to refresh affected messages through `UPDATED`, including messages already read. It also refreshes outstanding alerts.

A shared post keeps only the id of the post alongside the sender's note. Both the full card and `dm_preview_open` check the post through `social_post_access` with deliberate access. Previews also exclude withdrawn and moderated posts. In a conversation, `MessagePostResponse.post` is the feed's `SocialPostResponse`, with the reader's access, reactions, author rules and spoiler gate. Its `mine` refers to the author of the post. Forwarding someone else's post keeps the sender's note visible to them, while the post itself still requires a reveal when the sender is behind. `SocialFeedService.posts` reads the posts in one query per page, including a page where the same post arrived from both members. A deleted or inaccessible post has `available=false` and no nested post. Since the server can no longer verify its chapter and marks for the reader, a received note on that post stays hidden until the reader explicitly reveals the note. The post stays unavailable. Mailbox lines omit the nested post. The summary fields remain for installed apps. The optional summary fields `chapterNumber` and `rating` let a preview describe a chapter or review without loading the conversation. Android names the writer in the mailbox and reads the chapter and stars from the nested post in a conversation. A quote used as the excerpt keeps its guillemets for app 1.11.0, and `quoted` lets a later app replace them with the marks of its language. A GIF supplies its still as `thumbnailUrl` when visible. An edit updates the shared post on the next read, with mention links filtered for the reader.

## Spoilers and previews

The conversation follows [the six spoiler rules](reading.md#the-spoiler-gate). A sender always sees their own message. For incoming messages, check `spoiler` on the message and on its share or post. The first flag is the sender's choice, which defaults to false. The card flag also accounts for a mark on the original item. When only a mark applies, the app receives the content and veils the words, mentions, chapter title and images together until **Afficher** (show). Copy is available only for visible words.

When reading progress protects a chapter, quote or post, the API sets `spoilerHidden=true` and withholds the words, mentions, chapter title, chapter locator, quote design and protected images. The reader can still see the author, novel, cover, chapter number and stars where present. One tap requests `GET /api/messaging/conversations/{id}/messages/{messageId}?reveal=true` and opens both protections. The mark remains. The Android reply draft, the quoted line of a sent reply, the mailbox and the phone notification keep **Spoiler masqué** even after a reveal. A reveal lasts for the open conversation and leaves the cached page protected. Revealing a reply never reveals the earlier message it quotes.

The mailbox uses `lastMessage.text` first. An alert or push uses `previewKind=TEXT` and up to 120 characters on one line. The reply preview takes up to 160 characters of the current words in `reply.excerpt`. With no words, the mailbox and push keep the card or GIF label and the reply keeps its kind and a null excerpt. A protected preview has `spoilerHidden=true` for **Spoiler masqué** (spoiler hidden) and carries no protected words. A push uses the existing `HIDDEN` kind. Disabling previews or receiving a request keeps the alert generic.

`GET /api/messaging/conversations?q=...` matches the other member's name or visible words anywhere in the conversation, ignoring case and accents. It returns the latest message as usual. Hidden, removed and protected words cannot produce a match. `dm_preview_open` checks the same protections for search, alerts, pushes and the message quoted in a reply.

### App 1.13

App 1.13 offers editing for text messages only, for the first 15 minutes. It sends the card and note separately. For a request it sends the card and keeps the note as a draft. When receiving one combined message it draws the book cover and title with **Roman** or **Chapitre** and the number, its own quote card, the post summary or the GIF alone. The mailbox uses the book title, post author or GIF label. A visible note can appear in a notification or a reply. The old bubble chooses the attachment before it reads `text`, so the server cannot add a note there while keeping one message and its card.

The installed app understands the mark on a book, quote or post card. It knows no mark on a message of text or a GIF, which it would display openly, so the server sends it **Spoiler masqué** (spoiler hidden) in their place. For protected previews it falls back to **Spoiler masqué** on book and quote shares, the post author, **GIF** or an empty text line in the mailbox, **Message** in a sent reply and a generic notification.

The reply draft in 1.13 reads `text` directly from conversation history. Choosing **Répondre** (reply) shows a note there. The server withholds the note when the reading gate applies, and sends 1.13 the same line in place of a note beside a card veiled by a mark alone. A client building its own reply draft must check the original message's marks and reading gate before copying the words into the preview.

## Reactions and mentions

A member may put one emoji on a message, a row of `dm_reaction` per member and message: `PUT .../messages/{messageId}/reaction` puts or replaces it and `DELETE` removes it. The emoji goes through the same `EmojiValidator` as the reactions of the discussions, described in [Comments, reviews and quotes](community.md#votes-mentions-and-gifs).

On Android, the reactions hang on the lower right corner of the bubble, whoever wrote the message, and further emoji make the badge longer to the left. A message shorter than its row of reactions keeps its own place and the row stays within the margins of the page. A tap on the badge lists who reacted. Hold a message to open its quick reactions. Resizing the window keeps them with the held message. Double tapping a message toggles a heart. TalkBack offers the same action with the name of the emoji and whether it will be added or removed.

A message may mention members, five at most, and the API stores the mentions in `dm_mention` for the bubbles to draw. The app reads the name being typed at the caret, as under a chapter, and says so when a sixth member stays plain text. A mention that cannot be made, of a member who blocked the sender, closed their account or is not written in the text, is left out: the message goes with the same words as plain text, so nothing tells the sender of a block. Each mention keeps the name the text has (`handle`) beside the current pseudo of the member. A member who changes their pseudo stays mentioned in the messages already sent, and an edit of the text keeps the mentions whose name is still there.

## The messaging stream

When Android reports a lost network, the app cancels the stream and any pending retry. As soon as the network returns the app reconnects and checks for missed changes. Failures while the network is available still use exponential backoff. The phone checks unread conversations, requests and archives for missed deliveries when the stream opens. A block on an established connection refreshes access and counts without repeating that check.

While the app runs, it holds one stream, `GET /api/messaging/stream?device=<id>`, shared by every screen (`core/data/messages/MessagingLiveRepository`). The stream sends events named `messaging` that say what changed in which conversation, never the content, which the app reads again through the usual endpoints. The following table gives the kinds of event:

| Kind | Sent when |
|---|---|
| `MESSAGE` | A message arrives in a conversation |
| `UPDATED` | A message is edited, removed for everyone or hidden by the member, or its reactions change |
| `RECEIPT` | The other member received or read the conversation |
| `CONVERSATION` | The conversation itself changes: accepted, declined, muted, pinned, archived or deleted |
| `TYPING` | The other member is typing in an accepted conversation where they may still write. The indicator expires after five seconds |
| `REFRESH` | Access may have changed. A block or its removal asks both members' connected devices to reload without naming either member or the conversation |

The server sends events only after commit. Reconnecting with the same device id replaces the previous stream. The same connection carries bell changes and chapter subscriptions. All stream routes share a per-member limit of ten connections by default on each API instance. After account closure the server closes the former member's messaging streams and sends a `CONVERSATION` event to connected partners who can still see the conversation. [The API and its modules](../architecture/api.md#streams-of-server-sent-events) describes the scope of stream delivery.

On Android, `MessagingLiveRepository.bursts` groups changes less than 200 ms apart and leaves out `TYPING`. The response to a reaction joins its live event in the same group when they arrive within that interval. If the stream is unavailable, the response alone still triggers a refresh.

The open conversation reads its newest page only and keeps the older ones on screen, however far up the member went (`ConversationHistory`). It reads them all again when a change concerns an older message, when more came in than a page holds, after a reconnection and after a reading that failed. A message, an edit or a reaction of the member themself is read the same way. The inbox is read once, and one receipt goes out for each conversation.

After a message commits, `DirectMessagePushListener` asks `MessagingPushService` whether it still warrants a high priority push. Each new message travels without a collapse key. For edits, removals, reads, changes in visibility and blocks, the API groups changes for each affected member over two seconds and sends a silent `direct-messages` signal without message content.

The phone checks `GET /api/messaging/conversations/alerts` before showing a preview. The API returns up to 25 conversations per page and the last five eligible unread messages in each. It checks account status, blocks, conversation mutes and archives, declined requests, hidden and removed messages and the recipient's preview setting. The app waits for every page before replacing or clearing notifications. New messages can ring while the app is open, except in the conversation on screen. An edit updates the notification silently. So does a change of the shared post, or of the mark of the shared quote, while the message is unread (`SharedSourceListener`). The same signal follows when the author of the shared post turns their profile private or removes the reader from their followers, since the words beside the post are then hidden with it. A read on another device removes just the messages covered by that read.

A request displays the sender and a generic invitation. Its first message stays private even when previews are enabled. The envelope counts each eligible unread conversation and each unread incoming request once. Viewing a request advances the private read position across devices without sending a receipt to the sender. Acceptance and message reactions appear in the [merged inbox](notifications.md#social-notices). Each message received while a conversation is muted advances `dm_member.alert_after_id` for the recipient. Unmuting keeps those messages unread and quiet. The migration also keeps the existing backlog of a muted conversation quiet.

The first refresh at sign-in skips existing unread history. The phone remembers message numbers per conversation so a dismissed notification stays dismissed until another message arrives. It keeps no preview text in these preferences. A push, a live update, a return to the foreground or a [catch-up](notifications.md#catch-up-in-the-app) can refresh the notifications. If the device is offline, changes appear after the next successful refresh. `MessageDeliveryWorker` acknowledges newly displayed alerts.

## Settings and reports

**Couper les notifications** (mute notifications) silences alerts for one conversation through the recipient's `dm_member.muted` setting. [Muting a member's social content](social.md#follows-and-suggestions) and reporting a member leave direct messages and their alerts unchanged. Blocking a member from the inbox, a conversation or their profile prevents messaging in both directions and removes the pair's follows and pending follow requests. The conversation disappears for the member who placed the block, whose envelope stops counting it at once, and stays [closed](#conversations-and-requests) for the other.

The messaging settings of a member live in `dm_settings` and the screen `feature/messages/settings`. **Qui peut vous écrire** (who can write to you) sets the audience. **Confirmations de lecture** (read receipts) says whether to send read receipts, and **Aperçu dans les notifications** (preview in notifications) whether the push shows a preview. The preview is also in **Settings > Notifications**, which borrows the same row (`messageNotificationScreen`), and the other two in the privacy settings (`messagePrivacyScreen`). Both screens say why these settings could not load or save, with a retry. When the profile failed to load too, the retry of the privacy settings brings both back. Read receipts work both ways: a member who stops sending them also stops seeing those of others.

A member may report a conversation or one of its messages (`POST /api/messaging/conversations/{id}/reports`, `POST .../messages/{messageId}/reports`), using the shared reason picker, even after the other member blocked them. Only the selected message goes to moderators. A conversation report shares no messages. [Security and privacy](../architecture/security.md#reports-and-moderation) explains who is an administrator and how the reports of the whole product are handled.
