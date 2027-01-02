# Extensions

The Android app reads novel sites itself, the way Mihon reads manga sites: a source of the app turns a site into lists of novels, the details of a novel, its chapters and the text of a chapter. The extensions this page speaks of are the files that describe the sites of the app; [Extension repositories](extension-repositories.md) explains how the app runs the extensions of other projects beside them. They live in the repository [novel-realm/extensions](https://github.com/novel-realm/extensions), which this one pins as the submodule `extensions/`; the app downloads them silently from its `main` branch, and the copy bundled in the APK stands in for them offline. This page explains what the folder holds, how the app keeps its copy up to date and how the sources of the app are built. [The Android app](../architecture/mobile.md#the-shared-core) places `core/data/source` among the other packages of the app, and [Novel ingestion](ingestion.md) describes how the API mirrors chikari.moe on its side.

> [!NOTE]
> Novel Realm ships no content of its own. A source reads a third-party site that the member chooses to add: respect its terms and the rights of authors, as the [README](../../README.md) of the repository says.

## The folder

`extensions/` holds an index, the files of the site templates (themes, such as Madara), one file per site, each shaped by a JSON Schema of `extensions/schema/`, and the logos of the sites in `icons/`. A site file names the site, its language, its address and its logo, then either the theme it follows with what it changes in it, or the Kotlin class of the app that reads it. [The README of novel-realm/extensions](https://github.com/novel-realm/extensions#readme) gives its layout and how a file is changed.

Every file carries three integers. `schema` is the shape of the file: an app that knows an older shape refuses it rather than misreading it. `revision` is the version of its content, raised at each change. `minAppEngine` is the oldest engine of the app that has the Kotlin the file needs. The index lists every file with its revision and the sha256 of its bytes, the logo of each site with the sha256 of its own, and `userAgentChromeFloor`, the lowest Chrome version the user agent of the app announces to the sites. `extensions/build-index.mjs`, a Node script with no dependency, checks each file against its schema, then writes the index from the files, and the unit test `ExtensionsFolderGateTest` of the app reads the folder as the app does.

## How the app keeps its copy

`ExtensionIndexRepository` in `core/data/source/index` holds the catalog of the extensions, a `StateFlow` of the sites and themes the app can use and of those it cannot. At launch it reads the copy kept in the files of the app, or the copy bundled in the APK the first time, which holds the index, `themes/`, `sites/` and `icons/` alone, without the scripts, schemas and README of the folder; the deferred start of the application then refreshes it from GitHub without a word to the member, once a day at most, as Mihon checks its extensions: a launch less than a day after the last request, whether it succeeded or not, sends none, while the Extensions screen asks at once. The address of the index is a build setting, `EXTENSIONS_INDEX_URL`, so that the folder can move to a repository of its own. The requests leave through the client of the sites, which carries no session token. The index also gives `userAgentChromeFloor`, which becomes the lowest Chrome version of the user agent the app sends the sites, so that the user agent moves without a release of the app.

```mermaid
sequenceDiagram
    participant App as ExtensionIndexRepository
    participant Files as Files of the app
    participant GitHub as raw.githubusercontent.com
    App->>Files: read the index and its ETag
    App->>GitHub: GET index.json, If-None-Match
    alt 304 Not Modified
        GitHub-->>App: nothing to read
    else 200 with an index
        GitHub-->>App: the index
        App->>GitHub: GET each file whose sha256 the app lacks
        App->>GitHub: GET each logo whose sha256 the app lacks, a failure kept silent
        App->>Files: keep each file and logo whose bytes match its sha256, then the index
    end
```

A refresh adopts an index only when its revision is at least that of the copy at hand, so that a stale mirror never takes the app back. It downloads only the files whose sha256 the app does not hold yet, keeps a file only when its bytes match the sha256 of the index, and keeps the ETag only when every file arrived, so that the next request tries again for the others. A file that is missing or broken spoils no other: each file is taken from the newest index whose copy of it is sound, the downloaded one, the kept one or the bundled one. An index adopted while some of its files could not be fetched keeps the one it replaced beside it until a refresh fetches them all, so that such a file stays at the revision the app held rather than falling back to the bundled one. A site the app cannot use stays in the catalog as unavailable, with its reason: `NEEDS_NEWER_APP` when its schema or its engine is newer than the app's, or when it names a class or an engine of a theme this build lacks, `BROKEN` when no copy of it decodes. A site whose theme cannot be used has the reason of its theme. The list of the extensions says so on its row, and the site cannot be added.

### The logos of the sites

Explorer draws each site with its logo, where Mihon draws the icon of an extension: in the lists of sources, extensions and migration at 48 dp, in rows of 64 dp as Mihon's, and in the configuration of a migration at 40 dp, in a small rounded square. A logo is a square PNG or WebP of 192 pixels in `extensions/icons/`, taken once from the site itself or, when the site offers only a small icon, from the mark Wikimedia Commons hosts, which the languages of a site share, such as Archive of Our Own and Wattpad in English and French. A refresh downloads the logos whose bytes the app lacks after the files of the index, each checked against its sha256 like a file, but a logo stays out of the completeness of the index: one that fails to download keeps the copy at hand, the bundled one at worst, never spoils its site, and is asked for again at the next refresh, even one the index answers with a 304. The catalog names the logo of each site only when its bytes are at hand, and only when the newest index names one: a logo that index names but whose bytes are missing falls back to the newest copy at hand, while a site the newest index lists without a logo shows its letter, so that a logo taken down at the request of its site disappears from every phone. `SiteIconFetcher` in `core/data/source/siteicon`, after Mihon's `ExtensionIconFetcher`, hands Coil the bytes that `ExtensionIndexRepository` reads from the files of the app or the APK, never from the network; `SiteIconKeyer` keys the bitmap by the sha256 of the logo in Coil's memory cache, and the disk cache is left out, the bytes being on the disk already. `SourceIcon` in `core/ui/avatar` shows Mihon's grey while a logo decodes, and the letter of the site, in a circle coloured by its name, when the site has no logo or its bytes fail to decode.

## The sources

The sources follow Mihon's source API, in `core/data/source`, with the names of a novel reader: `Source` and `CatalogueSource` say what a source answers, `HttpSource` reads a site over HTTP with the `OkHttpClient` it receives, and `ParsedHttpSource` reads the pages of a site with jsoup. A source returns `SNovel`, `SChapter` and `NovelsPage`, immutable values, and takes Mihon's filters. `KeiSource`, ported from keiyoushi, is the base of a source described by a site file: its name, language and address come from the file, its id is Mihon's hash of the key of the site rather than of its name, so that a renamed site keeps its novels, and the filters a site serves, such as its genres, are fetched in the background and kept for three days. `FilterDataCache` carries the caller’s `Unattended` marker into the app scope when global search or a migration searches across sites. The hidden check can run, but only a visit to one site can open the verification page for its genres. If that visit overlaps a silent refresh, it reuses a successful result and retries a refused check with the member present. A `BrowserCheckException` leaves the failure count unchanged. Three consecutive fetch failures stop refreshes until the app restarts. An answer that adds no filter, such as a notice the site shows in place of its page, is not kept: the filters say that a reset loads the genres, and the reset asks the site again. A site of a theme that serves no genre sets `fetchGenres` or `fetchFilters` to `false`, so that nothing is asked of it. An address pasted in the search opens its novel when its host is that of `baseUrl` or of one of the `mirrors`, with or without `www.`, or a subdomain of one: the source asks the page at the host of `baseUrl`, and an address of another site opens nothing, without a request. Every source reads its site with the client of the sites, which [The Android app](../architecture/mobile.md#the-shared-core) describes: its user agent, Cloudflare, its cookies shared with the WebView and the budget of each host. The interceptors of a source run before Cloudflare and the budget of the host, as in keiyoushi, and its own rate limit, keiyoushi's, runs after every other network interceptor of its client, so that a request waits its turn only once it really leaves. That rate limit holds the hosts of the site alone, as keiyoushi's `rateLimitHost` does: the covers go through the client of their source, as in Mihon, and a cover served by another host, such as `www.royalroadcdn.com` or `img.wattpad.com`, would otherwise wait behind the pages. The budgets a source gives the registry of the hosts hold the hosts of its site file, its address and its mirrors, and never a host of images. The paces take the values keiyoushi gives most of the sites it limits, three requests a second for Chikari and NovelFrance and two for Royal Road, NovelBin and Wattpad, and a slower one only where the site needs it: one request every two seconds for Archive of Our Own, which pauses a faster reader, and one search every 3.4 seconds for NovelBin. A site that answers outside `2xx`, or a chapter locked or without text, fails with a `SiteException` naming the address, the errors of a chapter described [below](#the-text-of-a-chapter), as Cloudflare and the budget of the host do, so that a screen can offer to open the page in the WebView.

`SiteSources` in `core/data/source/registry` builds the sources of the sites in the index and reuses each instance until its site or theme file changes. `SourceRegistry` combines them with the sources of installed extensions from `ExtensionSources`. `SourcePreferences` in `core/preference/settings` keeps Mihon's source preferences: the languages shown, the sites added, the sources pinned and hidden, and the last source used. It also keeps the name and the language of each site the member added, as Mihon keeps a stub of each source it ever built, so that a site that leaves the index stays known. Such a site stays among the added extensions as orphaned, Mihon's obsolete extension, under its last name, and the member removes it from its details; the novels of the library read through it keep that name on their page, can open texts already on the phone and can migrate to another source. The server holds chapter lists without their texts. As Mihon's source manager, the registry makes a source asked for wait for the extensions: at a cold start, a global search, a browse, a migration, the reader or a queue of downloads reads the index at hand before it says a source is missing, whether or not the first screen has read it, and never waits for the network.

A chapter list passes through `synced` in `core/data/source/novel`, Mihon's `ChapterSanitizer` and the part of `SyncChaptersWithSource` that numbers the chapters: the spaces of a name, a non-breaking one included, become one, the title of the novel and the separators that follow it leave the start of the name, and a chapter whose source gave no number takes the one `ChapterRecognition` reads in its name.

A site may serve a long chapter list in several answers, as Chikari serves 100 chapters an answer. `Source.getChapterPages` gives the pages of the list as they arrive, in the order of the site, and its default gives the whole list of `getNovelUpdate` as one page, so that a source of one answer has nothing to add; `ChikariSource` gives its first page as soon as the site answers it, then asks the pages left at once, three at a time within its pace and in their order, and after them the pages a chapter released meanwhile pushed past those planned, as the total of the last answer tells. `getChapterListUpdates` in `core/data/source/catalogue` turns these pages into the lists a screen draws: after each page, every chapter so far, synced as `getChapterList` gives them and each once, where it came first, since a chapter released meanwhile moves the later pages of the list by one. A page that fails after the first ends the list with its error, once the chapters before it are given. `getChapterList` still gives the whole list in one call, from the same pages.

## Themes and site files

Most novel sites run a WordPress theme, so one engine of the app reads every site of a theme, and the site file holds only what the site changes in it. `SourceFactory` in `core/data/source/registry` builds the source of a site: the Kotlin class the site file names in `kotlin`, or else the engine of its theme, looked up by the `engine.kind` of the theme file in `THEME_ENGINES`, the closed list of the engines of the build. As in keiyoushi, whose sites of a theme are subclasses of `MangaThemesia` or `Madara`, the engines are open classes on `ThemeSource`, with protected hooks such as `novelFromElement`, `chapterFromElement` and `chapterTextParse`. A site the values of its file cannot describe names both its theme and a class in `kotlin`: `THEMED_SOURCES` lists each such class with the engine it extends, and the factory builds it with the settings of the theme merged with those of the site. A site whose theme file is missing, whose engine or class this build lacks, whose class does not extend the engine of its theme, or whose settings do not read, such as a selector that does not parse or a zone java.time does not know, has no source, nor has a site its class cannot read, such as Wattpad in a language it does not know; the other sites do not suffer from it, and the failure is reported.

| Engine | Package | Where it comes from | What it reads |
|---|---|---|---|
| `madara` | `core/data/source/madara` | `MadaraBase`, `Madara` and `MadaraNoAjax` of keiyoushi's `lib-multisrc/madara` at `f8ef75b4`, ported under their Apache 2.0 notice | The catalogue from `admin-ajax.php` with `action=madara_load_more`, or from the archive pages when `catalogue.mode` is `html`; the details of the novel page; the chapter list of WP Manga; the text of `.reading-content` |
| `lightnovelwp` | `core/data/source/lightnovelwp` | Written for Novel Realm in the shape of the Madara port; its selectors, info labels and status words are the facts of the `lightnovelwp` template of LNReader's plugins at `b068412`, under the MIT licence, and it reads the details inside the series block as keiyoushi's `MangaThemesia` does | The series page, `/series/?order=popular`, its filters and the search of WordPress; the details and every chapter from the page of the novel, whose number Mihon's `ChapterRecognition` reads from its name; the text of `.epcontent` |

`core/data/source/wpmanga` holds what belongs to the WP Manga plugin that Madara runs on rather than to the theme: the chapter list and its ways of loading, the post id of a novel, the chapter protector, which encrypts a chapter in the page, and the count of views a page sends. `core/data/source/text` reads the text of a chapter for every engine, and `core/data/source/behaviour` holds the named behaviours below.

### What a theme file holds

A theme file, `extensions/themes/<key>.json`, gives the engine in `engine.kind`, then three sections that a site file may change:

- `defaults`, the settings of the engine by section: `site`, `catalogue`, `details`, `chapters`, `chapterPage` and `content` for Madara, `catalogue`, `details`, `chapters` and `content` for lightnovelwp, and `network` for both. Each section is a Kotlin class with the same defaults, `MadaraSettings` and `LightNovelWpSettings`, so that a key left out of the file keeps the default of the engine.
- `vocabulary`, the words of the sites: the placeholders that mean no value, such as `Updating`, the words of each status in the languages of the theme, and the relative dates, such as `2 days ago`.
- `filters`, the choices of the filters the engine builds: the orders, the statuses, and for Madara the adult content and the condition on the genres. A label is a key of `FilterLabel`, which the app translates, such as `sort_views`, or the text of the site itself.

`extensions/schema/theme.schema.json` describes these keys. `build-index.mjs` refuses a file its schema refuses, such as a rate limit of no request, and a zone java.time does not know, and the unit test `ExtensionsFolderGateTest` decodes every theme strictly, so that a key the engine does not read, a misspelt one for instance, fails the build. The app itself reads them leniently, so that an older app reads a newer file.

### The named behaviours

A file chooses among behaviours the app knows, by name; it never carries code. A new behaviour ships with a release of the app, and the files that need it raise their `minAppEngine`.

| Setting | Behaviour |
|---|---|
| `network.rateLimit` | At most `permits` requests every `periodSeconds`, `intervalMillis` apart, only to the host of the site with `hostOnly`, never for the paths of `exceptPathPrefix`, as keiyoushi's `rateLimit` |
| `network.headers`, `network.timeouts` | Headers sent with every request, and the timeouts of the client of the site |
| `details.thumbnailTransforms` | Transforms of the address of a cover, in turn: `stripWordPressSize`, `cover-175x238.jpg` to `cover.jpg`, `trim`, `forceHttps`, and `{"replaceRegex": "...", "with": "..."}` |
| `chapters.locked` | The rows of a locked or paid chapter, `rowSelector` or a link that starts with one of `linkStartsWith`: `hide` leaves them out of the list, `mark` keeps them and their reading fails at once as locked |
| `chapters.date` | The format of the dates of the chapters: a `pattern` and its `locale`, `fallback` patterns, relative dates read with the vocabulary, and `withoutYear` for the sites that write `Mar 3` |
| `chapters.mode` | How WP Manga loads the chapter list: `page`, `ajaxPost`, `ajaxPostPaginated`, `adminAjax`, `adminAjaxGetChapters` or `indexPhp`; the two `adminAjax` modes ask by the post id alone, and the others read the page of the novel first, which gives its new address when the site moved it |
| `catalogue.mode` | `ajax` for `admin-ajax.php`, `html` for the archive pages, keiyoushi's `MadaraNoAjax` |
| `chapterPage` | Whether the chapter protector of WP Manga is decrypted, and whether a chapter split across pages is asked again as one page with `?style=list`; a site that still answers it split fails with a `PageChangedException`, rather than with the first page read as the whole chapter |
| `details.altTitles` | The element of the alternative titles and the regular expression that splits them |
| `imageAttributes` | The attributes an image is read from, in order, `data-src` before `src` for the lazy images, and the largest candidate of a `srcset` |

### The text of a chapter

`ChapterBodyReader` takes the elements the `content.bodySelectors` match, in order, and keeps the first that holds a chapter once cleaned, at least `content.minimumTextLength` characters or an image; it cleans the next only when the one before falls short. It joins the paragraphs of that body with line breaks. The cleaning, `content.cleanup`, walks the body once and removes the scripts, styles, frames and forms, the ad blocks, the elements hidden by an attribute or by their inline style, those a rule of the `<style>` elements of the page hides, matched with its whole selector and outside `@media`, which is how some sites hide decoy lines copied with the text, the watermarks, the HTML comments and the invisible characters, such as the zero-width space, and the lines matching one of the `promotionalPatterns` of the site. A site file extends these lists with `{"add": [...]}`.

A chapter never reads as an empty text. A page without the text fails with a `ChapterTextException` that says why, so that the reader offers the page in the WebView:

| Error | When |
|---|---|
| `Locked` | The chapter was listed locked, or its page shows the `content.lockedSelector`, such as the notice of WP Manga to guests, whatever teaser it shows beside it |
| `TooShort` | No body holds `content.minimumTextLength` characters, 200, nor an image: a challenge page or a notice rather than a chapter |
| `ImagesOnly` | The chapter is made of images, which the reader of text does not show |
| `Missing` | No body selector matches |

A page that lacks what its engine reads, such as the title of a novel or the post id of WordPress, or a page in place of the JSON of its API, fails with a `PageChangedException`: the site changed its HTML. A new revision of its file fixes the source without a release of the app when an engine reads the site; a source written in Kotlin, such as Archive of Our Own or Chikari, waits for a release. A list of chapters that no longer reads whole fails the same way, rather than dropping the chapters it stands for: Archive of Our Own refuses an index with a row that does not read, and takes a work as its own one chapter only when that index is there and empty, and Chikari refuses an empty page before the total it announced. A novel whose site lists no chapter fails with `NoChaptersException`, as in Mihon, rather than reading as a novel without chapters.

### Add a site

1. Find the theme of the site in its HTML: Madara writes `wp-manga` in its scripts and classes, and lightnovelwp has a `/series/` page with `.eplister` chapter lists. A site of neither theme needs a class of its own, named in `kotlin`: a site of the readnovelfull template, with its `.list-novel` listings and its `ajax/chapter-archive`, extends `ReadNovelFull`, as [NovelBin](#the-novelbin-source) does. A site of a theme that needs code, a hook its values cannot express, names its theme and a class that extends the engine and overrides that hook.
2. Write `extensions/sites/<language>/<key>.json` with what the site changes in its theme, and nothing else. Name its logo in `icon` once it is in `extensions/icons/`, as [the README of novel-realm/extensions](https://github.com/novel-realm/extensions#logos) explains. A language variant of a site already listed, such as `archiveofourown-fr`, names that site's key in `identity`: both are one family, under which the server and the sync keep a novel. The app remembers with each novel the variant that listed it, which gives its language badge in the library and the language of its [report](sheets.md#the-report-of-a-sheet); an address pasted in a search teaches it no variant, since every source of a site opens any address of it, whatever the language of the novel there. `build-index.mjs` copies the field into the index and refuses an identity that is not the key of another site without one. When the site serves its covers from another domain than its own, such as a CDN, name that host in `coverHosts`, as `https://www.royalroadcdn.com` for Royal Road: the app asks a cover of that host with the client and the headers of the source, and the server keeps a cover only on the hosts of the site, of its mirrors and of its covers, or on a subdomain of one, as [Sheets](sheets.md#the-fields-of-a-sheet) explains. A list replaces the list of the theme, `{"add": [...]}` extends it, `{"set": [...]}` replaces it, and `null` takes the key back to the default of the engine.
3. Run `node build-index.mjs` in novel-realm/extensions, then, in this repository with the submodule moved to that change, the unit tests of the app, which decode the file and build its source.

```json
{
  "schema": 1,
  "revision": 1,
  "minAppEngine": 1,
  "key": "lanternreads",
  "name": "Lantern Reads",
  "language": "en",
  "baseUrl": "https://lanternreads.example",
  "theme": "madara",
  "contentRating": "safe",
  "contentKind": "novel",
  "overrides": {
    "site": { "contentPath": "novel" },
    "chapters": { "date": { "pattern": "dd/MM/yyyy" } },
    "content": { "cleanup": { "promotionalPatterns": { "add": ["(?i)read (it )?at lanternreads"] } } }
  }
}
```

## The sites

The eight site files each name a Kotlin class in the app. Explorer marks a site **Mixed** when its `contentRating` is `mixed` and **18+** when it is `adult`, the names of the content allowed in the settings. Chikari and Royal Road are `safe`. Archive of Our Own and Wattpad are `mixed` because they include explicit or mature works. NovelBin and NovelFrance are also `mixed` because their catalogues include adult genres.

| Site file | Language | Read by | Cloudflare | robots.txt | Checked against the site |
|---|---|---|---|---|---|
| `sites/en/chikari.json` | English | `ChikariSource`, [below](#the-chikari-source) | Blocks some addresses outright | Not read | The text of one chapter, by a script |
| `sites/en/wattpad.json` | English | `WattpadSource`, [below](#the-wattpad-source) | None, the site is served by CloudFront | Allows what the source reads | Recorded pages, and the class against the site |
| `sites/fr/wattpad-fr.json` | French | `WattpadSource`, [below](#the-wattpad-source) | None, the site is served by CloudFront | Allows what the source reads | Recorded pages, and the class against the site |
| `sites/en/archiveofourown.json` | English | `ArchiveOfOurOwnSource`, [below](#the-archive-of-our-own-source) | No challenge, a refusal at times | Asks crawlers off the listings and the search | Recorded pages |
| `sites/fr/archiveofourown-fr.json` | French | `ArchiveOfOurOwnSource`, [below](#the-archive-of-our-own-source) | No challenge, a refusal at times | Asks crawlers off the listings and the search | Recorded pages |
| `sites/en/royalroad.json` | English | `RoyalRoadSource`, [below](#the-royal-road-source) | A challenge at times, HTTP 403 to a data centre | Asks AI assistants off the chapters | Recorded pages |
| `sites/en/novelbin.json` | English | `NovelBinSource`, [below](#the-novelbin-source) | No challenge | Disallows the pages of novels and chapters | Recorded pages, and the class on them |
| `sites/fr/novelfrance.json` | French | `NovelFranceSource`, [below](#the-novelfrance-source) | No challenge observed | Allows what the source reads | Public API and reader pages |

Each section below follows the same order: the site files and their languages, the requests of the source, what it reads, then a closing note on its known limits, which names Cloudflare, the robots.txt of the site and what has not been checked against the site. A recorded page is a page of the site saved once from a workstation and read by the class in a test; the tests of a source run on such pages, or on pages written by hand when the site could not be read.

## The Chikari source

`ChikariSource` in `core/data/source/chikari` reads chikari.moe for the site file `sites/en/chikari.json`, in English, through the JSON API that [Novel ingestion](ingestion.md#the-source) describes, with the requests of the following table:

| Need | Request |
|---|---|
| Popular novels | `GET /api/series?type=novel&sort=popular&offset=N&limit=36` |
| Latest updates | `GET /api/series?type=novel&sort=updated&offset=N&limit=36` |
| Search and filters | `GET /api/series?type=novel&q=...&sort=...&status=...&genre=...&genre_exclude=...` |
| The genres of the filters | `GET /api/genres?novels=true` |
| One novel | `GET /api/novels/<slug>`, with its alternative titles |
| Its chapters | `GET /api/novels/<slug>/chapters?offset=N&limit=500`, the largest page the site serves: the first one, then those its `total` and its length tell |
| One chapter | `GET /api/novels/<slug>/chapters/<number>/read` |

A novel is at `/novels/<slug>` and a chapter at `/novels/<slug>/<number>`, the number without trailing zeros, the addresses the ingestion of the API gave them too, as [Novel ingestion](ingestion.md#addresses) recalls; the source also reads a novel named by its bare slug. The text of a chapter is the `body` of the answer, unchanged unless it carries markup, the same text the API stores when it imports the chapter: some chapters mix HTML tags such as `<strong>` and `<p>` into their text, and such a body is read as HTML, so that no tag shows, while a bracket of the story, such as `<Skill Acquired>`, stays text; a locked chapter or an empty body is an error the reader can show. The status filter offers any status, ongoing and completed, the only two statuses for which the site lists novels. The chapter list comes page by page, the newest chapters first, as [above](#the-sources). The source sends at most three requests a second to the site; its covers, on `cdn.irakich.st` and `cdn.chikari.moe`, are not held by that pace.

> [!WARNING]
> Known limits. Cloudflare answers some addresses, such as those of a data centre, with a page that blocks them, `Sorry, you have been blocked` with HTTP 403, which the WebView does not pass either: the source then fails with the error of the site, and its covers do not load. The robots.txt of the site has not been read. The text of one chapter was compared with the text the API stores by a script that sends the request of the source from a workstation; the class itself has not run against the site.

## The Wattpad source

`WattpadSource` in `core/data/source/wattpad` reads Wattpad for two site files, `sites/en/wattpad.json` and `sites/fr/wattpad-fr.json`: one class, whose language comes from the site file and becomes the id the site gives it, 1 for English and 2 for French. A site file in a language the class does not know yet has no source, and an update of the app adds the id. The source reads the JSON API of the site and the pages of the parts, with the requests of the following table:

| Need | Request |
|---|---|
| Popular novels | `GET /api/v3/stories?filter=hot&language=1&limit=50&offset=N&fields=stories(...)` |
| Latest updates | `GET /api/v3/stories?filter=new&language=1&limit=50&offset=N&fields=stories(...)`, the stories with the latest new part |
| Search by words | `GET /api/v3/stories?query=...&limit=50&offset=N&fields=stories(...)` |
| Search by filters | `filter=hot` or `filter=new`, and `category=N` for one of the 22 categories of the site |
| One novel and its chapters | `GET /api/v3/stories/<id>?fields=...,parts(id,title,createDate,draft)`, every part in one answer |
| One chapter | `GET /<part id>`, then each later page of the part from the `next` link of the page before |

A novel is at `/story/<id>` and a chapter at `/<part id>`, an address the site serves without the slug of the title, so that a part renamed keeps its address. An address pasted in the search opens its story, that of the story or that of one of its parts, which the browser shows while reading and the site shares: the page of a part names its story in its link to the app of the site, `android-app://wp.wattpad/wattpad/story/<id>/part/<id>`. The chapters are the parts the writer published, drafts left out. A part has no number of its own, and its place moves whenever the writer inserts or unpublishes a part, so a number by place would name another part at the next check: as in Mihon, a part takes the number its name gives, `Chapter 31` being 31, and none when its name has no number. The server numbers them in the order it learns of them, so a part inserted before the others comes after them there, and the update of the library sends the whole list for such a source, as [The library](library.md#updating-the-library-on-the-phone) explains. A listing ends when the site gives no next address, on an empty page, or at the offset 1500, past which the site lists nothing. The site answers a search by words in the language of its cookie `lang`, not in that of a parameter, and it sets that cookie after each listing it serves; the English and the French sources share the cookies of the sites, so the source sets `lang` on each of its requests to its own language. The site answers a category of the newest stories with an empty list, so a category always lists the hot stories, as the filter sheet says, and a search by words ignores the filters.

The text of a chapter is read from the page of the part, the paragraphs of `div.panel-reading pre` without the placeholder of the audio player: `robots.txt` keeps `/apiv2/`, where the site's own reader fetches the text, for the site. The site cuts a part into pages of a few thousand characters and serves the later ones only at the address with the slug, `/<part id>-<slug>/page/2`, which the `link rel="next"` of each page gives. The first page names the count of the pages of its part in the data it prefetches for the site's reader, `pages` in the `data` of `part.<id>.metadata`, read in that object alone and never in the data of its story; no page recorded from the site carries this data yet, so the shape comes from synthetic pages only. With a count of two or more, the source then asks for the later pages together, at the address of the second page with the number of each, within the budget of the host, and goes on from the last by its `next` link should the part prove longer. Without that count, or with a count of one on a page that still links to a second, it follows the links within the part. A part has at most 50 pages, and the source joins the paragraphs, keeping of each later page only its paragraphs. The last page links to no next page, or to the next part. A part never ends short: a link to another host or to another page of the part, a link back to a page read, a part longer than 50 pages, or a later page without the reading panel fails as a page that changed. A part sold for coins shows a paywall in place of its text and fails as locked, and a first page without the reading panel fails as missing, both without the other pages being read. A short part, such as a poem or a note of the writer, is a chapter: the body selector exists only on the page of a part, so the source accepts any text there rather than 200 characters. A story the site no longer has answers 400. The source sends at most two requests a second to the site, half a second apart, which the two sources share as the budget of the host; its covers, on `img.wattpad.com`, are not held by that pace. A listing gives the cover 256 pixels wide, the size the API lists, and the page of a novel the same cover 512 pixels wide, which the site serves at the address with `-512-` in place of `-256-`.

> [!WARNING]
> Known limits. The site is served by CloudFront, without Cloudflare, and answered every address tried, a data centre's included. Its robots.txt keeps `/apiv2/` for the site and allows `/api/v3` and the pages of the parts, so a part of several pages costs one request a page, those after the first sent together. Recorded pages of the site were read by the class, and a run of the class against the site listed the popular stories, searched in French, read a story of 34 parts, a part of six pages and a part sold for coins. Not checked: whether a visitor without an account can read a part of a mature story, which otherwise fails as missing and offers the WebView; and the end of a listing at the offset 1500, which comes from LNReader. The cover of 512 pixels answered for the story tried; a story whose cover has no such size would show the blank cover on its page. Only English and French have an id in the class.

## The Archive of Our Own source

`ArchiveOfOurOwnSource` in `core/data/source/archiveofourown` reads archiveofourown.org, a fan fiction archive without covers, from the HTML of its pages. One class serves two site files, `archiveofourown` in English and `archiveofourown-fr` in French: the language of the file is the `work_search[language_id]` of every search, so that each language is a source of its own. It sends the following requests:

| Need | Request |
|---|---|
| Popular works | `GET /works/search?commit=Search&page=N&work_search[language_id]=<language>&work_search[sort_column]=kudos_count&work_search[sort_direction]=desc` |
| Latest updates | The same search sorted by `revised_at` |
| Search and filters | The same search with `work_search[query]` and the parameters of the filters; the order starts on relevance, `_score`, the most first, which without words becomes the order of the popular works |
| One work | `GET /works/<id>?view_adult=true`, which the site redirects to the page of its first chapter when it has several |
| A chapter by its id | `GET /chapters/<id>?view_adult=true`, a page whose links name the work, then the work |
| Its chapters | `GET /works/<id>/navigate?view_adult=true`, every chapter on one page |
| One chapter | `GET /works/<id>/chapters/<id>?view_adult=true`, or the page of the work for a work of one chapter |

A work is at `/works/<id>` and a chapter at `/works/<id>/chapters/<id>`, paths of the site as Mihon keeps them; a pasted address of a work, of one of its chapters, of a work in a collection or of a chapter by its id opens the work, on any host the site answers on, such as `www.archiveofourown.org` or `ao3.org`. The filters are those of the search of the site: the order and its direction, the rating, whether the work is complete, crossovers, a single chapter, the archive warnings, the categories, and the fandoms, characters, relationships, tags, excluded tags, authors and word count it takes as text, several tags separated by commas. The details are the title, the author of the byline rather than the translators the notes name, the summary, the tags with the fandoms first, and the status: complete when every planned chapter is posted. The text of a chapter is its paragraphs without the notes of its author or the heading of the site; the reader applies no skin of a work, so what a skin hides, such as the version of a message for another screen or a translation shown on hover, stays in the text. A search the site refuses, such as one with an unbalanced quote, fails with the reason the site gives rather than as an empty page. A work kept to the members of the site, or the notice the site shows before a work for adults, fails as a locked chapter rather than an empty one, and the page the site answers with `Retry later` when it slows a reader down fails as a rate limit. The source sends one request every two seconds to the hosts of the site, and an image a work links to on another host is not held by that pace. The site declares its content `mixed` since works for adults sit among the others.

> [!WARNING]
> Known limits. The site sits behind Cloudflare without a challenge, but it once answered a request without cookies with HTTP 429 and a page saying the client may be a robot, so it may refuse a client that is not a browser on any path. Its robots.txt asks every crawler to stay off `/works/search?` and `/works?`, the pages behind the popular works, the latest and the search; it leaves the pages of a work, its index and its chapters open. Recorded pages of a search in English and in French, of a work, of its index and of five chapters were read by the class; the class has not run against the site, so its redirects and its cookies, `view_adult` among them, are unchecked. The notice before a work for adults, the `Retry later` page, the page of a refused search and the page of a chapter by its id come from the code of the site, otwarchive, and not from an answer of the site; a refused search shows the generic error of the site rather than its reason. The language of a source is taken as the language id of the site, which holds for English and French. The notes of the author stay out of the text, and the dates of the chapters have no time of day.

## The Royal Road source

`RoyalRoadSource` in `core/data/source/royalroad` reads royalroad.com, a site of its own HTML that the file `extensions/sites/en/royalroad.json`, in English, names with `"kotlin": "RoyalRoad"`, with the requests of the following table:

| Need | Request |
|---|---|
| Popular novels | `GET /fictions/weekly-popular?page=N`, the popular fictions of the week |
| Latest updates | `GET /fictions/latest-updates?page=N` |
| Search and filters | `GET /fictions/search?page=N&title=...&keyword=...&author=...&orderBy=...&dir=...&status=...&type=...&tagsAdd=...&tagsRemove=...&minPages=...&maxPages=...&minRating=...&maxRating=...&globalFilters=false` |
| The tags of the filters | `GET /fictions/search?page=1`, whose form lists the genres, the other tags and the content warnings |
| One novel and its chapters | `GET /fiction/<id>/<slug>`, whose script gives the whole chapter list to `window.chapters`, or `GET /fiction/<id>`, which the site redirects there, for a fiction whose slug the source has not seen |
| One chapter | `GET /fiction/<id>/<slug>/chapter/<id>/<slug>`, after the page of its fiction when the source has not kept its chapter list |
| The short link of a chapter | `GET /fiction/chapter/<id>`, whose page names its fiction, then the page of that fiction |

A novel is kept at `/fiction/<id>` and a chapter at `/fiction/<id>/chapter/<id>`, without the slugs of their titles, which change when an author renames a fiction. The source asks the site at the addresses with the slugs, which it serves without a redirect: that of the card of a novel, kept in its memo, those of the chapter list, and the canonical address of each page read, which the source keeps in memory. The page of a fiction read in the last ten seconds answers the calls after it, so that the details and the chapters of a novel asked one after the other, as the page of a novel does, cost one request. The source opens any address of a fiction or of one of its chapters, with or without `www.`, and the short link of a chapter, `/fiction/chapter/<id>`.

The tags of the filters are read from the search form, since the site adds tags over time, and each one is included or excluded; a search page without them fails as a page the site changed, so that the filters keep no empty list of tags. The bounds are sent as the form takes them: a whole number of pages up to 20,000 and a rating from 0 to 5 by tenths, a greater number as the greatest, anything else not at all. A fiction whose structured data says it is not family-friendly gets the genre `Mature`, as keiyoushi's MangaDex adds the content rating to the genres.

A chapter takes the number its title gives, as Mihon recognizes it, when that number is greater than the one of the chapter before; otherwise it follows that chapter by a hundredth. The numbers always grow in the order of the site, and a chapter the author deletes leaves the numbers of the others as they were: after `1. Arrival`, an `Announcement` is 1.01 and `2. The Road` stays 2. A fiction whose titles give no number has the places of its chapters, from 1. A chapter the site lists with `isUnlocked` false or with subscription tiers, such as an advance chapter for patrons, stays in the list marked locked. Only the list tells it, so reading a chapter looks it up in the list of its fiction, kept fifteen minutes when it gives the chapter open and read again otherwise, and a locked chapter fails at once as `Locked` without its page being read. The text of a chapter is any text of `div.chapter-content`, a notice of a few words included, without the notes of its author, and the default cleanup removes the line the page hides with its own style sheet, which tells a reader of a copy where the chapter was taken from.

The status `STUB`, a fiction whose author took most chapters down, reads as licensed, `INACTIVE` as on hiatus and `DROPPED` as cancelled. A page answered by Anubis, a proof of work that its script solves in a browser, fails with a `BrowserCheckException`, as on every site whose pages are read with `asJsoup`, and the screens treat it as a Cloudflare challenge: the member passes it in the WebView, whose cookies the client of the sites shares. The source sends at most two requests a second to the site; its covers, on `www.royalroadcdn.com`, are not held by that pace.

> [!WARNING]
> Known limits. The site sits behind Cloudflare: it challenged a fiction page asked from a workstation and answered HTTP 403 to the one request sent from a data centre, and a member it challenges passes the challenge in the WebView. No Anubis page has been seen; its detection follows the format LNReader's plugin reads. Its robots.txt keeps every robot off the account pages, the votes, the reviews and the reports only, and keeps AI assistants off `/fiction/*/chapter/`, since the chapters are read on the site. Recorded pages of the popular fictions, the latest, the search, two fictions and one chapter were read by the class; the class itself has not run against the site. The page of a locked chapter has never been seen, so a chapter locked after its list was read is read from its page; the content warnings a fiction page names are not read, and its volumes are ignored. The addresses with slugs live in memory only, so the first update of a library after a start pays one redirect per fiction.

## The NovelBin source

`NovelBinSource` in `core/data/source/readnovelfull` reads novelbin.com, a site of the readnovelfull template, for the site file `sites/en/novelbin.json`, in English. `ReadNovelFull` and `ReadNovelFullBase` hold what the sites of the template share, written from what their pages show, since keiyoushi has no code for it, and split as keiyoushi's `Madara` and `MadaraBase`: the `.list-novel` rows of a listing paged by `?page=`, the `ul.info-meta` lines of the page of a novel, every chapter in the fragment of `ajax/chapter-archive`, and the text of `#chr-content`. Another site of the template is a small class that gives its listings, its search and the address of its novels, and overrides the protected hooks its pages need, such as `novelFromElement`, `chapterFromElement` or `chapterTextParse`, as the class of a site of a theme does; the template is not an engine of `THEME_ENGINES`, since its sites differ by code rather than by values. A chapter is numbered from its name by Mihon's `ChapterRecognition`, the title of the novel taken out first, so that a prologue has no number. The site answers the page of a novel at `/book/<slug>` as at `/b/<slug>`, and `NovelBinSource` keeps every novel at `/b/<slug>`, whichever address a listing or a pasted link names, so that the library never holds it twice. The requests of NovelBin are those of the following table:

| Need | Request |
|---|---|
| Popular novels | `GET /sort/top-view-novel?page=N` |
| Latest updates | `GET /sort/latest?page=N` |
| Filters without words or genres | `GET /sort/top-view-novel/<status>?sort=...&page=N` |
| Search and filters | `GET /search?keyword=...&genres=A,B&genres_exclude=C&genre_mode=OR&status=...&sort=...&page=N` |
| One novel | `GET /b/<slug>`, with its alternative names |
| Its chapters | `GET /ajax/chapter-archive?novelId=<slug>`, the whole list, with `X-Requested-With` as the site's own script sends it |
| One chapter | `GET /b/<slug>/<chapter>` |

A novel is at `/b/<slug>` and a chapter below it, and the id the chapter archive takes is the slug of the novel, so the chapter list costs one request; a site of the template whose addresses do not hold that id reads it from `#rating[data-novel-id]` on the page of the novel first. The filters are those of the site: the sort, the status, the 51 genres of its advanced search, to include or exclude, and whether the genres must all match. The text drops the ad slots the site's script fills, `.js-ad-slot`, on top of the default cleanup, and `overrides.content` in the site file changes the text rules as it does for a theme. NovelBin sells some chapters for coins: a row of the archive with the premium or platinum badge is listed locked, and a page that shows the button to buy the chapter, or whose reader script has `need_buy_chapter` set, fails as `Locked`, never as an empty chapter. The source sends at most two requests a second to novelbin.com, and one search every 3.4 seconds, the interval LNReader keeps for the search of these sites, found by trial to bring no 429; its covers, on another host, are not held by these paces. The pages of the site name their covers at `images.novelbin.com`, so the class reads them at `images.nbreader.com`, as the known limits below explain, and a cover saved earlier at the old host, in the library or on the sheet of the server, is asked at the new one by `KeiSource.imageUrl`, which the calls of the images apply.

> [!WARNING]
> Known limits. The site sits behind Cloudflare without a challenge, and answered a data centre too. Its robots.txt, read on 2026-12-14, sets no `Crawl-delay`, so the paces of the source are the app's own. It allows `/search` and the `/sort/` listings to every robot and disallows `/b/`, the pages of novels and chapters the source reads; `/ajax/` falls under its closing `Disallow: /`, which the `Allow: /` of the group Cloudflare manages ties, and RFC 9309 lets a tie allow. The class read pages fetched from the site, a listing, a novel, its chapter archive and a chapter, and gave what a reading by hand gives; the search with every filter and a listing by status and sort were checked on the site. No chapter sold for coins has been seen: the badges come from the style sheet of the site and the button and `need_buy_chapter` from its reader script. The id of the archive was the slug for three novels out of three, the 51 genres are written in the class, so a genre the site adds needs a release of the app, and the note some translators add after a rule stays in the text. The host of images the pages of the site name, `images.novelbin.com`, no longer exists: on 2026-12-15 Cloudflare's own name servers answered NXDOMAIN for it, Cloudflare answered 530 when its address was forced, and the site's own pages showed no cover in a browser. The same files answered at the same paths on `images.nbreader.com`, a host of the same Cloudflare account that the site already uses for `media.nbreader.com`, without a Referer or a cookie, so the class reads the covers there. That host is not documented by the site, and LNReader has moved its NovelBin plugin to novelbin.xyz: should `images.nbreader.com` stop answering too, the covers go back to the blank cover until the site file follows.

## The NovelFrance source

`NovelFranceSource` in `core/data/source/novelfrance` reads the French translations and original works on novelfrance.fr. The site file `sites/fr/novelfrance.json` requires app engine 2. Earlier builds list the extension as requiring an update.

| Need | Request |
|---|---|
| Most read novels | `GET /api/rankings/all-time?skip=N&take=20` |
| Latest releases grouped by novel | `GET /api/chapters/latest-home?limit=20&offset=N` |
| Search by title or author | `GET /api/search?skip=N&take=24&q=...` |
| Genres for the filters | `GET /api/genres` |
| One novel | `GET /api/novels/<slug>` |
| Its chapters | `GET /api/chapters/<slug>?skip=N&take=100&order=desc` |
| One chapter | `GET /api/chapters/<slug>/<chapter-slug>` |

Search accepts included and excluded genre slugs, status, type (original, translation, web novel or light novel), minimum rating, chapter count bounds, the site's author filter and a sort order. A search can return fewer than 24 novels while `hasMore` is true. The next offset advances by 24. Rankings give a total instead. Pasting either a novel or a chapter address into search opens the novel. The source splits alternative titles on the site's spaced slash or a line break for migration.

The newest chapters appear as soon as the first page arrives. The source requests up to three further pages at a time, using the page size the server returned, and shows them in order. The chapter slug identifies the link even for chapter zero and bonus chapters. The list supplies a chapter number when the title lacks one. The reader takes the `paragraphs` array in order and skips an opening paragraph that repeats the chapter heading. It reads markup with the same parser as Chikari and skips image placeholders. A premium chapter stays locked until its `freeAt` date, or until the site removes the restriction.

> [!NOTE]
> Known limits. The public requests worked without a Cloudflare challenge. The site's robots.txt allowed these requests on 2026-12-17. Tests simulate restricted chapters because none appeared in the sampled lists. Open illustrated chapters on the site to see their images.
