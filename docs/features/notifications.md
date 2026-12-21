# Notifications

A member hears about what concerns them in three ways: a line in the bell of the app, a push on their phone and a badge that counts what they have not read. This page explains what writes a line in the bell and how lines are grouped, then the social notices that share the bell. It follows a line to a push and to a live badge, and ends with how the app catches up on a missed push and the preferences that silence each kind. The `notification` module of the API owns all of it, and the app gathers its side in `app/notify`. The pushes of direct messages take the same road from the `messaging` module, as [Direct messages](messaging.md#the-messaging-stream) explains.

## The bell

The bell is the table `notification`, and each line has one of three types, `NotificationType`. A `COMMENT_REPLY` tells a member that someone answered their comment, and a `MENTION` that someone named them. A `REACTION` tells that someone put an emoji or a vote for on their message. Nobody is told of their own gesture. When a message both answers and mentions someone, that person gets one line, the reply.

The lines are written by `NotificationListener`, inside the transaction of the fact they report: a comment and its notification are committed together or not at all. Each line takes a number from the sequence `notification_seq`, its `seq`, and before writing, the listener takes a lock on the bell of its recipient (`lockBellOf`, an advisory lock held until the commit). That lock makes the lines of one bell commit in the order of their numbers. A client that asks for what follows the last number it knows, with `GET /api/notifications?after=<seq>`, therefore never skips a line that a slower transaction committed later. When a fact concerns several members, their bells are locked in the order of their ids, so that two transactions never wait on each other.

Some lines grow instead of multiplying. A reaction on a message whose reaction line is still unread joins that line. The line counts one more reaction (`event_count`), names the latest member who reacted and takes a fresh number to rise to the top. Once the member has read the line, the next reaction opens another. New chapters work the same way at the scale of a run of the ingestion or of a sheet report: one line per member and novel, counting the chapters of the run or the report and opening the first of them.

A line keeps a frozen excerpt of the message it is about, so that it still reads after the message changes. The bell shows that excerpt only when the reader may see it. A reaction always shows it, since it quotes the reader's own message; another line shows it when the message is not marked as a spoiler and passes the spoiler gate of [Reading](reading.md#the-spoiler-gate).

The server announces no new chapter: a sheet report rings nobody, since one member's report adds a chapter for every reader of its edition. `2026-12-16_26_local_first.sql` deleted the `NEW_CHAPTER` lines the former ingestion wrote, and the type of `notification` no longer allows them. The app learns of new chapters through the chapter lists of the editions it follows, as [Sync](sync.md#chapter-lists) explains.

`GET /api/notifications` pages the bell, the newest first, or the oldest first after a given number. An empty bell starts at zero. An explicit `after=0&unreadOnly=true` returns the oldest unread entries first so the first page cannot skip earlier entries. Omitting the cursor or asking for `after=0&unreadOnly=false` keeps the newest entry first for clients establishing their starting point. The other endpoints count the unread lines and mark them read one at a time, by chapter, by comment or all at once. Marking a line read publishes a `NotificationReadEvent`, which the push and the stream use after the commit to clear the line elsewhere.

## Social notices

Each source applies the same newest-first cursor and unread filter before the merge. Fetching one page plus one extra row from each source bounds the merge and preserves the next cursor. The merged inbox at `GET /api/social/notifications` orders comment alerts and `social_notice` rows by the same sequence. A social row points to the follow, post, reply, conversation or message that caused it. The API checks visibility again when listing, delivering and opening a row. A post like belongs to one unread group. Removing a like updates its group. Withdrawing the last like or a direct message reaction deletes the notice and triggers a silent refresh after commit. Adding the reaction again creates a fresh notice. Repeating an identical write has no effect. A new reply has its own row. An actor never receives a notice for their own action.

For a new follow or follow request, `social_follow_alert` reserves a 24-hour window for the sender, recipient and action. Removing the relationship preserves that window. Repeating the request still leaves it actionable in the list of requests. Acceptance has its own notice. The window does not apply to comments, mentions, messages or reactions.

The opaque keys `bell-<id>` and `social-<id>` keep the two sources distinct. The single-row read and unread routes, the group read route and read-all update the server. An unread reminder appears in the badge and filter but is excluded from delivery and from open reaction groups. Visiting a post, profile, conversation or comment directly can clear its related receipts. The app resolves the same current row for taps from Android and the inbox. Missing content gives a short unavailable notice and consumes the receipt. A temporary lookup failure leaves the row unread.

## Push notifications

The app registers the FCM token, global permission and enabled channels at sign-in and checks them again when it returns from Android settings. A token belongs to one account. The API keeps up to ten devices per member and removes devices unseen for 60 days.

| Android channel | Event | FCM priority |
|---|---|---|
| `direct_messages` | Direct message | High |
| `dm_request` | Message request without a text preview | High |
| `dm_accepted` | Message request accepted | Normal |
| `dm_reaction` | Reaction to a message | Normal |
| `social` | Chapter or passage reply | High |
| `mention` | Comment mention | High |
| `reactions` | Grouped comment reactions | Normal |
| `post_reply` | Reply to a post | High |
| `post_like` | Grouped likes on a post | Normal |
| `new_follower` | New follower | Normal |
| `follow_request` | Follow request | Normal |
| `follow_request_accepted` | Follow request accepted | Normal |

`PushRequest.visible` gives each independent event its own delivery. Only grouped reactions and likes use the id of their group as a collapse key. Silent read, message and reading synchronization can coalesce. Android groups the individual alerts itself. Posting a second notification as a summary for every channel can evict recent alerts on phones with a per-app limit. The Android public version contains the application name and one generic label. Direct messages and message requests use the message label. Every other event uses the notification label.

One dispatcher selects devices, applies the delivery policy and checks eligibility again on retries for comments, social events and direct messages. It runs after commit on a bounded executor. At most 1,000 delayed retries wait for the scheduler. A transport failure, HTTP 408 or a server error schedules up to three retries with increasing delays. Rate limiting starts at one minute. Each visible retry checks the device and current content again. Pending retries live in memory. Restarting the process or exhausting the queue leaves the durable inbox and message history available for recovery.

`SyncPushListener` tells a member's phones that their reading changed on another device: after the commit of a batch of [the sync](sync.md) that changed rows, the other phones receive a silent push, with `sync` set to `reading` and the key `reading-sync`, that starts a pull. A member who reads sends a batch every few seconds, so the phones hear at most once every 30 seconds, the batches in between told together at its end; a batch one phone alone sent does not ring that phone, which the registration names by its `syncDeviceId`. The throttle is held in the memory of the one instance of the API. Like the read push, it reaches a phone whose channels are off.

`FcmPushAdapter` talks to the HTTP v1 API of Firebase Cloud Messaging. It forgets a token only when Firebase answers that the token is no longer registered or invalid, never on a transient failure. Without Firebase credentials the API uses `NoopPushAdapter` and sends nothing, which [Configuration](../operations/configuration.md#environment-variables) explains.

## Live badges

The browser stream `GET /api/notifications/stream` publishes the latest sequence and unread count of the merged inbox after commit. The app receives the same events on its messaging connection and catches up on reconnect. It also refreshes the count on return to the foreground. The envelope counts conversations separately, including unread incoming requests. See [Direct messages](messaging.md#the-messaging-stream).

## Catch-up in the app

An FCM message wakes the ordered inbox reader. On a fresh sign-in the app requests the current sequence before registering the device to avoid replaying history. If a hint arrives without a saved starting point, the app recovers eligible unread entries from zero. The first hint may arrive out of order. From then on, `GET /api/social/notifications/alerts` returns deliverable rows after the saved cursor, oldest first. A later hint cannot advance that cursor past another row. Each posted notification uses its stable key and `GET /api/social/notifications/active` reconciles visible keys with the server. Direct messages use a per-conversation snapshot so previews reflect edits, removals and privacy settings.

A local receipt requests a separate check of posted notifications. A delivery worker already performs that check, so its badge refresh does not schedule another one. WorkManager runs the check on delivery, when Firebase discards pending messages and when the app returns to the foreground. Devices without Google Play services also poll every 30 minutes. Signing out or changing accounts clears account-specific alerts, including library updates and downloads. The saved queue, downloaded files and application update notifications remain independent.

## Preferences

The notification settings screen opens the system settings for each channel. Each channel controls only its own event. For example, disabling replies leaves mentions enabled. Earlier app versions share one channel for both. Silent synchronization continues even with all visible alerts disabled. The preview preference in [Direct messages](messaging.md#settings-and-reports) applies to accepted conversations. New chapters use the separate [library update channels](library.md#updating-the-library-on-the-phone).
