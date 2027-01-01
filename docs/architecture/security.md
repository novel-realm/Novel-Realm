# Security and privacy

This page explains how Novel Realm decides who a request comes from, what that member may see and do and how the server protects itself from what clients send. Sessions, sign-in and administrators live in the `account` module and the `platform.security` library; privacy, blocks and reports in `social` and `messaging`; uploads and the check of request text in `platform.storage` and `platform.web`. Each section names the tests that hold its behaviour. [Configuration](../operations/configuration.md) gives the variables behind each setting.

## Sessions and tokens

The API keeps no server session for its clients: a signed token authenticates every request. `JwtService` of `platform.security` issues a JWT signed with HMAC SHA-256 and the secret `JWT_SECRET`, whose subject is the member's email, which every controller reads as `authentication.getName()`. A token lives `app.jwt.expiration-seconds`, 7 days by default. The app receives its token in the body of `POST /api/auth/login` and sends it in the `Authorization: Bearer` header. The web site receives it in an httpOnly cookie, `access_token` by default, which the base Compose file marks `Secure` and `SameSite=Lax`. `JwtAuthenticationFilter` reads the header first, then the cookie.

The token slides. Once a token has passed half its life, the filter issues a renewed one in the same response. The renewed token travels as a cookie for the web site and in the `X-Refreshed-Token` header for the app, whose `AuthInterceptor` adopts it. The lifetime is therefore seven days of inactivity rather than the length of a session, and an active reader is never signed out. Renewing at half-life rather than at every request keeps signing rare and spares ordinary responses a needless `Set-Cookie`.

Every token carries the account's `sessions_valid_from`. `SessionJwtValidator` checks that value through `SessionValidityPort`, implemented by `account.user`. Changing a password advances the value, so the other devices lose access on their next request and the device that changed the password receives a renewed token. Closing the account releases its email address. A new registration with that address gets a different member id and session start, so an old token cannot open the new account.

A refused token leaves the request anonymous. On a protected endpoint, `ApiEntryPointAdapter` returns `401` with `ACCOUNT_DELETED` when the token's subject no longer has an account. If someone has already registered the address again, the old token instead receives an ordinary `401` with an empty body. Only the explicit deletion signal tells the app to erase the local account data.

CSRF protection is off. The `SameSite` attribute of the cookie limits the requests another site can make with it, and a browser never sends the bearer header of the app by itself. The API creates no server session. The record [Keep sessions alive with sliding tokens](../decisions/0007-keep-sessions-alive-with-sliding-tokens.md) explains these choices, and `AuthenticationGateTest`, `JwtAuthenticationFilterTest`, `SessionJwtValidatorTest` and `TokenServiceTest` hold them.

On the app's side, a `401` for the token the app still holds ends the session, while a `401` for a token it has replaced in the meantime ends nothing, since a call that left before a password change may answer after the renewed token arrived. Signing out unregisters the push device and tells the API through `POST /api/auth/logout`, which clears the cookie; the app then ends the session on the phone, even offline. A sign-out that erases the data of the phone and that the end of the app cut short finishes at the next start without calling the API, which keeps no session: the token goes from the phone, and the app deletes its push token when it can reach Firebase. A push that still arrives shows nothing, since it names its recipient and nobody is signed in. Where the app keeps its token, and what it keeps of an account once the session ends, is described in [Data of each account](mobile.md#data-of-each-account).

The following diagram follows the session of the app through a sign-in, a renewal, a password change on another device and a sign-out:

```mermaid
sequenceDiagram
  accTitle: The session of the app, from sign-in to sign-out
  accDescr: The app signs in and keeps its token. A request past half the life of the token receives a renewed one in X-Refreshed-Token. A password change on another device moves sessions_valid_from, so the next request with the former token is refused with 401 and the app ends its session. Signing out tells the API and ends the session on the phone.
  actor reader as Reader
  participant app as App on this phone
  participant other as App on another device
  participant api as API
  participant users as users table
  reader->>app: Signs in with an email and a password
  app->>api: POST /api/auth/login
  api->>users: Checks the password and reads sessions_valid_from
  api-->>app: Token bound to sessions_valid_from
  app->>api: GET /api/users/me with the bearer token
  api->>users: Reads sessions_valid_from
  alt The token is past half its life
    api-->>app: Response, with a renewed token in X-Refreshed-Token
  else The token is younger
    api-->>app: Response
  end
  other->>api: PUT /api/users/me/password
  api->>users: Sets sessions_valid_from to now
  api-->>other: 204, with a renewed token in X-Refreshed-Token
  app->>api: A request with the former token
  api-->>app: 401
  Note over app: SessionStore ends the session and keeps the data of the account
  reader->>app: Signs out
  app->>api: POST /api/auth/logout
  Note over app: Every SessionScoped holder forgets the account in memory
```

## Accounts of the former Google sign-in

An account signs in with an email and a password. The former web site also offered a Google sign-in, which the API no longer has. The accounts it created carry the provider `GOOGLE` and no password. They keep what they published and the sessions they still hold, and cannot sign in again. Their password can neither be changed nor reset: the API answers `PASSWORD_MANAGED_BY_GOOGLE`.

## Administrators

The application has no roles, and the token carries no authority. An administrator is a member whose email is listed in `app.admin-emails`, set by `ADMIN_EMAILS`, as a list separated by commas and compared without regard to case. `AdminAccessService` of `account.admin` checks the list on every admin endpoint and answers `403` to any other member. An empty list makes nobody an administrator, so the check fails closed. The profile a member reads of themselves carries an `admin` flag computed from the same list, which the clients use to show their administration links.

The administrators work in the admin space of the web site, which [Administration](../features/administration.md) describes: they read the figures of the community, decide on the reports of the members, suspend an account and merge two works that are the same book. No action of moderation applies to another administrator. The record [Grant admin rights by an email allow-list](../decisions/0008-grant-admin-rights-by-an-email-allow-list.md) weighs this list against a model of roles, and `AdminAccessServiceTest` and `EmailCaseGateTest` hold it.

## Sign-in limits

`AttemptThrottleService` of `account.throttle` bounds password guesses, the accounts one client creates, and the sheets one member reports with the works and the chapters those reports add. Each limit counts the attempts of one key within a window that its first attempt opens, and the API answers `429` with `Retry-After` once the count goes over. The following table gives the limits of `app.auth.throttle`:

| Limit | Key | Attempts | Window |
|---|---|---|---|
| `login-failures-per-email` | The email of a sign-in, whether an account holds it or not | 10 | 15 minutes |
| `login-attempts-per-address` | The address of the client | 30 | 1 minute |
| `registrations-per-address` | The address of the client | 10 | 1 hour |
| `password-failures-per-account` | The account whose current password is checked before a change | 10 | 15 minutes |
| `welcome-mails` | Every account together | 100 | 1 hour |
| `sheet-reports-per-member` | The member who reports a sheet, as [Sheet reports](../features/sheets.md#who-may-report-and-how-much) explains | 1,000 | 1 hour |
| `sheet-creations-per-member` | The member whose report creates a work | 30 | 1 hour |
| `sheet-chapters-per-member` | The member whose reports add chapters, each chapter counting as one attempt | 60,000 | 1 hour |

An email is counted before its password is checked, so concurrent guesses cannot all pass, and a successful sign-in or password check clears its count. The address of a client is the `CF-Connecting-IP` header that Cloudflare writes over whatever the client sent; the socket address serves only a call that bypasses Cloudflare, such as one on the server or in development. Past the cap of welcome mails, accounts are still created, without the mail, so that the mailbox of the project is never suspended for bulk sending. The counters live in memory, belong to the single API container and start again when it restarts. `application-dev.yml` raises the limits per address for the web e2e specs, and `AuthenticationGateTest` and `AttemptThrottleServiceTest` hold the limits.

A registration whose pseudo is its password, whatever the case, is refused with `PSEUDO_IS_PASSWORD`, by the app and by the API: every member reads a pseudo, and the app up to 1.12.0 asked for it right under the password, where a form usually asks to type the password again.

## Public endpoints and CORS

A request needs a valid token unless it targets `/api/auth/**`, `GET /api/releases/latest`, the uploaded files `/uploads/**` or `/v3/api-docs/**` where the description is served. Any other request without a valid token receives a plain `401`, which a client reads as the end of its session. `SecurityConfigTest` holds the list.

The CORS settings of `platform.web` accept, on `/api/**` and with credentials, the origin `http://localhost:5173` only. That origin is the web site in development, where the browser calls the API on port 8080 directly. In production nginx serves the web site and relays its requests on one origin, so CORS plays no part, and the app is not subject to it.

## Plain http

An extension names the host of its site, which may only speak plain http, while Android settles what a host may speak in a file fixed at build time. The network configuration of the app therefore accepts plain http everywhere, and the app refuses it itself: `HttpsOnlyInterceptor` stops any request that is not https before it is sent. It sits on the network side of OkHttp, so that each redirection is checked too. The following table gives what each client accepts:

| Client | What goes through it | Plain http |
|---|---|---|
| `AppNetwork.transport` and those derived from it | The API: the sign-in, the uploads, the live streams, the synchronisation, the images of the API and the update of the app | Refused |
| `SiteNetwork.client` and those of the app's own sources | The index and the sites of the app, the lists of the repositories, the files and the logos of the extensions, the GIFs and the images that no source reads | Refused |
| `SiteNetwork.extensionClient` | The pages and the images of the sites the extensions read | Accepted |
| The WebView | The page of a site a member opens, or the check it asks for | Accepted |

`localhost`, `127.0.0.1` and `10.0.2.2`, where a development API answers, are always accepted. A debug build also accepts the host its API was built with, for a phone that reaches it over Wi-Fi.

The one step the app has past the check of the site of an extension is its page, which the member passes, and it shows that page only while the member has the app in front of them, as [The shared core](mobile.md#the-shared-core) explains.

## Privacy and blocking

Members choose which shelves, comments and statistics to share in `social_preference`. A private profile limits its posts, quotes, activity and shared shelves to its owner and approved followers. Reviews on a novel and comments on chapters and passages remain public subject to personal restrictions. New replies inherit the post's audience. [Older private replies](data.md#feed) retain an additional privacy check. A profile lookup requires an active account.

`DELETE /api/users/me` removes sign-in credentials, profile details, the private collection of quotes and the account’s card styles. Shared prints stay attached to their posts and messages. The [historical author](data.md#accounts-and-notifications) stays attached to comments, reviews, posts, replies, reactions, votes and shared messages. A private author's [approved audience](data.md#members-and-follows) survives closure, as do blocks and the remaining readers' mutes and reports. The former member disappears from profiles, search, mention suggestions and follow actions. A reader who can still see a post may reply to it, react to it or report it.

Closing an account cannot guarantee anonymity. The author id still links contributions. Names written into messages, quoted text and details visible in shared images can identify a person. Removing a mention's profile link leaves the writer's words intact. Copies already saved by someone else are outside the server's control.

A block applies in both directions across social features, and neither member can write to the other. The member who placed it loses their conversation. The blocked member can still read it and report what they received, but no longer deletes a message for everyone. It removes follows and pending requests between the pair. The person who blocked the member can still see the identity they need to unblock them.

A mute filters a member out of the feed and reader suggestions. It hides their replies, reviews, chapter and passage comments and social notifications for the viewer, who can still report any of their reviews or comments. Search, follow lists, follow requests and deliberate visits remain available within the usual privacy rules. A block takes precedence over a mute. Lifting the block preserves the mute. The list of those who [liked a post or its comments](../features/social.md#replies-and-reactions) leaves out whoever the viewer muted, blocked or was blocked by, from the names and from the total.

A comment under a chapter or on a passage depends on two members: its author and the one who opened its thread. `CommentAccessService` asks the database one of two questions. `comment_can_read` covers what shows by itself and counts blocks, mutes and the reports of the viewer. `comment_can_visit` covers what the viewer does on purpose and counts blocks, to which the service adds the reports of the viewer (`comment_reported`) for every gesture but another report. The following table gives what a viewer gets of a comment, by their relation with either of the two members:

| Relation with the author or the thread's author | Discussion of the chapter | Profile of the author | Reply, reaction, vote, reactors, report |
|---|---|---|---|
| None, or a closed account | Shown | Shown | Allowed |
| A block, in either direction | Hidden | Hidden | Refused with `404` |
| A mute set by the viewer | Hidden | Shown | Allowed |
| A mute set by the other member | Shown | Shown | Allowed |

A comment the viewer reported is hidden from them in the discussion, its counts, the profile of its author and the bell, and refuses their replies, reactions and votes with `404`. A report of the comment that opened a thread hides the whole thread, the viewer's own answers included. Nobody else sees any difference. `CommentAccessGateTest` and `DiscussionRestrictionGateTest` hold these rules.

Authors keep their own comments in their own list, and an administrator reads as any other member outside the moderation routes.

The viewer can list [member restrictions](data.md#members-and-follows) with `GET /api/me/blocks` and `GET /api/me/mutes`. Appending `/{memberId}` to either path lets the viewer apply the restriction with `PUT` or remove it with `DELETE`.

Direct messages follow settings of their own, in `dm_settings`. A member chooses who may write to them: everyone, the members they follow or nobody. Without a choice, everyone may write to a public profile, and only the followers to a private one. A first message from a member the recipient does not follow arrives as a request, which the recipient accepts or declines without the sender being told. The first message consumes a request slot under the [community limits](#community-contributions). A member can also turn off read receipts, which then show for neither side, and the preview of the text in the pushes of their messages. The member who placed a block no longer sees the conversation, which stays readable but closed to the other. `MessagingAccessService` checks the pair on every request.

What members write about a chapter follows the spoiler gate, the function `spoiler_open`, which [The spoiler gate](../features/reading.md#the-spoiler-gate) explains. The pushes of the bell carry the pseudo of the actor and the title of the novel, never the text of a message, which stays on the server.

## Community contributions

The first public bio, profile picture, post, share, comment, reply, review or direct message requires acceptance. Reading, downloading, following, voting, reacting, blocking and reporting remain available. Android keeps the pending action while one sheet asks for approval. The API records the version and date through `PUT /api/me/community-terms`. A successful answer resumes the refused action once. Signing out or declining cancels that retry. Increase `app.community.terms-version` only when the rules change substantially, as [The API configuration](../operations/configuration.md#the-api-configuration) shows. Pre-existing acceptances count as version 1.

`CommunityPolicyService` reserves a slot in `community_usage` in the transaction of the write. A rolling deployment must use the same policy settings on each instance. PostgreSQL serializes reservations by member and action. The window begins with the first counted action. Adding or withdrawing a reaction, including a post like, consumes one slot per change. Repeating the same requested state consumes none. Failed transactions roll back the count. Requests over the limit receive HTTP 429 with `Retry-After` in seconds. The API logs aggregate rejection counts by action each minute.

| Window | Default limits per account under `app.community.limits` |
|---|---|
| 60 seconds | `post` 60, `comment` 120 across threads and replies, `review` 60, `profile` 60, `message` 300, `reaction` 600, `follow` 240, `report` 120 |
| 24 hours | `image` 500 post and quote card uploads combined, `request` 100 new message requests |

## Reports and moderation

One sheet offers harassment, inappropriate content, spam and other. It adds spoilers for posts, replies, chapter and passage comments and reviews, and impersonation for profiles. Every target takes the same body, a code in `reasonCode`, words in `reason`, or both, and refuses a code that does not suit it with `400`. The Android app sends the code. For a message or a conversation, the app up to 1.11.0 sends that code in `reason`, and the API reads it as the code. A shared quote is reported through its post or message. Private annotations stay private. A report of a post, a reply, a comment or a review hides the item from that reader, on every phone they sign in to; a private message stays in its conversation. A member report leaves the relationship unchanged. Blocking is optional, and the sheet offers neither a mute nor a block once the account is closed or already blocked. No number of reports triggers a sanction.

A mute never prevents a report. A block, in either direction, closes the report of what its two members published, as it closes the reading. The profile stays reportable after a block, and the blocked member can still report the messages they received. What a closed account left can be reported, not its profile. An administrator reports as any other member. `ReportRightsGateTest` holds these rights for every kind of target.

The API groups `social_report` by target type and id, and one queue, `/api/admin/reports`, lists every kind of target. Each submission keeps its own reason, reporter, author and snapshot. A message supplies only its own contents. A conversation supplies its id and no messages. A reply under a chapter or on a passage also supplies the comment that opened its thread, even when the reporter muted its author. Local images are held separately from public uploads. The snapshot lists the available attachment URLs in the order of the private image endpoint, so a missing file cannot shift the captions. External media such as GIFs retain only their references. The stored evidence survives account closure. Every ten minutes the cleanup removes up to 500 expired snapshots, free-text reasons and attachment links, then unreferenced images. Evidence expires 90 days after review or after 180 days without review. The case, identifiers, reason codes and expiry marker remain. Earlier submissions have no historical snapshot.

The team hears of a new report in a private Discord channel, when `MODERATION_DISCORD_WEBHOOK` holds the address of its webhook. The message gives the number of new reports and the address of the queue, and neither who reported, nor whom, nor what: the words of the members never leave the server that way. Every minute, `ReportAlertListener` of `moderation.alert` sends one message for the reports that came, and a message Discord refused leaves twice more with the next ones. A report sent again, which is already waiting, announces nothing.

A reader has one open report per target, neither reviewed nor expired. Once it is settled, they can report the same target again, which adds a submission with its own evidence. Sending an open report again with the same reason and words confirms it, for a client that lost the first answer. A different reason for a member or a conversation receives HTTP 409 with `ALREADY_REPORTED`, since the new facts were not stored. For any other target, the first report stands and the request succeeds. A profile offers the report whenever none is open, including to a reader who blocked the member. What the reader reported stays hidden from them after the review.

Apply `db/migrations/2026-12-21_34_community.sql` with the previous API stopped and a verified backup. The migration copies the old messaging queue and checks the row count before dropping its table.

`db/migrations/2026-12-21_35_repeat_reports.sql` follows in the same deployment and needs no step of its own. It limits the unique index `report_one_per_reader` to open reports and keeps its name. Every deployment replays the earlier migration, which creates an index of that name when none exists. Under another name, that replay would restore the unconditional index and fail once a reader has reported a target twice.

An administrator decides on a case in the admin space, as [Administration](../features/administration.md#moderation) explains: the decision settles its open reports, may hide the message or suspend its author, and stays in a log that undoes it. A suspended member still signs in and reads; `CommunityPolicyService`, which every action of the community goes through, refuses what they would publish with the code `ACCOUNT_SUSPENDED`.

The following table lists the endpoints that read and review the reports one by one, all checked by `AdminAccessService`. Those of the admin space, under `/api/admin/moderation`, answer for a whole case:

| Request | What it does |
|---|---|
| `GET /api/admin/reports` | Lists cases filtered by `kind`, `reason` and `reviewed`. The latest submission id identifies a case at that point in time. |
| `GET /api/admin/reports/{id}/submissions` | Pages through submissions with snapshots, image counts and expiry markers. |
| `GET /api/admin/reports/submissions/{id}/images/{position}` | Reads an attached image by submission and zero-based position without caching. |
| `PUT /api/admin/reports/{id}/reviewed` | Reviews submissions through that id. Newer reports stay pending. |
| `PUT /api/admin/social/posts/{id}/hidden` | Takes a post down, so that only its author still reads it, and marks its reports reviewed; `DELETE` puts it back. |
| `PUT /api/admin/social/posts/{id}/chapter` | Anchors a misplaced spoiler on a chapter of its novel rather than taking it down, which changes the readers the spoiler gate opens it to, and marks its reports reviewed. |

A member who no longer wants to see a post hides it for themselves with `PUT /api/social/posts/{id}/hidden`, which reports nothing.

## Uploads

The shared pipeline in `platform.storage` checks signatures and dimensions in `ImageUploadValidator`, re-encodes public pictures with `ImageEncodingService` and stores files through `FileStorageService`. The API decodes up to four uploads at a time before opening the write transaction. For avatars, banners and personal covers it also writes the file before taking the member's row lock. Under the lock it reads the picture to replace or checks the cover quota. A refused upload or a duplicate cover leaves no extra file. Spring caps a multipart request at 8 MB per file and 17 MB in all so a quote card can carry a print and a source photo together.

| Image | Endpoint module | Limit | Folder of the uploads | Stored as |
|---|---|---|---|---|
| Avatar | `account.profile` | 2 MB | `avatars` | A fresh JPEG up to 400 pixels on the long edge |
| Banner of a profile | `account.profile` | 4 MB | `banners` | A fresh JPEG up to 1500 pixels on the long edge |
| Image of a post | `social.media` | 8 MB | `posts` | A JPEG re-encoded at 2048 pixels on its long edge at most |
| Print of a quote | `passage.quotecard.print` | 8 MB | `quote-prints` | A re-encoded JPEG 1,080 pixels wide and 1,080, 1,350 or 1,920 pixels high |
| Photo of a quote card | `passage.quotecard` | 8 MB | `quote-cards` | A JPEG re-encoded at 2048 pixels on its long edge at most |

The API checks the signature and requires a working image decoder. The default Java runtime reads JPEG and PNG. WebP requires an ImageIO reader and fails safely when none is available. The personal cover of a novel is the exception: it is stored as it came, metadata included, and a WebP one is accepted on its signature alone, as [Sync](../features/sync.md#custom-covers) explains. A re-encoded image leaves every metadata behind, its location included, and an image of more than 50 million pixels is refused before its pixels are allocated. A file is named `u<owner>-<UUID>.<extension>`, so it can be neither guessed nor changed under its name: the API serves `/uploads/**` publicly, with a cache of one year marked immutable.

After backing up the uploads and database, run one instance with `APP_IMAGES_MIGRATE=true` to convert existing local profile pictures. It scans batches of 50 members, checks each replacement, commits one image at a time and retires the old file after commit. Review the failure count and rerun after fixing unreadable files. Completed images are skipped. Unset the option for normal starts. Previously cached public copies can outlive the original file.

A file follows the transaction of its row. The server deletes a new file if the write rolls back and schedules removal of a replaced file after commit. After account closure it cleans up avatars, banners, personal covers, unpublished card photos and abandoned uploads. A retained post or message keeps the image of its card, including private posts and posts a moderator may restore. The source photo of a card may show more than the card does, so only its author receives its address and it leaves with their account, except the one Android 1.15 needs to draw an old design. The server withholds the image URLs and recipe whenever it withholds the quote. A report captures a separate copy of the visible print as evidence. The [scheduled purge](api.md#scheduled-work) also removes unattached post images and unused prints a day after upload. Several older prints may share the first image supplied for the quote, so cleanup checks every remaining reference before removing a file. `FileStorageServiceTest`, `UploadsConfigTest` and `MediaFilesGateTest` cover file handling.

## Request text

PostgreSQL refuses the NUL character in a text column, and its driver silently stores half of a surrogate pair as `?`. `WebConfig` of `platform.web` applies `SafeTextValidator` to every JSON string as the body is read and to every request parameter before the controller is called, and the API answers `400` when one holds either character. The check runs before any module reads the request, so no module repeats it. `WebConfigSafeTextTest` and `SafeTextValidatorTest` hold it.
