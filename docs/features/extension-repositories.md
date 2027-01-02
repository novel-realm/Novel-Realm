# Extension repositories

A member adds the link of a repository, and the app lists its extensions beside [the sites of the app](extensions.md), installs the ones they choose and tells them when one has an update. An extension is the program of another project, which the app runs as it is. This page explains the parts of the system under `core/data/extension` in the Android app, from the name of a source to the engine that runs LNReader's extensions, and ends with how to add an engine. [Explore](explore.md) describes the screens, [Sheet reports](sheets.md) what the server keeps of the novels read this way, and [record 0019](../decisions/0019-run-the-extensions-of-other-repositories.md) why the app runs the extensions of others.

## The parts

The following diagram shows how an extension goes from its repository to a source of the app. Nothing outside `core/data/extension` knows what an extension is written in, but for `ExtensionsGraph`, which builds the engines: the rest of the app sees a source like any other, which `SourceRegistry` in `core/data/source/registry` gives it.

```mermaid
flowchart LR
  link[Link of a repository] --> store[RepositoryStore]
  store --> manager[ExtensionManager]
  manager --> files[ExtensionFiles]
  manager --> engine[ExtensionEngine]
  engine --> source[HttpSource]
  source --> registry[SourceRegistry]
  registry --> app[Explorer, library, reader]
```

| Package | What it holds |
|---|---|
| `identity` | The name of a repository, the fixed name of an extension and the register of the former names |
| `repos` | The repositories of the member, the lists they publish and when they were last read |
| `manager` | The installed extensions: the download, the check, the exchange of the files, the removal |
| `updates` | The look for updates as the app opens, and its notification |
| `engine` | What an engine has to do, whatever its format |
| `lnreader` | The engine of LNReader's extensions |

## The names

A source is known everywhere by one name, `<repository>:<id>`, such as `lnreader:royalroad`. `repositoryKeyOf` in `identity` takes the first half from the link, the GitHub account and project without the branch, so that every phone gives a repository the same name with nothing to synchronise; the repositories the app knows have a short name, and a list kept outside of GitHub is named after its host and its folder. The second half is the identifier its author gave the extension. The number that Mihon's database wants comes from that name, as it comes from the key of a site of the app.

The name is what the backup, the server and the history keep, so it never changes. When an author renames an extension, `FormerNames` leads the new name to the first one the extension had here, which stays its name. The same site in two repositories is two sources, and a member moves a novel from one to the other with [the migration](migration.md).

## The repositories

`RepositoryStore` reads a link before it adds it: the address must be https, answer, and hold a list one of the engines can read. It keeps the last list of each repository, so that the Extensions tab opens offline. `refresh` asks the repositories again each time the app or the Extensions tab opens, and a list that fails leaves the previous one in place. Removing a repository leaves its extensions installed: they go on working and are marked as orphaned, since nothing updates them.

The repositories and the installed extensions belong to the phone, as Mihon's do, and not to the account. A novel whose source is missing on a phone stays in the library under the name of that source, and the app says which one it lacks.

## The installation

`ExtensionManager` installs an extension and updates it in the same way. It downloads the file, opens it once with its engine, which refuses a file that does not run or that is not the extension asked for, and only then writes it beside the one installed. The card of the extension names the file in use, and replacing that card, in one move, is what changes the version. A cut download or a broken file therefore leaves the version that worked. The replaced file stays until the next start of the app, for the sources already open. An update only comes from the repository the extension was installed from.

An extension that no longer starts is kept with its error, and its source is not built; the others start as usual. The look for updates as the app opens, in `updates`, counts them on the Explorer tab and tells them in [a notification](notifications.md).

## The engine of LNReader

`LnReaderEngine` runs the JavaScript of LNReader's extensions as LNReader 2.1.5 does, on QuickJS. The libraries an extension may ask for are those LNReader lends, such as cheerio, htmlparser2 and dayjs, bundled under `assets/lnreader/libraries` with their licences in `NOTICE.txt`; the scripts of `assets/lnreader/host` give the extension the functions LNReader gives it, such as `fetch`, its storage and the AES functions. The host loads a library only for an extension that names it.

A page of more than 100,000 characters is parsed by jsoup, in `longpage`, and handed to cheerio as the tree it would have made: on the longest pages, cheerio alone takes more than a second. Nothing else depends on it: without the line `bindLongPages` of `PluginSession`, cheerio reads every page itself.

LNReader never removes a chapter, while this app drops those a source no longer lists. A request lost on the way is therefore an error here, where LNReader would keep what the extension made of it.

Many extensions put a padlock before the name of a chapter its site locks, and the app shows the name as it is. When the site answers such a chapter without its text, `chapterFailure` in `source` turns the error of the extension into the `Locked` of [the sites of the app](extensions.md), so that the reader says the chapter is locked and offers the WebView, where the member can sign in. A site out of reach or its check keeps its own reason.

An extension runs in contexts of its own, on one of four threads, two calls side by side at most. A context keeps what the extension learnt until it is left unused or its extension is updated. `PluginWorker` interrupts an extension that holds its thread for thirty seconds without waiting for anything; the time it waits for its site, or for the member, does not count.

`PluginNetwork` sends the requests of an extension through `SiteNetwork.extensionClient`, which shares the cookies and the user agent of the app, and through `callThroughChecks`, which [hands a check of the site to `SiteChecks`](../architecture/mobile.md#the-shared-core). An extension that needs a browser to build its page gets one out of sight, `HiddenBrowser`, which stops at a check and hands it over in the same way. The calling action determines whether a failed hidden check can open the site for the member. Each engine follows the same rule for a visit to one site, a search across sites and background work.

## Add an engine

An engine implements `ExtensionEngine`: its `format`, the name under which a repository remembers it, and four functions. `read` turns the list of a repository into offers, or answers null when the list is not its own; `open` starts a file once and returns the facts worth keeping; `sources` builds the sources of an installed extension from these facts, without running it; `release` closes what runs under a name.

1. Write the engine in a package of its own under `core/data/extension`, with the official tools of its provider.
2. Add it to the engines of `ExtensionsGraph`. `RepositoryStore` offers the list of a new repository to each of them in order, and keeps the format of the first that reads it.
3. Record a few real extensions and their pages as fixtures, and test the engine on them as `lnreader` does.

## Tests

`RepositoryKeyTest` and `ExtensionNameTest` hold the names, `RepositoryStoreTest` the links and the lists, `ExtensionManagerTest` the installation, the update cut in the middle, the broken extension and the removal. Under `lnreader`, the unit tests hold what an extension declares and answers, and the instrumented tests `PluginRunnerTest` and `LnReaderEngineTest` run real programs on QuickJS, which only a device has.
