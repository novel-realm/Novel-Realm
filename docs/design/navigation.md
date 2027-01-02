# Navigation

This page maps the screens of the Android app: the five tabs of its shell, the screens that open above the shell, and the links and notifications that lead into them. The routes are the serialisable `NavKey` types of Navigation 3, held in back stacks the app owns, `core/ui/backstack/`; the root back stack lives in `app/root/AppNavHost.kt` and `app/navigation/`, and the tabs in `app/shell/`, under `apps/mobile/app/src/main/java/com/novelrealm/mobile/`. [The Android app](../architecture/mobile.md) explains the layers these screens belong to, and the [Glossary](../architecture/glossary.md) maps each label of the interface to its name in the code.

The following diagram shows the tabs and the first-level screens they open:

```mermaid
flowchart TB
  accTitle: The tabs and the first-level screens of the app
  accDescr: The shell holds five tabs, Library, Recents, Explore, Feed and Profile. Library and Recents open a novel or the reader, Explore opens the browse of a source, the global search, the novel of a site and the migration, which the library and a novel open too, the Feed opens a post, the messages or the search for readers, which opens a public profile, and the Profile opens More, which leads to the settings. The browse of a source and the global search open the novel of a site, which gives way to the novel once the server keeps it. A novel opens the reader and its reviews, and the bell of every tab opens the inbox.
  subgraph shell["Shell: the five tabs"]
    library["Library"]
    recents["Recents"]
    explore["Explore"]
    feed["Feed"]
    profile["Profile"]
  end
  novel["Novel"]
  browse["Browse of a source"]
  globalsearch["Global search"]
  sitenovel["Novel of a site"]
  migration["Migration"]
  reader["Reader"]
  reviews["Reviews"]
  readers["Search for readers"]
  member["Public profile"]
  post["Post"]
  messages["Messages"]
  inbox["Inbox"]
  more["More"]
  settings["Settings"]
  library --> novel
  library --> reader
  recents --> reader
  explore --> browse
  explore --> globalsearch
  explore --> migration
  library --> migration
  novel --> migration
  browse --> sitenovel
  globalsearch --> sitenovel
  sitenovel --> novel
  feed --> post
  feed --> messages
  feed --> readers
  readers --> member
  profile --> more --> settings
  novel --> reader
  novel --> reviews
  shell -- "Bell" --> inbox
```

## The tabs

The app opens on the shell, `ShellRoute`, whose bottom bar holds five tabs in a back stack of their own: the library stays at its bottom, the current tab sits over it, and a tab left for another keeps its screens until it is chosen again; on a wide screen the bar becomes a rail beside the content. The following table describes each tab, with the label the bar shows:

| Tab | Label | Route | What it holds |
|---|---|---|---|
| Library | **Bibliothèque** | `LibraryRoute` | The shelves of the library and their selection, with Mihon's sheet of its filters, its order and its display. |
| Recents | **Récents** | `RecentsRoute` | Two pages, Updates (**Nouveautés**) and History (**Historique**); the tab opens on Updates. |
| Explore | **Explorer** | `ExploreRoute` | Three pages, Sources, Extensions and Migrate, as Mihon's Browse: the sources of the added extensions, the extensions of the index and of the repositories, and the sources the library reads its novels through. Explorer and Extensions both show the number of pending extension updates when there are any. |
| Feed | **Fil** | `FeedRoute` | The feed of posts, the quill, reader search and messages. A dot on the tab marks unread messages. |
| Profile | **Profil** | `ProfileRoute` | The member's own profile and the way to the settings; the tab shows the member's avatar in place of an icon, ringed while it is selected. |

Switching tabs keeps the state of each tab, and tapping the selected tab again scrolls it back to the top. On the Fil alone, the bottom bar leaves with the feed's header as the list scrolls down, as X's does, by the distance scrolled, and comes back as soon as the list scrolls up. Both bars settle fully in or out of view when scrolling stops, including after a mouse wheel movement. The bottom bar is shown at the top of the list, when a sheet opens, when the Fil's tab is tapped again, and while TalkBack explores the screen (`NrHidingBar` in `core/designsystem/hidingheader/`). Every other tab keeps it in place. Every tab's bar shows the bell, whose badge counts the unread notifications and which opens the inbox above the shell. `TopLevelDestination` declares the five tabs, in this order, and their labels and icons.

The [post bubble](../features/social.md#posts-and-the-feed) sits over the active destination. Dismissing it keeps the current back stack. Publishing takes the member to the top of the Fil.

System back, the predictive gesture included, closes the topmost transient element first, as in Mihon: the keyboard, then a menu, a sheet or a dialog, then a search or a selection, and only then the screen. Back on a tab other than the library goes back to the library, and back on the library leaves the app. The shell and the page of a novel stay composed under the screens opened over them (`RetainedDisplay` in `core/ui/navigation/`); while covered they only keep their composition, so their back handlers, and the one of the tabs' back stack (`StartedNavDisplay`), give back up to the screen shown.

A screen slides in from the side and back slides it out. One that brings its own motion passes `over` to `screen` with the time it takes, and the screen under it stays in sight meanwhile. La Forge opened from the reader grows out of the small card of the quote this way, and goes back to it. The reader, La Forge, a card in full screen and the gallery fill the phone with a ground of their own, so the strips of the app's states, offline or downloaded only, do not show over them.

## Screens above the shell

Every other screen opens full screen above the shell, so it has no bottom bar and the shell comes back as it was when the screen closes. The following table lists the first-level screens and where they open from:

| Screen | Route | Opened from |
|---|---|---|
| Novel | `NovelRoute` | A cover in the library, Recents, a post or a profile, the title of the reader, and, with `fromSource`, in the browse of a source or in the global search |
| Reader | `ReaderRoute` | A novel, the continue action of the library, Recents, a notification about a chapter or a comment, or, from the reader itself, a quote of another chapter |
| Reviews | `ReviewsRoute` | A novel |
| Browse of a source | `BrowseSourceRoute` | A source of Explorer, its **Latest** button, a source of the global search, or a genre on the novel of a site |
| Global search | `GlobalSearchRoute` | The bar of the Sources page of Explorer, or the title or the author on the novel of a site |
| Languages | `LanguageFilterRoute` | The bar of the Sources page of Explorer, or the menu of its Extensions page |
| Extension details | `ExtensionDetailsRoute` | An added extension on the Extensions page |
| Source settings | `SourceSettingsRoute` | A configurable source in the details of an extension |
| Extension repositories | `RepositoriesRoute` | The menu of the Extensions tab, its empty list, the settings of Explorer, a link that offers a repository |
| Novels of a source to migrate | `MigrateNovelsRoute` | A source of the Migrate page of Explorer |
| Target sources of a migration | `MigrationConfigRoute` | The novels selected of a source to migrate, the selection of the library, or the menu of a novel of the library |
| Migration list | `MigrationListRoute` | The target sources of several novels, in place of their screen |
| Manual search of a migration | `MigrateSearchRoute` | The target sources of one novel, in place of their screen, or a row of the migration list |
| Search for readers | `ReaderSearchRoute` | The search of the Fil's bar and **Voir tout** on the readers suggested in the Fil, under a profile or in a list of followed members |
| Public profile | `PublicProfileRoute` | A member's name or avatar anywhere, and the search for readers |
| Post | `PostRoute` | The feed, a profile or a link |
| Quote card | `CardRoute` | A card in the feed, a post, a message, a profile or **Mes citations** |
| Forge | `ForgeRoute` | **Personnaliser** on the quote card of the reader, or on a card of one's own in full screen |
| Photo gallery | `GalleryRoute` | A photo attached to a post, starting with the one tapped |
| Messages | `MailboxRoute`, `ConversationRoute`, `NewMessageRoute` | The feed, a profile, a shared post or a message notification |
| Inbox | `InboxRoute` | The bell of any tab, or the stack of its notifications in the shade |
| More | `MoreRoute` | The gear on the profile |
| Settings | `SettingsRoute` and its sub-screens | More |
| Web page | `WebViewRoute` | An extension of Explorer, the browse of a source, a failed page of a source, the novel of a site, or the novel of the server whose extension is added |

More holds Downloaded only and Private reading and opens the queue, categories, Data and storage, Settings and About. On tablets, Data and storage opens full screen from More and beside the list from Settings. Search covers the categories of Settings and leaves out the rows of More.

The settings open their own sub-screens: appearance, reader settings, account and profile editing, library, downloads, Explorer and storage, notifications, privacy and blocked members, advanced settings, about and licences, and a search across all of them. Their routes are declared in `app/navigation/settings/` and `app/root/AppNavHost.kt`. Forward and back navigation between these screens slide along one axis, and a switch of tab fades through in place, as [Design system](design-system.md#movement-and-touch) describes.

## Deep links

The app declares the `novelrealm` scheme in `apps/mobile/app/src/main/AndroidManifest.xml`, for the hosts `members`, `posts` and `add-repo`. The following table gives what each link opens:

| Link | Opens | Route |
|---|---|---|
| `novelrealm://members/<id>` | The public profile of a member | `PublicProfileRoute` |
| `novelrealm://posts/<id>` | A post of the feed | `PostRoute` |
| `novelrealm://add-repo?url=<link>` | The extension repositories, which ask whether to add the one at the link | `RepositoriesRoute` |

The identifier is a positive integer, and a link with any other host, a port or user information is ignored (`socialDestination` in `app/root/AppRootScreen.kt`, beside `offeredRepository`). A link reaches the app when it starts and while it runs, since the activity is `singleTop` and listens for new intents. One received signed out is followed after the sign-in, in the task the sign-in starts.

A tap on an Android notification enters the back stack the same way, through `destinationOf` in `app/navigation/inbox/NotificationDestinations.kt`: a direct message opens its conversation, a notification about a chapter opens the reader at that chapter, at the commented block or with its comments open, a notification about a novel opens the novel, and one about a post or a member opens the post, the profile or the list of follow requests. A notification that sums up others names a place instead (`AlertPlace`): the inbox, the mailbox, the download queue for the downloads, or **Nouveautés** for the new chapters, which closes the screens over the shell. Every notification describes where it leads with one type, `PushTarget` in `core/data/shade/`, and opens the app through one function, `openAppIntent`. [Notifications](../features/notifications.md) explains where these notifications come from.
