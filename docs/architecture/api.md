# The API and its modules

This guide explains how the API in `apps/api` is organised. It is a modular monolith of business modules and technical libraries, whose modules depend on each other along declared lines and tell each other of their facts through events. The guide then covers the streams of server-sent events, HTTP caching, the scheduled jobs and the tests that hold the structure. For each convention it names the Weaver check, the reviewer rule or the gate test that holds it; the conventions themselves live in `.weaver/project/checks.json`, `.weaver/llm/rules.json` and the gate tests. [The API contract](contract.md) covers the OpenAPI description, [The data model](data.md) the schema and [apps/api/README.md](../../apps/api/README.md) the commands.

## Modules and libraries

The API is one Spring Boot application, built into one jar and backed by one database, and split into modules that [Spring Modulith](https://docs.spring.io/spring-modulith/reference/) verifies. Under `apps/api/src/main/java/com/novelrealm/`, the root holds `ApiApplication.java` and two packages: `module/`, with one package per business capability, and `platform/`, with the technical libraries the modules share. The record [Build the API as a modular monolith](../decisions/0001-build-the-api-as-a-modular-monolith.md) explains why the API took this shape rather than layered packages or separate services.

A package is a module, or a library, when its `package-info.java` carries `@ApplicationModule`, since the application sets `spring.modulith.detection-strategy: explicitly-annotated`. The annotation lists in `allowedDependencies` the modules, named interfaces and libraries the package uses. The same file carries jSpecify `@NullMarked`, so that nothing in the package is nullable unless it says so. The check `api-packages` (rule `api-modules-and-libraries`), `ModularityGateTest` and the reviewer rules `backend-modules-and-libraries` and `backend-null-marked` hold this layout.

The following table lists the thirteen business modules and what each owns, as their sub-packages show it:

| Module | What it owns |
|---|---|
| `account` | Accounts, registration and sign-in with a password, the profile and its images, the sign-in limits, the admin allow-list and the directory through which other modules read members. |
| `activity` | The "my comments" page: everything a member wrote under chapters and on passages, in one list. |
| `catalog` | The works, the editions that publish them and their chapters, which members' sheet reports alone add and nothing deletes, the chapter lists the app reads by edition, the locators that say where a work and a chapter stand at their source, the merge of two works and the server copy of the index of the extensions. [Sheet reports](../features/sheets.md) describes the sheets and the index, [Sync](../features/sync.md) the chapter lists and the locators. |
| `discussion` | Chapter threads and their live stream, the GIF search proxy and favourite GIFs. Chapter, passage and post comments share text and GIF validation through `discussion.message.CommentContentRequest`, as well as mentions, suggestions, reactions and votes. |
| `insight` | The figures of the admin space: reading, novels, sources, members, retention, discussions and versions of the app, counted in SQL from the tables of the other modules. It writes nothing. [Administration](../features/administration.md) says what each figure means. |
| `messaging` | Direct conversations, requests and their settings, sending and history, reactions and mentions, sharing a novel, a chapter, a quote or a post, reports, the stream of the messages and the push it hands over. |
| `moderation` | The cases the reports of members open, the decisions of the administrators, the log that undoes them, the mail that tells the author and the message that tells the team of new reports. It changes a message or an account through the module that owns it. |
| `notification` | The bell and its read state, post, follow and message notices, the push devices and the push through FCM, and the stream of the bell. |
| `passage` | Passage comments, reactions and quotes anchored on chapter blocks. `anchor.QuoteAnchorService` resolves a private quote or the print of an authorised post or message. `annotation.OwnedQuoteService` checks the owner and locks writers. `quote.QuoteChangeService` handles marks and deletion. `quotecard.print` keeps shared prints and the current card. `CurrentCardService` records each keyed save in `creation_receipt` so retrying a lost response cannot replace a later save from another phone. `quotecard.style` manages personal styles and `quotecard.android115` handles schema 2 designs. |
| `release` | The release the server runs and the address of its APK, which the update prompt of the app reads. |
| `review` | Reviews and ratings of novels. |
| `social` | The feed and its posts, replies and reactions, the composer, follows and suggestions, public profiles with their stats and comments, media and their purge, privacy, blocks and reports. |
| `sync` | The exchange through which the phone keeps a member's library, history, categories and preferences on the server and on their other devices, and the images of their custom covers. [Sync](../features/sync.md) describes it. |

The following table lists the five libraries:

| Library | What it provides |
|---|---|
| `platform.web` | The error bodies and the generic exception handler, the page envelopes `PageResponse` and `CursorPageResponse`, CORS, the check of the text of every request and the configuration of the OpenAPI description. |
| `platform.security` | The security filter chain, the JWT and its cookie, password hashing and `SessionValidityPort`, through which `account.user` says from when the tokens of a subject are accepted. It writes the body of the `401` of a deleted account's token with the error bodies of `platform.web`. |
| `platform.storage` | The uploaded images on disk: their format read from their bytes, their re-encoding, their public path under `/uploads/` and their cleanup when a transaction ends. |
| `platform.mail` | Sending mail. |
| `platform.stream` | The streams of server-sent events open on the instance, grouped by topic, with their heartbeat and the threads that write to them. |

The modules use the libraries and a library imports no module, so the business decisions that look technical sit in their module: who is an administrator in `account.admin`, how many sign-in attempts pass in `account.throttle`. The rule `api-libraries-never-import-modules` of the check `api-packages`, the test `aPlatformLibraryNeverDependsOnAModule` of `ArchitectureGateTest` and the reviewer rule `backend-modules-and-libraries` hold that direction.

## Dependencies between modules

The following graph shows the dependencies that the modules and libraries declare in their `allowedDependencies`:

<!-- module-graph:start -->
```mermaid
flowchart LR
  accTitle: Dependencies between the modules of the API
  accDescr: Each arrow goes from a module to a module or library it declares in allowedDependencies, labelled with the named interfaces it reaches; arrows to platform.web are left out.
  subgraph modules["module"]
    module_account["account"]
    module_activity["activity"]
    module_catalog["catalog"]
    module_discussion["discussion"]
    module_insight["insight"]
    module_messaging["messaging"]
    module_moderation["moderation"]
    module_notification["notification"]
    module_passage["passage"]
    module_release["release"]
    module_review["review"]
    module_social["social"]
    module_sync["sync"]
  end
  subgraph libraries["platform"]
    platform_mail["platform.mail"]
    platform_security["platform.security"]
    platform_storage["platform.storage"]
    platform_stream["platform.stream"]
    platform_web["platform.web"]
  end
  module_account --> platform_mail
  module_account --> platform_security
  module_account --> platform_storage
  module_activity -- "directory" --> module_account
  module_activity -- "chapter, locator, novel" --> module_catalog
  module_activity -- "authored" --> module_discussion
  module_activity -- "authored" --> module_passage
  module_catalog -- "admin, directory, throttle" --> module_account
  module_discussion -- "directory" --> module_account
  module_discussion -- "chapter, novel" --> module_catalog
  module_discussion --> platform_stream
  module_insight -- "admin, supervision" --> module_account
  module_insight -- "extension" --> module_catalog
  module_insight --> module_release
  module_messaging -- "admin, directory" --> module_account
  module_messaging -- "chapter, locator, novel" --> module_catalog
  module_messaging -- "message" --> module_discussion
  module_messaging -- "quote, quotecard" --> module_passage
  module_messaging -- "feed, follow" --> module_social
  module_messaging --> platform_stream
  module_moderation -- "admin, directory, supervision" --> module_account
  module_moderation -- "takedown" --> module_discussion
  module_moderation -- "takedown" --> module_messaging
  module_moderation -- "takedown" --> module_passage
  module_moderation --> module_review
  module_moderation -- "takedown" --> module_social
  module_moderation --> platform_mail
  module_notification -- "directory" --> module_account
  module_notification -- "chapter, locator, merge, novel" --> module_catalog
  module_notification -- "message" --> module_discussion
  module_notification -- "delivery" --> module_messaging
  module_notification --> module_review
  module_notification -- "feed, follow" --> module_social
  module_notification -- "change" --> module_sync
  module_notification --> platform_stream
  module_passage -- "directory" --> module_account
  module_passage -- "chapter, locator, novel" --> module_catalog
  module_passage -- "feedback, live, mention, message, reaction, vote" --> module_discussion
  module_passage --> platform_storage
  module_review -- "directory" --> module_account
  module_review -- "merge, novel" --> module_catalog
  module_review --> platform_stream
  module_social -- "admin, directory" --> module_account
  module_social -- "chapter, locator, merge" --> module_catalog
  module_social -- "feedback, mention, message, reaction, thread, vote" --> module_discussion
  module_social -- "quote, quotecard" --> module_passage
  module_social --> module_review
  module_social -- "change" --> module_sync
  module_social --> platform_storage
  module_social --> platform_stream
  module_sync -- "directory" --> module_account
  module_sync -- "extension, sheet" --> module_catalog
  module_sync --> platform_storage
```
<!-- module-graph:end -->

An arrow goes from the module that uses to the module or library it uses, labelled with the named interfaces it reaches; an arrow without a label reaches a whole library. Every module but `release` also declares `platform.web`, and so does `platform.storage`: those arrows are left out to keep the graph readable. `account` depends on no other module and `catalog` on `account` alone, for the directory of members and the limits of the sheet reports and of the chapter lists; every other module but `release` reaches both, `sync` only for the directory and the index of the extensions, against which it checks the covers of the novels it keeps, and `release` depends on nothing at all. With eighteen nodes the graph is larger than the other diagrams of the guides, since it is the component view of the whole API.

The graph is the one the code declares, not a drawing. `ModuleGraphGateTest` reads the modules with Spring Modulith and fails when the block between the two `module-graph` markers of this page differs from their declarations, and `mise api:module-graph` writes the block again. `ModularityGateTest` fails when the code reaches beyond what a module declares, cycles included. Both tests run with every test of the API, in `mise api:test` and in the API job of CI.

> [!NOTE]
> The lines between the `module-graph` markers belong to `ModuleGraphGateTest`: a hand edit fails the test, and a change of `allowedDependencies` is followed by `mise api:module-graph` in the same change.

## Inside a module

A small module is one package that holds the files of its subject side by side: the controller, the service, the Spring Data repository, the entity, the request and response records, the exceptions and the exception handler. `review` and `release` are built this way. A larger module is split into sub-feature packages, one per subject, such as `catalog.novel`, `catalog.chapter`, `discussion.reaction` or `account.profile`, and its root then holds only its `package-info.java`.

A file is named after its subject and its role, such as `ReviewController`, `ReviewService`, `ReviewRepository` or `ReviewResponse`, and a response record builds itself with a static factory, such as `ReviewResponse.from(...)`. An external system sits behind a port and an adapter, so that its module never reads its protocol: the push behind `PushPort` and `FcmPushAdapter`, or `NoopPushAdapter` when the server has no Firebase key. `SessionValidityPort` of `platform.security`, implemented by `SessionValidityAdapter` of `account.user`, uses the same shape to let a library ask a module.

The check `api-packages` (rules `api-twelve-files-per-package`, `api-files-or-packages-not-both`, `api-no-layer-folder` and `api-no-bucket-package`) and the check `jvm-naming` (rule `api-files-name-their-role`, whose role words are the `--role-suffixes` option of the check) hold this structure. So do the tests `noPackageIsALayerFolder`, `noFieldIsInjected` and `aControllerNeverDependsOnARepository` of `ArchitectureGateTest`, and the reviewer rules `backend-profile-fits`, `backend-responsibilities` and `backend-typing-reviewed`.

Nullness is checked when the code compiles. Error Prone runs inside javac with NullAway in JSpecify mode, set up in `apps/api/build.gradle`, and NullAway treats every package under `com.novelrealm` as null-marked, subpackages included, whether or not their `package-info.java` says so. A field, a parameter or a return value that may be null is declared `@Nullable`, and a value that may be absent from a lookup is an `Optional`; a possible null dereference, or a null where none is declared, fails `mise api:build` rather than a request in production. The other checks of Error Prone run at their default severities: an error fails the build, a warning is printed by it.

## Between modules

A module reaches another through what that module exposes: the package of a single-package module, or a sub-feature package that carries `@NamedInterface("<name>")` in its own `package-info.java`, such as `catalog :: novel`, `account :: directory` or `discussion :: authored`. A named interface holds the service others call and the records it returns, and other modules refer to rows by their ID. Each table is written by one module; a query that needs the table of another module reads it in SQL, as the sheet lookup of `catalog` reads the ratings of `review`. `ModularityGateTest` holds the named interfaces each module declares, the tests `theApiOfAModuleNeverExposesAnEntityOrARepository` and `theSubFeaturesOfAModuleHaveNoCycle` of `ArchitectureGateTest` what they expose and the reviewer rules `backend-modules-and-libraries` and `backend-profile-fits` the rest.

When a fact of one module causes work in another, the module that owns the fact publishes a Spring application event and the other module listens. The events stay in memory: there is no registry of publications, and a listener that waits for the commit runs once the transaction of the fact succeeds. The record [Publish events in memory and keep outboxes on the client](../decisions/0009-publish-events-in-memory-and-keep-outboxes-on-the-client.md) explains why the reliability of delivery sits in the outboxes of the app instead.

The following table lists every event, who publishes it and when, who listens and whether the listener waits for the commit:

| Event | Published by | When | Listened to by | Moment |
|---|---|---|---|---|
| `ReplyPostedEvent` | `discussion.feedback` | A reply reaches the person answered, the live root author and, under a post, the post author once each. | `notification.bell` writes `COMMENT_REPLY`. For posts `notification.social` writes `POST_REPLY` or `POST_COMMENT_REPLY`. | In the transaction |
| `MentionPostedEvent` | `discussion.feedback` | A new or edited comment mentions a member. A reply takes precedence for the same recipient. | `notification.bell` writes `MENTION` or `notification.social` writes `POST_COMMENT_MENTION`. | In the transaction |
| `MessagePostedEvent.Edited` | `discussion.feedback` | A chapter or passage comment changes. Identical retries emit no event. | `notification.bell` refreshes stored excerpts. Post notices read live text. | In the transaction |
| `ReactionPostedEvent` | `discussion.feedback` | A reader adds an emoji or a positive vote to another member's comment. Under a post, only the vote is told. | `notification.bell` groups reactions under `REACTION`, and `notification.social` the hearts of a post comment under `POST_COMMENT_REACTION`. | In the transaction |
| `ReactionPostedEvent.Withdrawn` | `discussion.feedback` | A reader takes an emoji or a positive vote back. | `notification.bell` or `notification.social` updates the count or removes an empty group. | In the transaction |
| `SheetStoredEvent` | `catalog.sheet` | A sheet report created an edition or added chapters to one, with the source, the address and the id of each chapter it added. | `sync`, which writes those ids into the copies of the members that name the edition or its chapters by their address. | In the transaction |
| `NotificationCreatedEvent` | `notification.bell` | A notification is written, or a group of reactions grows. | `notification.push`, which rings the devices, and `notification.stream`. | After the commit |
| `NotificationReadEvent` | `notification.bell` and `notification.social` | A bell changed without a new line: lines were read, or left the bell, or came back to it. | `notification.stream`, and `notification.push`, which sends the devices a silent message so that they read their badge and their shade again. | After the commit |
| `MessageDeletedEvent.VisibilityChanged` | `discussion.takedown` and `passage.takedown` | An administrator hides or marks a comment, or undoes it. | `notification.bell`, whose lines about it leave, return or read their excerpt again. | In the transaction |
| `DiscussionChangedEvent` | `discussion.thread`, `discussion.feedback`, `discussion.takedown`, `passage.comment`, `passage.activity` and `passage.takedown` | A message under a chapter or on a passage is posted, edited or deleted, or a reaction or vote on one changes, or an emoji on a paragraph. | `discussion.live`, which tells the readers of the chapter. | After the commit |
| `MemberFollowEvent` | `social.follow` | A member follows someone, asks to follow a private profile or has a request accepted. | `notification.social`, which writes a notice of the follow. | In the transaction |
| `MemberFollowEvent.Superseded` | `social.follow` | Follows or requests end, or a request is answered. | `notification.social`, which removes their notices. | In the transaction |
| `MemberRestrictionEvent` | `social.moderation` | A member sets or lifts a block or a mute. | `notification.social`, which tells the bells that read differently, and `notification.push`, which has the phones of both read their message alerts again after a block. | In the transaction, then after the commit |
| `PostActivityEvent` and `PostActivityEvent.LikeRemoved` | `social.conversation` | A member likes a post or takes a like back. | `notification.social` updates the post author's bell. | In the transaction |
| `PostActivityEvent.MentionsChanged` | `social.publication` | A post adds or loses mentions. | `notification.social` removes obsolete lines and writes `POST_MENTION` for eligible new recipients. | In the transaction |
| `PostActivityEvent.Published` | `social.publication` and `social.conversation` | A new post or reply names the post, an optional reply and the recipients already told by a direct reply or mention. | `notification.social` queues one statement for the followers. | After the commit |
| `ReviewActivityEvent.Created` | `review` | A member saves their first rating or review for a novel. | `notification.social` queues the same work for followers who chose reviews. | After the commit |
| `ReviewActivityEvent.Withdrawn` | `review` | A member removes a review. | `notification.social` withdraws its notices and `social.publication` checks whether its post goes too. | In the transaction |
| `ReviewActivityEvent.MarkChanged` and `QuoteMarkChangedEvent` | `review` and `passage.quote` | The spoiler mark of a review or a quote is set or removed. | `social.publication` publishes `PostVisibilityChanged` for the post that shares it, and `messaging.stream` refreshes messages that share the quote and their unread alerts. | In the transaction |
| `SocialNoticeEvent` and `SocialNoticeEvent.Publication` | `notification.social` | A social notice or the new notices of one publication have been written. | `notification.stream` updates open bells and `notification.push` wakes eligible devices. | After the commit |
| `PostActivityEvent.ReplyWithdrawn` and `PostActivityEvent.PostWithdrawn` | `social.conversation`, `social.moderation` and `social.publication` | A reader reports a reply, someone deletes it or the post goes. | `notification.social` removes the affected receipts before any cascade. `messaging.stream` signals a withdrawn post to both sides of a conversation, even after the last read receipt. | In the transaction |
| `PostActivityEvent.PostVisibilityChanged` and `PostActivityEvent.ReplyVisibilityChanged` | `social.publication`, `social.takedown`, `social.moderation` and `social.conversation` | A member edits a post or a comment, hides, reports or restores a post, or the team changes a post or comment’s visibility or the chapter of a post. | `notification.social` signals affected bells to check their lines again. For a post, `messaging.stream` refreshes the messages that share it and their unread alerts. | In the transaction |
| `PostActivityEvent.AudienceChanged` | `social.member` | A profile changes privacy. | `notification.social` refreshes the bells that could lose or regain replies by other members. | In the transaction |
| `ProfileOpenedEvent` | `social.member` | A member makes their profile public. | `social.follow`, which accepts the requests waiting for them. | In the transaction |
| `DirectPushEvent` | `messaging.sending` | A direct message is sent. | `notification.push`, which rings the devices of the recipient with the payload of `messaging.delivery`. | After the commit |
| `MessagingEvent` | `messaging.stream`, for the sending, the interactions and the conversations of `messaging` | A message is sent, changed or read, a member types, or a conversation changes. | `messaging.stream` itself, which writes to the streams of the members. | After the commit |
| `ReportSubmittedEvent` | `account.directory` | A report that was not already waiting joins the queue. | `moderation.alert`, which tells the Discord channel of the team. | After the commit |
| `AccountDeletedEvent` | `account.profile` | The account has been marked deleted and flushed. | `catalog`, `discussion`, `messaging`, `moderation`, `notification`, `passage`, `social` and `sync` remove private state and preserve shared content and access rules. | In the transaction |
| `AccountDeletedEvent` | `account.profile` | The deletion commits. | `notification.stream` and `messaging.stream` close the account's streams on this instance. | After the commit |

`MessagePostedEvent` of `discussion.message` carries the message in reply, mention and reaction events. A listener writes an eligible recipient's notification in the same transaction. Push and stream delivery wait for the commit. [Notifications](../features/notifications.md) describes how the bell groups and orders its notifications.

`ProfileService.deleteAccount` takes a transaction advisory lock to serialise account closures, then locks the account row. This avoids two private authors waiting on each other's rows when they follow each other. The synchronous listeners share the transaction, so a failed database cleanup rolls back the deletion. Writers check that their account is still active under lock. A mention writer takes a shared key lock on each target before resolving handles, so a concurrent closure can remove every link to the former profile. Only after commit does the server [clean up uploads](security.md#uploads) and tell connected conversation partners to refresh their history.

## Streams of server-sent events

Three endpoints keep a client up to date while a screen is open, without polling. Each event says only what changed, and the client reads the data again through the usual endpoints; a chapter that does not exist answers `404` without a body. The following table describes them:

| Endpoint | Event and its data | Sent after | Streams kept open |
|---|---|---|---|
| `GET /api/notifications/stream` | `notification`, with `seq` and `unreadCount`: the highest seq of the bell and its badge | The commit of every notification written or grown and of every `NotificationReadEvent` | Shared member limit |
| `GET /api/chapters/{chapterId}/live` | `discussion`, with `kind` and `blockIndex`: `CHAPTER_COMMENT` or `PASSAGE_COMMENT`; `blockIndex` is always null and stays for the installed apps | The commit of every change of a message under the chapter or on one of its passages, of its reactions and of its votes, and of an emoji on a paragraph | Shared member limit, unlimited readers per chapter |
| `GET /api/messaging/stream` | `messaging`, with `conversationId`, `messageId`, `kind` (`MESSAGE`, `UPDATED`, `RECEIPT`, `CONVERSATION`, `TYPING` or `REFRESH`), `typing` and `expiresAt` | The commit of every change of a conversation of the member; a conversation the member can no longer see is sent as `REFRESH` | One per device of the member, named by its `device` parameter, for up to 10 devices |

Android uses one messaging connection for messaging, notification changes and up to four live chapter subscriptions. Reconnecting restores these subscriptions and triggers a refresh. All three routes share a per-member budget on this instance, configured by `app.live.max-devices` (default 10). At capacity, the oldest unnamed connection closes first, then the oldest device connection. Firebase delivery is independent. The three share the rules of `platform.stream`. Each answers `text/event-stream` with `Cache-Control: no-cache` and `X-Accel-Buffering: no`, and authenticates with the bearer header of the app or the cookie of the web site. It sends a comment `:ping` as it opens and every 25 seconds, and ends after 30 minutes, when the client reconnects. The streams live in memory, so an instance only reaches the clients connected to it, which is the whole audience while the API runs as one instance. Two threads of their own write to them, never the thread that commits, through a queue of 1,000 sends that drops an event when it is full. A client then misses one hint to read again, which the next event or its reconnection makes up for. A stream that completes, times out, fails or cannot be written to leaves its topic at once, and every stream completes when the application stops.

The security chain lets every async and error dispatch through without a token of its own: the request that started it was authorised already, and a refusal could not be written on a stream that is already sending. `EventStreamGateTest` follows a stream on a real server, with the bearer token and with the cookie, from the request that opens it to the dispatch that ends it.

In the production stack, the nginx of the web container passes `/api/notifications/stream` and `/api/chapters/{chapterId}/live` through a location of their own, without buffering, cache or compression and with a read timeout of one hour. `/api/messaging/stream` goes through the generic `/api/` location, whose settings are those of ordinary requests. The download page of the web site opens no stream, and the app reaches the API through the tunnel rather than through nginx.

### Inbox compatibility with Android 1.13

Android sends `X-Inbox: 2` on every signed-in request. `InboxClient` in `platform.stream` selects the inbox for each inbox request and each stream. An OkHttp request without that value gets the 1.13 inbox. Other HTTP clients get the full inbox.

The 1.13 client would count an unfamiliar kind and show a generic line with no destination. `InboxClient.CLASSIC_KINDS` lists the kinds it can open. `InboxRequest` applies this list before pagination, badge counts, catch-up, target lookup and receipt updates. Read-all on an older phone therefore preserves newer kinds for the same member's other devices. Each stream topic carries the sequence and count for its own inbox. Push delivery has no HTTP request, so `InboxClient` uses the registered `appVersion`. A missing version or a 1.x release through 1.13 gets only familiar kinds. New social notices require no additional compatibility switch.

The same header tells the server which clients can veil a mark. `InboxClient.ignoresMark` finds what 1.13 would show openly: the words, the GIF and the mentions of a [marked comment, review](../features/reading.md#the-spoiler-gate) or [message](../features/messaging.md#app-113) become one line, **Spoiler hidden** in the language of the request, and a marked post or profile comment loses the title of its chapter. A member always gets their own words back, so an edit from 1.13 never saves that line.

Once the server stops serving 1.13, remove the header from Android and delete `InboxClient` with its callers, the kind filter in `InboxRequest` and the compatibility check in `PushDeviceEntity`. Use one notification topic per member for both streams and compute one sequence and count. Keep the per-device notification preferences and the [follow levels](../features/social.md#follows-and-suggestions).

## HTTP caching

Every response of the API leaves with the `no-store` that the security chain writes. The app keeps the chapter lists it reads in its own database and asks only for the chapters past the last one it holds, as [Sync](../features/sync.md) explains, so the server neither tags nor revalidates them.

## Scheduled work

`ApiApplication` enables scheduling for every module, and the jobs share the scheduler of `spring.task.scheduling`, whose pool holds two threads so that one slow job never holds back the heartbeat of the streams. The following table lists the jobs:

| Job | Where | When | What it does |
|---|---|---|---|
| Mails of the moderation | `moderation.notice`, `ModerationMailJob` | Every minute | Tells the authors of the decisions taken more than two minutes ago and not undone, once each. |
| What the undo no longer needs | `moderation.action`, `FormerStateJob` | 04:10 every day | Forgets the former profiles cleared 30 days ago and the former pseudos replaced 7 days ago. |
| Heartbeat of the streams | `platform.stream`, `EventStreamService` | Every 25 seconds | Sends `:ping` to every open stream, from the threads of the streams. |
| Purge of push devices | `notification.device`, `PushDeviceJob` | 04:40 every day | Forgets the devices that have not opened the app for 60 days. |
| Purge of unused prints | `passage.quotecard.print`, `QuotePrintCleanupService` | Minute 20 of every hour | Rechecks prints at least a day old under the owner lock and retires their files after the last reference disappears. |
| Purge of orphan media | `social.media`, `MediaOrphanJob` | Minute 20 of every hour | Deletes the images no post carries a day after their upload, and their files once the deletion commits. |

The pushes run on two threads of their own, apart from the scheduler, so the request that posts a message never waits for FCM.

## Contracts with the clients and the database

The HTTP paths, the JSON bodies (the error body of `platform.web`, not ProblemDetail), the status codes and the SQL schema are contracts with the installed clients and the database in service. [The API contract](contract.md) explains how the description of the API is produced and checked, and the schema lives in `db/`, which Hibernate only maps, as [Schema and migrations](data.md#schema-and-migrations) describes. The reviewer rules `backend-contracts-reviewed`, `backend-sql-reviewed` and `backend-sql-semantics`, the check `api-breaking` and the check `change-scan` hold them; `change-scan` refuses the edit of an applied migration and lists every schema change for the owner.

The language of the code, and that of the text users read, is held by the reviewer rule `code-in-english` and the check `jvm-english`.

### HTTP errors

Comments, reviews, the original bell and quotes use `PageResponse.boundedRequest`. It clamps the page number to zero or above and the page size to 1 through 50. A page whose end exceeds the integer row limit returns HTTP 400 with `INVALID_PARAMETER` for `page`.

The `ErrorResponse` body carries the HTTP `status`, a stable string `code`, its named string `args`, a readable `message` and a `timestamp`. A validation failure also carries `errors`, a map from field name to message, and `violations`, a list with the field, code, arguments and message of each failed constraint. A field can appear several times in the list. Spring Security handles authentication and access failures directly.

The shared codes live in `platform.web`. Modules declare their own in enums implementing `ErrorKind`. Each code describes its HTTP status and the order of its arguments. The OpenAPI description publishes those declarations in `x-error-codes` on the string property. `ApiExceptionHandler` resolves a code through the English and French bundles under `apps/api/src/main/resources/i18n/<module>/`, with shared messages in `i18n/platform/`. The request’s `Accept-Language` selects French or English. A request without the header gets French, and a request naming only other languages gets English. `ErrorCatalogGateTest` checks the bundles and `LegacyMessagesGateTest` records the French messages that installed clients display.

## Tests of the API

The tests sit under `apps/api/src/test/`, in the package of the class they test. `src/testFixtures` holds the shared PostgreSQL container, built from `db/init`, that the `@DataJpaTest` tests and the tests of a whole application run against, so `mise api:test` needs Docker. The reviewer rule `backend-tests-check-behaviour` says which kind of test covers what, and the checks `jvm-naming` (rule `unit-test-mirrors-source`) and `jvm-test-counts` hold their names and their counts.

A gate test covers no single class. The six that hold the structure of the API sit at the root package `com.novelrealm`, and the following table says what each one holds:

| Gate test | What it holds |
|---|---|
| `ModularityGateTest` | Each module reaches another only through its root package or a named interface it declares, never in a cycle, as Spring Modulith reads them; it also writes the documentation of Spring Modulith to `build/spring-modulith-docs/`. |
| `ArchitectureGateTest` | What Spring Modulith does not see, with ArchUnit: no injected field, no entity or repository in what a module exposes, no library that depends on a module, no controller that depends on a repository, no cycle between the sub-features of a module, no layer folder. |
| `ModuleGraphGateTest` | The graph of [Dependencies between modules](#dependencies-between-modules), against the declarations of the modules. |
| `OpenApiContractGateTest` | The committed `apps/api/openapi.json` is what the controllers produce, every route is described and every operation id is unique and names its controller. |
| `EventStreamGateTest` | A stream of server-sent events, on a real server, sends its headers at once, delivers its event and ends without a security error, with the token of the app and with the cookie of the web site. |
| `SpoilerCatalogueGateTest` | Checks responses with text against the [spoiler rules](../features/reading.md#the-spoiler-gate) and checks that streams carry only signals. |

The gate tests of one subject sit in the package of their module and run a whole flow on the database: `AuthenticationGateTest` and `EmailCaseGateTest` in `account.auth`, `DiscussionRestrictionGateTest` in `discussion.thread`, `CommentAccessGateTest` in `discussion.feedback`, `LocalFirstDataGateTest` in `sync.link` and `MediaFilesGateTest` in `social.media`. [apps/api/README.md](../../apps/api/README.md#tests) gives the commands that run them, one module at a time included. The Weaver check `api-contract` runs `OpenApiContractGateTest` when an agent ends a task that changed the API; the other gate tests run with every test, in `mise api:test` and in CI. `SpoilerRulesGateTest` exercises the chapter function and the feed against the same table of viewers and settings.
