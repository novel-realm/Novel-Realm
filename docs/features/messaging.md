# Direct messages

Members write to each other privately, from the envelope of the **Fil** tab (the feed). A conversation joins two members, carries text, GIFs and shared books, quotes and posts, and shows when the other member is typing and has read. This page explains who may write to whom, how a first message becomes a request and how the app delivers a message on a bad network without sending it twice. It then covers what a shared post or quote keeps, the reactions and mentions, the stream that keeps a conversation live, and the settings and reports. The `messaging` module of the API owns the conversations; the messages exist in the Android app only (`feature/messages`).

## Conversations and requests

A conversation is a row of `dm_conversation` with a row of `dm_member` for each of its members. Each member row keeps that member's view of the conversation: its state, whether they muted, pinned or archived it and the last message they received, read and saw. The schema knows two kinds of conversation, `DIRECT` and `GROUP`, but the API only opens direct ones, and a unique pair of members guarantees one direct conversation per pair. `POST /api/messaging/conversations` returns that conversation, opening it on first use, and `GET /api/messaging/conversations` lists the conversations of a member, pinned first.

A member chooses who may write to them. The API checks that choice when opening an empty conversation and on every new message (`ConversationService.canWrite`). It locks both accounts in id order and reads accepted follows directly from `social_follow` by member id. A pending follow request grants no messaging rights.

| Audience | Label in the app | Who may write |
|---|---|---|
| `EVERYONE` | **Tout le monde** | Any member |
| `FOLLOWING` | **Personnes que vous suivez** | The members the recipient follows |
| `FOLLOWERS` | none | The followers of the recipient who may read their profile |
| `NOBODY` | **Personne** | No one |

A member who never chose an audience gets `EVERYONE` with a public profile and `FOLLOWERS` with a private one, so that a private profile is not open to strangers by default. The app offers the three labelled audiences; `FOLLOWERS` remains the default of a private profile. The blocks between two members apply above all of this, as [Security and privacy](../architecture/security.md#privacy-and-blocking) explains.

A first message to a member who does not follow the sender is a request. The conversation then waits on the recipient's side in the state `REQUEST`, under **Demandes** (requests), and the sender cannot add a second message until it is accepted (`PUT /api/messaging/conversations/{id}/accept`), since a request holds one message. The [community limits](../architecture/security.md#community-contributions) count the first message of each new request. Declining (`DELETE /api/messaging/conversations/{id}/request`) is silent: the sender is not told, and the conversation stays declined on the recipient's side until the recipient opens it again themselves, which brings it back as a request. Deleting a conversation hides all its messages for the member who deleted it only; a pending request cannot be deleted, only declined.

A conversation becomes `closed` for a member when the other one closes their account or blocks them. The reader keeps the history they could already see, including replies and reactions. Existing moderation reports stay on file. The reader's own blocks, hidden messages, declined requests and mute and archive choices still apply. They can mark the conversation read, hide it, report it or report a message. They can report or decline a pending request, but cannot accept it, send a new message, edit a message or add a reaction. After an account closure they can still delete their own messages for everyone. After a block they cannot, since the member who placed it may lift it to report them. A retry of an already stored message with the same `clientId` and content still returns it. After an account closure the conversation shows `member.deleted` and has no profile link. Once the app learns of the closure, its outbox stops sending pending messages to that person.

A block takes the conversation away from the member who placed it only. The blocked member keeps it so that they can report what they received, and the other member is told nothing: no receipt, event or push follows from what the blocked member does there. The API leaves out the picture of the member who placed the block (`member.avatarUrl` is null), since they may change it later. The messages received before the block still count as unread but raise no alert. Lifting the block opens the conversation again for both.

## Delivery and the outbox

A message is a row of `dm_message`, of kind `TEXT`, `GIF`, `NOVEL`, `CHAPTER`, `QUOTE` or `POST`, with up to 2,000 characters of text and an optional reply to an earlier message. The client gives each message an id of its own, its `clientId`, and the API keeps it with a fingerprint of the content (`DirectMessageService`). A retry of the same message returns the message already stored instead of a second one; the same id with another content answers `409`, and an id whose message its sender deleted answers `410`. `MessageWriterService` stores the message, records its mentions and publishes two events: a `MessagingEvent` for the stream of each member and a `DirectPushEvent` for the push of the recipient.

The app holds what the member is writing in `ConversationOutbox` (`feature/messages/draft`), kept in the saved state of its screen so that a draft and the messages waiting survive the death of the process. Sending splits a long draft into parts of at most 2,000 characters, each a pending message with its own `clientId`, and posts them one after the other. A message that failed for want of a network waits with its id. When the network returns, the outbox sends the waiting messages again, the oldest first, under the same ids, which the API turns into at most one message each. A `403` marks the conversation as refused. When a page of messages loads, the outbox drops the pending messages whose id it finds there, so that a message delivered but never acknowledged does not show twice.

The following diagram shows a message from the composer to the other member:

```mermaid
sequenceDiagram
  accTitle: Delivery of a direct message
  accDescr: The outbox posts the message with its clientId. The API stores it in dm_message, then, once committed, the messaging stream tells the other member's app and the receiving phone checks current unread messages before displaying a notification.
  actor Sender
  participant Outbox as ConversationOutbox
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

The sender may change the text of a message within 15 minutes of sending it, which also replaces its mentions. Deleting a message for everyone (`DELETE .../messages/{messageId}/everyone`) empties its content, its mentions and its reactions, and leaves a trace that a message was removed. Deleting it for oneself only hides it from that member, in `dm_hidden`.

The app keeps the first page of the inbox and the latest thirty messages of the twenty conversations opened most recently in `MessagingCacheStore` (`core/data/messagecache`), a folder per account, so that the messages show at once and offline.

## Shared posts and quotes

A member can send a novel, a chapter, a quote or a post into a conversation, from the share button of each (`feature/messages/sendto`). A novel, a chapter or a quote travels as a snapshot. The message copies the title, the chapter number, the cover, the quoted text and the paragraph it shows, so that it still reads the same after the original changes. The message query checks the recipient's [reading progress](reading.md#the-spoiler-gate) for each shared chapter or quote.

`QuoteService.forSharing` reads the anchor and text together from a quote owned by the sender. The lookup and the message write share a transaction. Retrying a delivered message with the same key and content returns the stored message even after the quote is deleted.

A quote follows the sender's spoiler mark while it exists. When the sender deletes it, each message retains the last mark with its excerpt. If the source disappeared before the mark could be recorded, the recipient sees a spoiler veil and can tap to reveal the excerpt. The app offers Copy only while the words are visible. A reveal in the conversation leaves the cached page in its original state.

When a sender closes their account, a quote in a message that has not been withdrawn keeps its anchor and spoiler flag. The server removes the private card design and photo unless a feed post also uses that quote. Sharing a quote in a conversation gives no access to the sender's private collection.

A shared post, kind `POST`, keeps nothing but the id of the post. The post is read live with the rights of the reader of the conversation: a deleted post, or one the reader may no longer see, shows as unavailable, and a post the gate closes shows veiled. A post is not frozen as a book is, because its author may delete or hide it, and a message must not keep showing what its author withdrew.

## Reactions and mentions

A member may put one emoji on a message, a row of `dm_reaction` per member and message: `PUT .../messages/{messageId}/reaction` puts or replaces it and `DELETE` removes it. The emoji goes through the same `EmojiValidator` as the reactions of the discussions, described in [Comments, reviews and quotes](community.md#votes-mentions-and-gifs). A message may mention members who may see it; the API refuses a mention of a member the sender may not see, and stores the mentions in `dm_mention` for the bubbles to draw.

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

After a message commits, `DirectMessagePushListener` asks `MessagingPushService` whether it still warrants a high priority push. Each new message travels without a collapse key. For edits, removals, reads, changes in visibility and blocks, the API groups changes for each affected member over two seconds and sends a silent `direct-messages` signal without message content.

The phone checks `GET /api/messaging/conversations/alerts` before showing a preview. The API returns up to 25 conversations per page and the last five eligible unread messages in each. It checks account status, blocks, conversation mutes, declined requests, hidden and removed messages and the recipient's preview setting. The app waits for every page before replacing or clearing notifications. New messages can ring while the app is open, except in the conversation on screen. An edit updates the notification silently. A read on another device removes just the messages covered by that read.

A request displays the sender and a generic invitation. Its first message stays private even when previews are enabled. The envelope counts each eligible unread conversation and each unread incoming request once. Viewing a request advances the private read position across devices without sending a receipt to the sender. Acceptance and message reactions appear in the [merged inbox](notifications.md#social-notices). Each message received while a conversation is muted advances `dm_member.alert_after_id` for the recipient. Unmuting keeps those messages unread and quiet. The migration also keeps the existing backlog of a muted conversation quiet.

The first refresh at sign-in skips existing unread history. The phone remembers message numbers per conversation so a dismissed notification stays dismissed until another message arrives. It keeps no preview text in these preferences. A push, a live update, a return to the foreground or a [catch-up](notifications.md#catch-up-in-the-app) can refresh the notifications. If the device is offline, changes appear after the next successful refresh. `MessageDeliveryWorker` acknowledges newly displayed alerts.

## Settings and reports

**Couper les notifications** (mute notifications) silences alerts for one conversation through the recipient's `dm_member.muted` setting. [Muting a member's social content](social.md#follows-and-suggestions) and reporting a member leave direct messages and their alerts unchanged. Blocking a member from the inbox, a conversation or their profile prevents messaging in both directions and removes the pair's follows and pending follow requests. The conversation disappears for the member who placed the block and stays [closed](#conversations-and-requests) for the other.

The messaging settings of a member live in `dm_settings` and the screen `feature/messages/settings`. **Qui peut vous écrire** (who can write to you) sets the audience. **Confirmations de lecture** (read receipts) says whether to send read receipts, and **Aperçu dans les notifications** (preview in notifications) whether the push shows a preview. Read receipts work both ways: a member who stops sending them also stops seeing those of others.

A member may report a conversation or one of its messages (`POST /api/messaging/conversations/{id}/reports`, `POST .../messages/{messageId}/reports`), using the shared reason picker, even after the other member blocked them. Only the selected message goes to moderators. A conversation report shares no messages. [Security and privacy](../architecture/security.md#reports-and-moderation) explains who is an administrator and how the reports of the whole product are handled.
