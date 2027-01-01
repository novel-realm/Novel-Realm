# Glossary

Novel Realm speaks three vocabularies: the French of its interface, the English of its code and the words its guides use to explain both. This glossary ties them together. The first table gives each term of the domain with the label a reader sees in the app, the names it carries in the code and what it means; the second maps the modules of the API to the features of the app and of the web site that use them. The app holds its labels in its Kotlin sources, without resource keys, so the label column gives the text itself, in bold as the guides write it; a term with no label of its own says "none".

## Terms

The following table lists the terms in alphabetical order:

| Term | Interface label | In the code | Meaning |
|---|---|---|---|
| Administrator | **Administration**, the admin space of the web site at `/admin` | `app.admin-emails`, `ADMIN_EMAILS`, `AdminAccessService` of `account.admin`, the `admin` flag of the user | A member whose email is in the allow-list of the server. Administrators follow the figures of the community, decide on the reports, suspend members and merge duplicated works, as [Administration](../features/administration.md) describes. |
| Automatic library update | **Mises à jour automatiques** | `LibraryPreferences`, `LibraryUpdateScheduler` | A setting of the phone, off until the member turns it on, as in Mihon, which updates the library at the interval it sets. |
| Bell | **Notifications** | `notification.bell`, the table `notification`, `feature/inbox` in the app | The list of the notifications of a member, with its count of unread lines, which the feature `inbox` of the app shows. |
| Block | none | `blockIndex`, `ChapterTextService` of `catalog.chapter` | A non-blank line of the text of a chapter, which is a paragraph in practice. Passages, their comments and their reactions stand on blocks. |
| Category | **Étagère** | `categories`, `category_novel`, `library.category` | The name the API gives a shelf: see Shelf. |
| Chapter | **Chapitre** | `chapters`, `catalog.chapter` | One chapter of an edition of a novel, stored without its text when a member reports it, the app reading it from the source; the chapters the ingestion stored before its removal keep their text. |
| Comment | **Commentaires** under a chapter; the reader setting **Commentaires dans le texte** shows those on passages | `chapter_comment` and `discussion.comment`; `passage_annotation` of kind `COMMENT` and `passage.comment` | A message about a chapter, written at its end or on a passage of its text, with its replies. |
| Conversation | **Conversation**, listed under **Messages** | `dm_conversation`, `dm_member`, `messaging.conversation`, `feature/messages` | A thread of direct messages between members. |
| Edition | none | `novel_editions`, `catalog.edition`, `EditionService` | A work as one source publishes it, at one address of that source and in one language. It holds the chapters and what its source last announced. A novel without a source has one edition of the reserved source `legacy`. |
| Download | **Télécharger**, **Téléchargements** | `feature/download`, `core/data/download`, `DownloadWorker` | A chapter kept on the phone to be read without a connection. |
| Explore | **Explorer** | `TopLevelDestination.Explore`, `feature/explore` | The tab that browses the sources of the added extensions and lists the extensions, as Mihon's Browse. |
| Feed | **Fil** | `TopLevelDestination.Feed`, `social.feed`, `feature/socialfeed` | The tab where members read and write posts about what they read. |
| Follow | **Suivre**; the lists **Abonnés** and **Abonnements**; **Demandes d’abonnement** for a private profile | `social_follow`, `social.follow`, `MemberFollowEvent` | One member following another. A member with a private profile accepts each follower first. |
| Forge | **La Forge** | `feature/forge` | The editor of the app in which a member designs a quote card. |
| GIF | **GIF** | `discussion.gif`, `discussion.giffavorite`, `gif_favorite` | An animated image found through KLIPY, which the API proxies, and attached to a comment or a message. A member keeps favourite GIFs. |
| Heart | **J’aime** | `social_reaction`, `comment_vote` of value 1 on a `POST_COMMENT`, `social.like`, the kinds `POST_LIKE` and `POST_COMMENT_REACTION` of `social_notice` | What a member puts on a post, or on a comment under it, to say they like it. |
| History | **Historique** | `RecentsTab.History`, `reading.history`, `feature/history` | The chapters a member read, most recent first. It is a page of the **Récents** tab in the app. |
| Ingestion | **Ingestion**, the former admin page of the web site | none | The part of the API that mirrored novels and chapters from chikari.moe into the database, until the local-first rebuild removed it. |
| Library | **Bibliothèque** | `TopLevelDestination.Library`, `module/library`, `feature/library` | The novels a member follows, sorted by reading status and by shelf. |
| Library entry | none | `library_entry`, `library.entry` | One novel in the library of a member as the server kept it before the sync, with its reading status and the edition the member reads it in; the app keeps its library in its own database, which the sync copies to `member_novel`. |
| Library news | none | `POST /api/library/news`, `GET /api/library/news/editions`, `library.news`, `core/data/library/refresh` | What is new for the editions of a library: the chapters the server holds that the app does not, and which editions a member checked at their source recently enough for the app to skip them. |
| Member | **Membre** | `users`, `social.member`, `feature/member` | A person with an account, as other members see them. |
| Mention | **Mentionner un lecteur** | `comment_mention`, `dm_mention`, `discussion.mention`, the notification type `MENTION` | A member named with `@` in a comment or a message, who is notified of it. |
| Message | **Message** | `dm_message`, `messaging.message`, `messaging.sending` | One direct message in a conversation. |
| Message request | **Demandes** | `dm_member.state` `REQUEST`, `MessagingReach.REQUEST` | A conversation started by a member the recipient does not follow. It waits under **Demandes** until the recipient accepts it. |
| Notification | **Notifications** | `notification`, `NotificationType` (`COMMENT_REPLY`, `MENTION`, `REACTION`) | One line of the bell: a reply, a mention or reactions on a message. |
| Novel | **Roman** | `novels`, `catalog.novel` | A web novel of the catalogue, mirrored from the source with its genres and authors. It is the work: its editions publish it, and reviews, library entries and posts refer to it. See Work. |
| Passage | **Passage** | `module/passage` | A span of text that a member selects inside a chapter, from one block to another. |
| Passage annotation | none | `passage_annotation`, `PassageAnnotationKind`, `passage.annotation` | What a member attaches to a passage: a reaction, a comment, a highlight or a quote. It is anchored by its block index, the hash of the text of the block and its offsets, so that it survives a later ingestion of the chapter. |
| Post | **Publication** | `social_post`, `social.publication`, `social.composer` | A message of the feed, often tied to a novel or a chapter, which members react to and reply to. |
| Profile | **Profil** | `TopLevelDestination.Profile`, `feature/profile` | The tab of the member's own profile, shown with their avatar as its icon. |
| Public profile | none | `social.member`, `feature/profile/visit` | The profile of a member as others see it: shared shelves, showcase, stats and posts, unless the profile is private. |
| Push notification | none | `notification.push`, `notification.device`, `push_device`, `FcmPushAdapter`, `app/notify` | A notification sent to the phone through Firebase Cloud Messaging, even with the app closed. |
| Quote | **Citation** | `passage_annotation` of kind `QUOTE`, `passage.quote` | A passage a member saves, with its text copied so that it outlives a later ingestion of the chapter. |
| Quote card | **Carte de citation** | `quote_card`, `passage.quotecard`, `feature/forge` | The current design of a saved quote, shown in the collection and on the profile. |
| Quote print | **Tirage** | `quote_print`, `passage.quotecard.print` | A copy of the passage and any finished image, recipe and photo kept by a publication or message. |
| Card style | **Style** | `card_style`, `passage.quotecard.style` | A named look and optional painting the member keeps for later cards. |
| Reaction | **Réactions** | `comment_reaction`, `passage_annotation` of kind `REACTION`, `dm_reaction`, the notification type `REACTION` | An emoji put on a comment, a passage or a message. A post takes hearts instead: see Heart. |
| Reading status | **À lire**, **En cours**, **En pause**, **Terminé** | `ReadingStatus`: `PLAN_TO_READ`, `READING`, `PAUSED`, `COMPLETED` | Where a member stands with a novel of their library. |
| Recents | **Récents** | `TopLevelDestination.Recents`, `app/recents` | The tab that holds **Nouveautés** and **Historique**, and opens on **Nouveautés**. |
| Release | none | `module/release`, the releases of GitHub | A published version of the app, whose APK the server points to. |
| Reply | **Répondre** | `ReplyPostedEvent`, the notification type `COMMENT_REPLY`, `social_reply` | An answer to a comment, a passage comment or a post. |
| Review | **Avis** | `review`, `module/review`, `feature/review` | A rating from 1 to 5 with an optional text; a member writes one per novel. |
| Sheet report | none | `POST /api/sheets`, `catalog.sheet`, `SheetStoredEvent` | What the app tells the server of a novel it read on a source: its sheet and its chapters. The first report of a page creates the work and its edition, a later one adds the chapters the edition lacks. |
| Shelf | **Étagère**, **Étagères** | `categories` in the API, `feature/library/shelves` in the app | A named group of novels that a member makes in their library. The API calls it a category. |
| Social notice | **Notifications** | `social_notice`, `notification.social` | A notice about follows, such as a new follower or a follow request, shown with the notifications. |
| Source | **Source** | `novel_editions.source`, the index of the extensions | A site the app reads novels from through its extensions; the server stores it under the family key of its site, or under its fixed name, `<repository>:<id>`, when it comes from a repository of extensions. |
| Spoiler | **Spoiler**, **Marquer comme spoiler** | `spoiler`, `is_spoiler`, `moderator_spoiler` | The effective [mark on an item](../features/reading.md#the-spoiler-gate) combines the author’s choice and moderation. |
| Spoiler gate | **Masquer les spoilers**, with **Selon ma lecture**, **Toujours** and **Jamais** | the SQL function `spoiler_open`, `social_preference.spoiler_mode`, `SpoilerMode` (`READING`, `ALWAYS`, `NEVER`) | The [chapter decision](../features/reading.md#the-spoiler-gate) based on authorship, the viewer’s library, progress and preference. |
| Update prompt | **Mise à jour disponible**, **Mise à jour requise** | `GET /api/releases/latest`, `app/update`, `APP_MINIMUM_VERSION` | The dialog of the app that offers the latest published APK, or requires it below the minimum version the server serves. |
| Updates | **Nouveautés** | `RecentsTab.Updates`, `reading.updates`, `feature/updates` | The new chapters of the novels of the library, most recent first. |
| Vote | none | `comment_vote`, `discussion.vote` | A vote for or against a comment, worth 1 or -1. Under a post, the vote for is a heart. |
| Work | **Roman** | `novels`, `NovelDetailResponse` with its `editions` | A novel as members know it, whatever source publishes it: its sheet (title, author, description, cover, genres, status), its reviews and its place in libraries. The API keeps the name novel for it, and its editions hold the chapters. |

## Modules and features

Each module of the API owns one subject, and the clients split that subject into features of their own. The following table maps them; "none" means that the client has no feature for that module:

| Module of the API | Feature of the app | Feature or module of the web site |
|---|---|---|
| `account` | `auth`, `account`, `settings` | none |
| `activity` | none | none |
| `catalog` | `explore`, `novel` | none |
| `discussion` | `reader` | none |
| `library` | `library` | none |
| `messaging` | `messages` | none |
| `notification` | `inbox` | none |
| `passage` | `reader`, `card`, `forge` | none |
| `reading` | `reader`, `history`, `updates` | none |
| `release` | none: the update prompt lives in `app/update` | `features/release/landing` |
| `review` | `review` | none |
| `social` | `socialfeed`, `member`, `profile` | none |

The features `appearance` and `download` of the app are left out of the table: they work on stores of the phone, `core/data/preferences` and `core/data/download`, which several modules feed. [The API and its modules](api.md), [The Android app](mobile.md) and [The web site](web.md) describe the modules and the features in full.
