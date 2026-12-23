# Direct messages

Members write to each other privately, from the envelope of the **Fil** tab (the feed). A conversation joins two members, carries text, GIFs and shared books, quotes and posts, and shows when the other member is typing and has read. This page explains who may write to whom, how a first message becomes a request and how the app delivers a message on a bad network without sending it twice. It then covers what a shared post or quote keeps, the reactions and mentions, the stream that keeps a conversation live, and the settings and reports. The `messaging` module of the API owns the conversations; the messages exist in the Android app only (`feature/messages`).

## Conversations and requests

A conversation is a row of `dm_conversation` with a row of `dm_member` for each of its members. Each member row keeps that member's view of the conversation: its state, whether they muted, pinned or archived it and the last message they received, read and saw. The schema knows two kinds of conversation, `DIRECT` and `GROUP`, but the API only opens direct ones, and a unique pair of members guarantees one direct conversation per pair. `POST /api/messaging/conversations` returns that conversation, opening it on first use, and `GET /api/messaging/conversations` lists the conversations of a member, pinned first. Its `filter` names one of four lists: `inbox`, `unread` for the conversations of the inbox with a message to read, muted ones included, `requests` and `archived`.

A message brings an archived conversation back to the inbox of its recipient, where it counts in the envelope and rings like any other. A conversation both muted and archived stays archived and silent. `MessagingAccessService.heardBy` states that rule once, for the counts of the envelope and for the alerts of the phone, so archiving a conversation with unread messages also withdraws its alert.

A member chooses who may write to them. The API checks that choice when opening an empty conversation and on every new message (`ConversationService.canWrite`). It locks both accounts in id order and reads accepted follows directly from `social_follow` by member id. A pending follow request grants no messaging rights.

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

An audience that closes also closes the conversations already open. The app reads the reach each time the conversation comes back on screen, and again until an answer comes when the network was missing. While it is `CLOSED`, a line says so in place of the field, and the messages offer neither reply nor edit. Each refresh of such a conversation reads the reach again, so the field comes back once the member takes messages again, such as after a message sent again got through. The reactions stay, as the API takes them from the two members of an accepted conversation. The profile of a member who is closed hides its **Message** button. The lists of members and the search always offer to write, since their rows do not carry the reach: the conversation then opens and gives the answer.

A first message to a member who does not follow the sender is a request. The conversation then waits on the recipient's side in the state `REQUEST`, under **Demandes** (requests), and the sender cannot add a second message until it is accepted (`PUT /api/messaging/conversations/{id}/accept`), since a request holds one message. The [community limits](../architecture/security.md#community-contributions) count the first message of each new request. Declining (`DELETE /api/messaging/conversations/{id}/request`) is silent: the sender is not told, and the conversation stays declined on the recipient's side until the recipient opens it again themselves, which brings it back as a request. Deleting a conversation hides all its messages for the member who deleted it only; a pending request cannot be deleted, only declined. Its message cannot be deleted for oneself either, since the request would leave the list while the sender still waits for an answer: the API refuses both with `REQUEST_DECLINE_REQUIRED`.

A request sent with a card and a text carries the card, from the conversation as from the **Envoyer** (send) sheet. The text stays in the field of the conversation, and from the sheet it joins the draft of each person who only takes a request, on a new line when that conversation already has one. The sheet and the conversation both say so. The field is hidden while the request waits, and shows the text again once the recipient accepts: the member sends it, nothing sends it by itself. The same holds for what the member writes while the card still waits for the network. In a conversation reopened offline the phone does not know yet that the message is a request, so a text can leave after the card: the server refuses it with `REQUEST_NOT_ACCEPTED`, and the app puts it back in the field. When the server refuses the card, the card and the text both stay on the phone: under **Non envoyé** and in the field from the conversation, back in the sheet when it is still open.

A conversation becomes `closed` for a member when the other one closes their account or blocks them. The reader keeps the history they could already see, including replies and reactions. Existing moderation reports stay on file. The reader's own blocks, hidden messages, declined requests and mute and archive choices still apply. They can mark the conversation read, hide it, report it or report a message. They can report or decline a pending request, but cannot accept it, send a new message, edit a message or add a reaction. After an account closure they can still delete their own messages for everyone. After a block they cannot, since the member who placed it may lift it to report them. A retry of an already stored message with the same `clientId` and content still returns it. After an account closure the conversation shows `member.deleted` and has no profile link. Once the app learns of the closure, its outbox stops sending pending messages to that person.

A block takes the conversation away from the member who placed it only. The blocked member keeps it so that they can report what they received, and the other member is told nothing: no receipt, event or push follows from what the blocked member does there. The API leaves out the picture of the member who placed the block (`member.avatarUrl` is null), since they may change it later. The messages received before the block still count as unread but raise no alert. Lifting the block opens the conversation again for both.

## Delivery and the outbox

A message is a row of `dm_message`, of kind `TEXT`, `GIF`, `NOVEL`, `CHAPTER`, `QUOTE` or `POST`, with up to 2,000 characters of text and an optional reply to an earlier message. The app keeps a longer draft whole, shows how many characters it is over, and sends it only once shortened. The client gives each message an id of its own, its `clientId`, and the API keeps it with a fingerprint of the content (`DirectMessageService`). A retry of the same message returns the message already stored instead of a second one; the same id with another content answers `409`, and an id whose message its sender deleted answers `410`. `MessageWriterService` stores the message, records its mentions and publishes two events: a `MessagingEvent` for the stream of each member and a `DirectPushEvent` for the push of the recipient.

`MessageOutboxRepository` (`core/data/messageoutbox`) holds what the member writes until the server has it: for each conversation, the draft of the field, the draft an edit set aside and the messages on their way. It works in the scope of the application and keeps everything on the device, in a file per account beside the other drafts, so that neither leaving a conversation nor the end of the process loses anything. A draft that carries both an attachment and text leaves as two messages, the card then the text, each with its own `clientId`, except in a [request](#conversations-and-requests), which takes the card alone.

The messages of a conversation leave one after the other, in the order they were written, and the conversations do not wait for each other. A failure for now, such as a missing network or a server that is down, holds the message and those behind it. They leave again under the same ids when the app opens or finds the network again, from any screen, and otherwise after a pause that grows from five seconds to five minutes, which each conversation counts on its own. When the server asks for a wait (`Retry-After`), the app tries nothing again by itself before it is over, not even when it opens or when the job below runs. The API turns each id into at most one message, so a message whose answer was lost is sent again without arriving twice. When an update of the app no longer reads the card, the reply or the mentions of what was kept, a draft keeps its text and a message stops under **Non envoyé** (not sent) with its own, and the others are not touched. The outbox belongs to the account that wrote it: a sign-out stops the messages, and they leave at the next sign-in of that account.

The messages also leave while the app is closed. Whatever waits asks WorkManager for one job per account (`MessageWork`, `core/data/messagework`), which Android starts once the phone has a network. `MessageWorker` hands the account to the same outbox, waits for the answers and comes back later while something still waits. It sends nothing when another account is signed in, and the job goes with the data of its account. An app the member force-stops in the settings of Android sends nothing until it is opened again, since Android then runs none of its jobs.

A refusal of the server concerns one message: it stays under **Non envoyé** and the next ones leave. Only a text refused behind a [request](#conversations-and-requests) goes back to the field instead. Holding it, or its actions under TalkBack, offers to send it again, to take it back into an empty field, to copy it or to delete it from the phone, which can be undone for a few seconds. A message under **En attente** (waiting) offers the same without the retry, since it leaves on its own; taken back or deleted, it no longer leaves. Once a message is on its way it offers nothing until the server has it, then the actions of a stored message. The list of conversations says **Non envoyé** in place of the last message while a conversation keeps a refused one, and says nothing of one that waits. A `RECIPIENT_REFUSES_MESSAGES` closes the field. A conversation that closes keeps its unsent messages to copy or delete.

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

The sender may change the text of a message within 15 minutes of sending it, and its mentions follow the new text. Deleting a message for everyone (`DELETE .../messages/{messageId}/everyone`) empties its content, its mentions and its reactions, and leaves a trace that a message was removed. Deleting it for oneself only hides it from that member, in `dm_hidden`.

The app keeps the first page of the inbox and the latest thirty messages of the twenty conversations opened most recently in `MessagingCacheStore` (`core/data/messagecache`), a folder per account, so that the messages show at once and offline.

When a list of the inbox or the search of a new message cannot load, the reason and **Réessayer** (retry) take the place of the rows only: the folders and the search field stay, so the member can still go to a list the phone kept. A search that fails shows none of the rows of the previous one, and leaving a search shows at once the inbox the phone kept, until the server answers. The search of a new message and that of the sheet that sends a book or a post read on page after page, and keep the people already found while the member goes on typing. A conversation that could not refresh keeps its messages under a banner that offers the same retry. Archiving, muting, pinning, accepting or blocking from the inbox changes nothing when the server refuses it or cannot be reached, and a notice says why, on the folder the member is looking at by then (`MessageSessionViewModel`). A block refused inside a conversation closes its sheet for that notice to show. A conversation that rises to the top of the list shows at once when the member is at the top, and leaves the rows in place further down (`StayAtTopEffect`). A reaction shows at once. When it could not be sent, a notice says so and the message goes back to the last reaction the server accepted, even after several quick changes.

## Shared posts and quotes

A member can send a novel, a chapter, a quote or a post into a conversation, from the share button of each (`feature/messages/sendto`). The sheet puts the card, then the note, in the outbox of each conversation, behind what already waits there. Without a network it closes and says that the message leaves when the network is back, and it offers the conversations the phone kept; a person with no conversation yet needs the network to open one. A refusal stays in the sheet, which offers to send again what did not go. When the sheet closed before the answer, a notice says whom the item did not reach, and the message stays in the conversation under **Non envoyé**. A novel, a chapter or a quote travels as a snapshot. The message copies the title, the chapter number, the cover, the quoted text and the paragraph it shows, so that it still reads the same after the original changes. The message query checks the recipient's [reading progress](reading.md#the-spoiler-gate) for each shared chapter or quote.

`QuoteService.forSharing` reads the anchor and text together from a quote owned by the sender. The lookup and the message write share a transaction. Retrying a delivered message with the same key and content returns the stored message even after the quote is deleted.

A quote follows the sender's spoiler mark while it exists. When the sender deletes it, each message retains the last mark with its excerpt. If the source disappeared before the mark could be recorded, the recipient sees a spoiler veil and can tap to reveal the excerpt. The app offers Copy only while the words are visible. A reveal in the conversation leaves the cached page in its original state, and lasts while the conversation is open: a page read again asks for the words of what was revealed.

When a sender closes their account, a quote in a message that has not been withdrawn keeps its anchor and spoiler flag. The server removes the private card design and photo unless a feed post also uses that quote. Sharing a quote in a conversation gives no access to the sender's private collection.

A shared post, kind `POST`, keeps nothing but the id of the post. The post is read live with the rights of the reader of the conversation: a deleted post, or one the reader may no longer see, shows as unavailable, and a post the gate closes shows veiled. A post is not frozen as a book is, because its author may delete or hide it, and a message must not keep showing what its author withdrew. When the post carries a quote and no word of its author, the excerpt is that quote and `quoted` says so: the server keeps it between guillemets for the app 1.11.0, and a later one puts the quote marks of its language in their place.

## Reactions and mentions

A member may put one emoji on a message, a row of `dm_reaction` per member and message: `PUT .../messages/{messageId}/reaction` puts or replaces it and `DELETE` removes it. The emoji goes through the same `EmojiValidator` as the reactions of the discussions, described in [Comments, reviews and quotes](community.md#votes-mentions-and-gifs).

A message may mention members, five at most, and the API stores the mentions in `dm_mention` for the bubbles to draw. The app reads the name being typed at the caret, as under a chapter, and says so when a sixth member stays plain text. A mention that cannot be made, of a member who blocked the sender, closed their account or is not written in the text, is left out: the message goes with the same words as plain text, so nothing tells the sender of a block. Each mention keeps the name the text has (`handle`) beside the current pseudo of the member. A member who changes their pseudo stays mentioned in the messages already sent, and an edit of the text keeps the mentions whose name is still there.

## The messaging stream

While the app runs, it holds one stream, `GET /api/messaging/stream?device=<id>`, shared by every screen (`core/data/messages/MessagingLiveRepository`). The stream sends events named `messaging` that say what changed in which conversation, never the content, which the app reads again through the usual endpoints. The following table gives the kinds of event:

| Kind | Sent when |
|---|---|
| `MESSAGE` | A message arrives in a conversation |
| `UPDATED` | A message is edited, removed for everyone or hidden by the member, or its reactions change |
| `RECEIPT` | The other member received or read the conversation |
| `CONVERSATION` | The conversation itself changes: accepted, declined, muted, pinned, archived or deleted |
| `TYPING` | The other member is typing; the indicator expires after five seconds |
| `REFRESH` | The member can no longer see the conversation and should reload it |

The server sends events only after commit. Reconnecting with the same device id replaces the previous stream. The same connection carries bell changes and chapter subscriptions. All stream routes share a per-member limit of ten connections by default on each API instance. After account closure the server closes the former member's messaging streams and sends a `CONVERSATION` event to connected partners who can still see the conversation. [The API and its modules](../architecture/api.md#streams-of-server-sent-events) describes the scope of stream delivery.

Several messages sent in a row reach the app as one change: `MessagingLiveRepository.bursts` gathers the events less than 200 ms apart, all but `TYPING`. The open conversation then reads its newest page only and keeps the older ones on screen, however far up the member went (`ConversationHistory`). It reads them all again when a change concerns an older message, when more came in than a page holds, after a reconnection and after a reading that failed. A message, an edit or a reaction of the member themself is read the same way. The inbox is read once, and one receipt goes out for each conversation.

After a message commits, `DirectMessagePushListener` asks `MessagingPushService` whether it still warrants a high priority push. Each new message travels without a collapse key. For edits, removals, reads, changes in visibility and blocks, the API groups changes for each affected member over two seconds and sends a silent `direct-messages` signal without message content.

The phone checks `GET /api/messaging/conversations/alerts` before showing a preview. The API returns up to 25 conversations per page and the last five eligible unread messages in each. It checks account status, blocks, conversation mutes and archives, declined requests, hidden and removed messages and the recipient's preview setting. The app waits for every page before replacing or clearing notifications. New messages can ring while the app is open, except in the conversation on screen. An edit updates the notification silently. A read on another device removes just the messages covered by that read.

A request displays the sender and a generic invitation. Its first message stays private even when previews are enabled. The envelope counts each eligible unread conversation and each unread incoming request once. Viewing a request advances the private read position across devices without sending a receipt to the sender. Acceptance and message reactions appear in the [merged inbox](notifications.md#social-notices). Each message received while a conversation is muted advances `dm_member.alert_after_id` for the recipient. Unmuting keeps those messages unread and quiet. The migration also keeps the existing backlog of a muted conversation quiet.

The first refresh at sign-in skips existing unread history. The phone remembers message numbers per conversation so a dismissed notification stays dismissed until another message arrives. It keeps no preview text in these preferences. A push, a live update, a return to the foreground or a [catch-up](notifications.md#catch-up-in-the-app) can refresh the notifications. If the device is offline, changes appear after the next successful refresh. `MessageDeliveryWorker` acknowledges newly displayed alerts.

## Settings and reports

**Couper les notifications** (mute notifications) silences alerts for one conversation through the recipient's `dm_member.muted` setting. [Muting a member's social content](social.md#follows-and-suggestions) and reporting a member leave direct messages and their alerts unchanged. Blocking a member from the inbox, a conversation or their profile prevents messaging in both directions and removes the pair's follows and pending follow requests. The conversation disappears for the member who placed the block, whose envelope stops counting it at once, and stays [closed](#conversations-and-requests) for the other.

The messaging settings of a member live in `dm_settings` and the screen `feature/messages/settings`. **Qui peut vous écrire** (who can write to you) sets the audience. **Confirmations de lecture** (read receipts) says whether to send read receipts, and **Aperçu dans les notifications** (preview in notifications) whether the push shows a preview. The preview is also in **Settings > Notifications**, which borrows the same row (`messageNotificationScreen`), and the other two in the privacy settings (`messagePrivacyScreen`). Both screens say why these settings could not load or save, with a retry. When the profile failed to load too, the retry of the privacy settings brings both back. Read receipts work both ways: a member who stops sending them also stops seeing those of others.

A member may report a conversation or one of its messages (`POST /api/messaging/conversations/{id}/reports`, `POST .../messages/{messageId}/reports`), using the shared reason picker, even after the other member blocked them. Only the selected message goes to moderators. A conversation report shares no messages. [Security and privacy](../architecture/security.md#reports-and-moderation) explains who is an administrator and how the reports of the whole product are handled.
