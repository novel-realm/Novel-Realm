# Security and privacy

This page explains how Novel Realm decides who a request comes from, what that member may see and do and how the server protects itself from what clients send. Sessions, sign-in and administrators live in the `account` module and the `platform.security` library; privacy, blocks and reports in `social` and `messaging`; uploads and the check of request text in `platform.storage` and `platform.web`. Each section names the tests that hold its behaviour. [Configuration](../operations/configuration.md) gives the variables behind each setting.

## Sessions and tokens

The API keeps no server session for its clients: a signed token authenticates every request. `JwtService` of `platform.security` issues a JWT signed with HMAC SHA-256 and the secret `JWT_SECRET`, whose subject is the member's email, which every controller reads as `authentication.getName()`. A token lives `app.jwt.expiration-seconds`, 7 days by default. The app receives its token in the body of `POST /api/auth/login` and sends it in the `Authorization: Bearer` header. The web site receives it in an httpOnly cookie, `access_token` by default, which the base Compose file marks `Secure` and `SameSite=Lax`. `JwtAuthenticationFilter` reads the header first, then the cookie.

The token slides. Once a token has passed half its life, the filter issues a renewed one in the same response. The renewed token travels as a cookie for the web site and in the `X-Refreshed-Token` header for the app, whose `AuthInterceptor` adopts it. The lifetime is therefore seven days of inactivity rather than the length of a session, and an active reader is never signed out. Renewing at half-life rather than at every request keeps signing rare and spares ordinary responses a needless `Set-Cookie`.

Every token carries the account's `sessions_valid_from`. `SessionJwtValidator` checks that value through `SessionValidityPort`, implemented by `account.user`. Changing a password advances the value, so the other devices lose access on their next request and the device that changed the password receives a renewed token. Closing the account releases its email address. A new registration with that address gets a different member id and session start, so an old token cannot open the new account.

A refused token leaves the request anonymous. On a protected endpoint, `ApiEntryPointAdapter` returns `401` with `ACCOUNT_DELETED` when the token's subject no longer has an account. If someone has already registered the address again, the old token instead receives an ordinary `401` with an empty body. Only the explicit deletion signal tells the app to erase the local account data.

CSRF protection is off. The `SameSite` attribute of the cookie limits the requests another site can make with it, and a browser never sends the bearer header of the app by itself. The only server session the API creates is the round trip of the Google sign-in, described below. The record [Keep sessions alive with sliding tokens](../decisions/0007-keep-sessions-alive-with-sliding-tokens.md) explains these choices, and `AuthenticationGateTest`, `JwtAuthenticationFilterTest`, `SessionJwtValidatorTest` and `TokenServiceTest` hold them.

On the app's side, a `401` for the token the app still holds ends the session, while a `401` for a token it has replaced in the meantime ends nothing, since a call that left before a password change may answer after the renewed token arrived. Signing out unregisters the push device and tells the API through `POST /api/auth/logout`, which clears the cookie; the app then ends the session on the phone, even offline. Where the app keeps its token, and what it keeps of an account once the session ends, is described in [Data of each account](mobile.md#data-of-each-account).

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

## Google sign-in

The API also signs members in with Google, through the OAuth2 client of Spring Security, although no client offers it today: the web site that held its button is now a download page, and the app signs in with an email and a password only. A browser sent to `/oauth2/authorization/google` goes to Google, which sends it back to the API. `GoogleSignInService` then signs in the account of the Google email, creating it on its first visit without a password, sets the token cookie and sends the browser to the page `/profil` of `FRONTEND_URL`, which the web site now leads to its download page. An account created this way has no password to change.

The server session exists only for that round trip, and the security chain never reads the security context from it, since the principal Google leaves there is not the email the controllers expect. Behind the tunnel or nginx, a request reaches Spring at its internal address, so `server.request.header.forwarded.strategy: framework` rebuilds the public address from the `X-Forwarded-*` headers, without which Google refuses the redirection. Every address is compared without regard to case, so a Google sign-in finds the account a member created with a password under the same email; `EmailCaseGateTest` and `GoogleSignInServiceTest` hold this.

## Administrators

The application has no roles, and the token carries no authority. An administrator is a member whose email is listed in `app.admin-emails`, set by `ADMIN_EMAILS`, as a list separated by commas and compared without regard to case. `AdminAccessService` of `account.admin` checks the list on every admin endpoint and answers `403` to any other member. An empty list makes nobody an administrator, so the check fails closed. The profile a member reads of themselves carries an `admin` flag computed from the same list, which the clients use to show their administration links.

The administrators merge two works that are the same book, review the reports of the members and take a post down, as [Reports and moderation](#reports-and-moderation) describes. The record [Grant admin rights by an email allow-list](../decisions/0008-grant-admin-rights-by-an-email-allow-list.md) weighs this list against a model of roles, and `AdminAccessServiceTest` and `EmailCaseGateTest` hold it.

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

## Public endpoints and CORS

A request needs a valid token unless it targets `/api/auth/**`, `GET /api/releases/latest`, the OAuth2 endpoints `/oauth2/**` and `/login/**`, the uploaded files `/uploads/**` or `/v3/api-docs/**` where the description is served. A request under `/api/` without a valid token receives a plain `401` rather than a redirection to Google, which a client reads as the end of its session. `SecurityConfigTest` holds the list.

The CORS settings of `platform.web` accept, on `/api/**` and with credentials, the origin `http://localhost:5173` only. That origin is the web site in development, where the browser calls the API on port 8080 directly. In production nginx serves the web site and relays its requests on one origin, so CORS plays no part, and the app is not subject to it.

## Privacy and blocking

Members choose which shelves, comments and statistics to share in `social_preference`. A private profile limits its posts, quotes, activity and shared shelves to its owner and approved followers. Reviews on a novel and comments on chapters and passages remain public subject to personal restrictions. New replies inherit the post's audience. [Older private replies](data.md#feed) retain an additional privacy check. A profile lookup requires an active account.

`DELETE /api/users/me` removes sign-in credentials and profile details. The [historical author](data.md#accounts-and-notifications) stays attached to comments, reviews, posts, replies, reactions, votes and shared messages. A private author's [approved audience](data.md#members-and-follows) survives closure, as do blocks and the remaining readers' mutes and reports. The former member disappears from profiles, search, mention suggestions and follow actions. A reader who can still see a post may reply to it, react to it or report it.

Closing an account cannot guarantee anonymity. The author id still links contributions. Names written into messages, quoted text and details visible in shared images can identify a person. Removing a mention's profile link leaves the writer's words intact. Copies already saved by someone else are outside the server's control.

A block applies in both directions across social features and direct messages. It removes follows and pending requests between the pair. The person who blocked the member can still see the identity they need to unblock them.

A mute filters a member out of both feeds and reader suggestions. It hides their replies, reviews, chapter and passage comments and social notifications for the viewer. Search, follow lists, follow requests and deliberate visits remain available within the usual privacy rules. A block takes precedence over a mute. Lifting the block preserves the mute.

The viewer can list [member restrictions](data.md#members-and-follows) with `GET /api/me/blocks` and `GET /api/me/mutes`. Appending `/{memberId}` to either path lets the viewer apply the restriction with `PUT` or remove it with `DELETE`.

Direct messages follow settings of their own, in `dm_settings`. A member chooses who may write to them: everyone, the members they follow or nobody. Without a choice, everyone may write to a public profile, and only the followers to a private one. A first message from a member the recipient does not follow arrives as a request, which the recipient accepts or declines without the sender being told. A member opens at most 10 such requests in 24 hours, and the API answers `429` past them. A member can also turn off read receipts, which then show for neither side, and the preview of the text in the pushes of their messages. A blocked pair sees no conversation, and `MessagingAccessService` checks the pair on every request.

What members write about a chapter follows the spoiler gate, the function `spoiler_open`, which [The spoiler gate](../features/reading.md#the-spoiler-gate) explains. The pushes of the bell carry the pseudo of the actor and the title of the novel, never the text of a message, which stays on the server.

## Reports and moderation

A member reports another member, a post or a reply once per target, choosing `SPOILER`, `HARASSMENT`, `INAPPROPRIATE`, `SPAM` or `OTHER`, or giving a reason in their own words. Reporting a member sends the report to moderation and leaves the relationship unchanged. This also applies to existing member reports. An identical retry succeeds. If the member has already been reported with a different reason, the API returns HTTP 409 and preserves the original report. Reporting a post or reply hides that item from the reporter. A direct message report covers a conversation or one of its messages and includes a written reason. The reports wait in `social_report` and `dm_report` until an administrator marks them reviewed.

The following table lists the endpoints of moderation, all checked by `AdminAccessService`:

| Request | What it does |
|---|---|
| `GET /api/admin/social/reports` | Lists the reports of members, posts and replies not yet reviewed, the latest first. |
| `PUT /api/admin/social/reports/{id}/reviewed` | Marks a report of the feed reviewed. |
| `PUT /api/admin/social/posts/{id}/hidden` | Takes a post down, so that only its author still reads it, and marks its reports reviewed; `DELETE` puts it back. |
| `PUT /api/admin/social/posts/{id}/chapter` | Anchors a misplaced spoiler on a chapter of its novel rather than taking it down, which changes the readers the spoiler gate opens it to, and marks its reports reviewed. |
| `GET /api/messaging/reports` | Lists the reports of conversations and messages not yet reviewed. |
| `PUT /api/messaging/reports/{id}/review` | Marks a report of the messages reviewed. |

A member who no longer wants to see a post hides it for themselves with `PUT /api/social/posts/{id}/hidden`, which reports nothing.

## Uploads

The images members upload go through `FileStorageService` of `platform.storage`. Spring caps a multipart request at 8 MB per file and 9 MB in all, then each kind of image has a limit of its own. The following table gives them:

| Image | Endpoint module | Limit | Folder of the uploads | Stored as |
|---|---|---|---|---|
| Avatar | `account.profile` | 2 MB | `avatars` | The uploaded file |
| Banner of a profile | `account.profile` | 4 MB | `banners` | The uploaded file |
| Image of a post | `social.media` | 8 MB | `posts` | A JPEG re-encoded at 2048 pixels on its long edge at most |
| Photo of a quote card | `passage.quotecard` | 8 MB | `quote-cards` | A JPEG re-encoded at 2048 pixels on its long edge at most |

The format of a file is read from its first bytes, never from its name or the type the client announces, and only JPEG, PNG and WebP pass. A re-encoded image leaves every metadata behind, its location included, and an image of more than 50 million pixels is refused before its pixels are allocated. A file is named `u<owner>-<UUID>.<extension>`, so it can be neither guessed nor changed under its name: the API serves `/uploads/**` publicly, with a cache of one year marked immutable.

A file follows the transaction of its row. The server deletes a new file if the write rolls back and schedules removal of a replaced file after commit. After account closure it cleans up avatars, banners, personal covers, unpublished card photos and abandoned uploads. Images attached to retained posts and photos used by their quote cards stay available, including those on private posts and posts a moderator may restore. The [scheduled purge](api.md#scheduled-work) also removes unattached post images a day after upload. `FileStorageServiceTest`, `UploadsConfigTest` and `MediaFilesGateTest` cover file handling.

## Request text

PostgreSQL refuses the NUL character in a text column, and its driver silently stores half of a surrogate pair as `?`. `WebConfig` of `platform.web` applies `SafeTextValidator` to every JSON string as the body is read and to every request parameter before the controller is called, and the API answers `400` when one holds either character. The check runs before any module reads the request, so no module repeats it. `WebConfigSafeTextTest` and `SafeTextValidatorTest` hold it.
