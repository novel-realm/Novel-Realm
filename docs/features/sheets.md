# Sheet reports

The app reads the novels of a source on the phone, through the extensions, and tells the server what it found: the sheet of a novel and its list of chapters. This report is how a novel read on a source joins the catalogue, so that members can add it to their library, review it and talk about it. The server keeps the catalogue and what members do with it; it never reads the source itself for a report. The reports are the only way novels and chapters enter the catalogue, and nothing deletes them. The API side lives in `catalog.sheet`, the copy of the index of the extensions in `catalog.extension`, and [The data model](../architecture/data.md#catalogue) describes the tables.

## The report of a sheet

`POST /api/sheets` (operation `Sheet_report`) carries the key of the source in the index, the `address` of the novel at the source, the `language` it is published in, its `title`, and optionally its `author`, its `coverUrl` and `joinWorkId`. It also carries `chapters`, each with its `address`, and optionally its `name`, the `number` the source gives it and `publishedAt`. The server stores no alternative title. A report may carry the whole list of chapters or a slice of it: each call adds what the edition does not hold yet.

The pair of the source and the address names an edition. The source is stored as the family key of its site, which the index gives as `identity`, or as the key itself when the index gives none: the language variants of one site, such as `archiveofourown` and `archiveofourown-fr`, share their editions, and a report or a lookup under either key finds the same edition. The app keeps the variant that listed a novel beside its family, and reports the novel under the key and the language of that variant: the family alone would make a French novel of Archive of Our Own an English one. Such a report also corrects the language of an edition the server already knows, which an app before this rule may have reported in the language of the family. The first report of a page creates its work and its edition, which records the member as `reported_by`, then answers `201`. A later report of the same page finds the edition and answers `200`. Two reports of one page wait for each other, through an advisory lock of PostgreSQL held until their transaction ends, so two members reporting a new page together create one work. The answer gives the id of the work and of the edition, whether the report created them, how many chapters it added, and every chapter of the report with the id the server knows it by: the reader, the downloads, the progress and the comments all use that id.

```mermaid
sequenceDiagram
  accTitle: The report of a sheet
  accDescr: The app sends the sheet and its chapters, the API checks the member, the source and the addresses, then finds or creates the edition and adds the chapters it lacks.
  participant App
  participant API as catalog.sheet
  participant Index as catalog.extension
  participant DB as PostgreSQL
  App->>API: POST /api/sheets
  API->>API: count the report of the member
  API->>Index: the site of the source
  Index-->>API: its language and hosts
  API->>DB: lock the page, find the edition, or count the creation and create the work and edition
  API->>API: count the chapters the report adds
  API->>DB: add the chapters the edition lacks
  API-->>App: 201 or 200, with the ids of the chapters
```

## Who may report and how much

A report needs a signed-in member. `account.throttle` counts three things for each member within an hour, as [Security and privacy](../architecture/security.md#sign-in-limits) explains, and answers `429 TOO_MANY_ATTEMPTS` with `Retry-After` past a limit. It counts every report, 1,000 of them, before anything else: a library update reports each novel it checks, most of them adding nothing, so this limit stands well above a library. It counts the works the reports create, 30 of them, before the work is created, and the chapters the reports add, 60,000 of them, before they are stored. A report carries at most 2,000 chapters. An edition holds at most 20,000 chapters: a report that would take it past that answers `422 EDITION_FULL` and stores nothing. The record of the request bounds every field: a source key of lowercase letters, digits and dashes, up to 32 characters; an address up to 512; a title up to 255; a cover address in https; a positive `joinWorkId`; a chapter number between 0 and 99,999,999.99. A name of chapter longer than its column is cut to 255 characters, and a number with more than two decimals is rounded to two.

## The source and its addresses

The source must be listed in the index of the extensions, or the API answers `422 SOURCE_UNKNOWN`; the reserved source `legacy` never is. Its site file must publish in the language reported, or declare `all`, or the API answers `422 SOURCE_LANGUAGE_MISMATCH`. The address of the novel must stay on the site of the source, and so must that of each chapter: an `http` or `https` address on the host of `baseUrl` or of one of the `mirrors` is kept as its path, query and fragment, so that both forms name the same page, and an address without a scheme or a host is kept as it is. Either way the address kept must be a path from the root of the site: one slash, then neither a second slash nor a backslash, and no control character. The app reads an address after the `baseUrl` of the source, as the sources of Mihon do, and `@evil.example/x` after `https://site.example` names the host `evil.example`: such an address, like `.evil.example/x`, `roman/saga` or `https://site.example//evil.example/x`, is not one of the site, as any address on another site or longer than 512 characters. As the address of the novel, it answers `422 ADDRESS_NOT_ON_SOURCE`. As that of a chapter, it leaves the chapter out and the report keeps the others: one entry the source lists wrong never keeps its novel from the catalogue. The answer gives each chapter under its stored address.

## Chapters

A report only ever adds chapters, and one member's report is enough for a chapter to reach every reader of the edition: nothing confirms, revises or removes a chapter afterwards. The chapter keeps the member who reported it first in `reported_by`. The address of a chapter is its key within the edition, which the partial unique index `chapters_edition_address_uq` holds: the first writer of an address keeps its place, and a report that names an address twice keeps its first chapter. A report reads only the chapters of the edition at the addresses it names, and the number of chapters of the edition with its highest ordinal, never the whole list. A publication date to come is taken as the time of the report.

The server numbers the new chapters. It gives them the next values of `chapter_number` after the last one of the edition, in the order the report lists them, which is the order of the site, oldest first, as Mihon keeps it, while `source_number` keeps the number of the source with its decimals. Decimal chapters, such as 12.5, are therefore stored, and a prologue the site lists first comes first, number or not. A new chapter the report lists before chapters the edition held, such as a chapter put back at a new address or a locked one opened later, still takes the next ordinal: `listed_late` marks it, so that reading it opens nothing of the chapters it precedes, as [Spoilers](#spoilers) explains. The chapters of a novel are listed in the order of `source_number`, else of `chapter_number`, then by `chapter_number` and `id`. A reported chapter is stored without its text, which the app reads from the source; its `content` is empty.

### What a report records of the edition

A report records nothing of the edition but its new chapters: the number of chapters a site shows and the date of its last check are no longer written, so the news of the library always leaves the check of the site to the app, as [The library](library.md) explains.

### Spoilers

The spoiler gate of the database, `spoiler_open`, opens what is said of a chapter to a member who read that chapter or a later one of its edition. A later chapter is one of a higher `chapter_number` that was not listed late and whose `source_number`, when both have one, is not lower: a chapter listed late opens nothing but itself, and a chapter numbered 1.5 at the site opens nothing of chapter 3 whatever its ordinal. The gate errs on the side of a closed spoiler.

## The fields of a sheet

The first report writes the fields of the work. Every member reads those fields, so only the member who created the edition writes them again, through the default edition of the work, the first one stored with it, whose fields are those of the work, and at most once every 6 hours, as `last_reported_at` of the edition records. A report of any other member adds its chapters and leaves the fields as they are. When that member deletes their account, the edition keeps no reporter: the next member to report it, once 6 hours have passed since the last write, takes their place and writes the fields. The fields of the report replace those of the work, a missing author included; a report without a cover keeps the cover of the work. A cover is kept only when its address is on a host the site serves its covers from: the host of its `baseUrl`, of one of its `mirrors` or of one of its `coverHosts`, or a subdomain of one, as `images.novelbin.com` of `novelbin.com`; a cover on any other host is dropped, and the sync keeps the cover of a snapshot by the same rule, `SiteAddressValidator.coverOnSite`. A sheet carries no description, status or genres: the phone reads them from the source, and a report keeps those the work holds, which a new work has empty, ongoing and none. Whether a work is for adults is not the app's to say, and a report never changes it.

`joinWorkId` names the work the first report of a page joins rather than creating one, as a migration to another source does: the new edition joins the work the member followed, so its reviews and comments stay with it. The id is followed through the merges of works to the work that holds it today; an id that names no work any more creates a new work, as a report without it does. A report of a page the server knows already ignores it.

## What a report tells the other modules

A report that created an edition or added chapters publishes one `SheetStoredEvent`, with the work, the edition, its source and address, whether the report created it, and the id of each chapter it added by its address. The copies of the members that name the edition or its chapters by their address learn their ids from it. A report rings no bell: the app learns the new chapters of the editions it follows from the chapter lists, as [Sync](sync.md) explains.

## Known novels

`POST /api/sheets/lookup` (operation `Sheet_lookup`) takes up to 50 pairs of a source and an address, one page of results of a source, and answers those known here under the key the request gave, a variant of a site finding the editions of its family, with the id of their work and edition, the average rating and the number of reviews of the work, and the number of members who keep it in their library. The address is reduced as that of a report, so that both name the same page. An unknown pair is left out of the answer; the lookup writes nothing.

## How the app reports

The app reports novels through its link lane, which never holds a screen: the phone reads and marks a novel without the server, and the lane links it to the server's catalogue in the background, so that the community can reach it. A novel joins `link_job`, a table of the phone's database, when it enters the library, from its page, a source or History (`ToggleFavorite`), or when a refresh finds new chapters of a novel already linked. `LinkWorker` in `core/data/link`, one WorkManager work per profile while a member is signed in, drains it the most urgent novel first through `LinkLane` in `core/data/linkreport`, which reads the queue again after each novel, so that one a member waits on goes right after the novel under way. A novel a member waits on, for the reader or a community surface, asks an expedited run, which Android runs before its deferred work while the app's quota lasts and as ordinary work after; before Android 12 it runs as a foreground service, with a silent notification on the **Community links** channel, as Mihon's workers give theirs. Each time the profile of an account opens signed in, every library novel of an installed source that the server has not named joins the queue, whatever lost its request, and the lane wakes; a novel already waiting keeps its time. A novel whose chapter list the site has not given whole has it completed first, so that a first report never carries part of a paged list. `SheetRequests` in `core/data/sheetreport` turns the novel and its chapters into the calls of the API: its chapters from the oldest, at most 20,000, by slices of 2,000, each call with the fields of the novel cut to the limits above, a cover kept only in https and up to the 500 characters the sync keeps, and a number rounded to two decimals. The answers give the work, the edition and the id of each chapter by its address, which `SheetReporter` writes to the phone in one transaction.

A screen that needs the server's id of a novel asks for it through `AwaitNovelLink` in `core/data/communitypick`, which puts the novel first in the lane and waits up to 30 seconds. It answers with a `LinkStanding`: a refusal of the server, or a delay when an attempt failed or the time ran out, ends the wait at once, and every screen words it the same way with a retry. The share picker of the messages, the showcase of the profile, the posts waiting to leave and the reviews of a novel page go through it. The reader, which never waits, watches the same standing through `ReaderCommunityGate`, as [Reading](reading.md) explains. A retry on a refused novel puts it back in the queue, since the site or the server may have changed since.

The first report of a novel sends its whole list. Afterwards, `SheetDelta` sends only the chapters the server has not named, when each of them comes after the newest chapter it named; a chapter the site inserted mid-list sends the whole list again, so that the server sees where it stands. A chapter whose address passes 512 characters is never sent. The reader shows the discussion of a chapter the report left out as unavailable, and its text alike. A report that cannot reach the server, or that the server answers with a `5xx`, a `408` or a `401`, waits in `link_job` twice as long at each attempt, from a minute up to six hours; one it answers with a `429` waits the time of its `Retry-After`, alone, since the works the server already knows still go; a report the server refuses, such as `422 SOURCE_UNKNOWN`, waits a day. A site that fails while its list is completed sends nothing and tries again later.

## What the app asks of the lookup

`ServerLookup` in `core/data/serverlist` asks the lookup (`POST /api/sheets/lookup`) for a novel of the phone when its page opens, and writes what the server answered in `novel_link`: its ids and its figures, or empty figures dated now when the server does not know it, so that the page does not ask again within the hour. Ids already set stay when the server forgot them. The app compares addresses as the server stores them, the path of an address on the host of the source.

## The index of the extensions on the server

`ExtensionIndexService` keeps a copy of the index of the extensions, `index.json`, and of the site files it lists, the same files the app reads. `ExtensionIndexClient` reads them through the resource loader of Spring from `novelrealm.extensions.index-url`, each site file relative to the index, as [Extensions index settings](../operations/configuration.md#extensions-index-settings) describes. It reads them leniently: a key it does not know is ignored, an entry without a key or with a path outside `sites/` is skipped, and a site file whose SHA-256 differs from the digest the index gives, or without an https `baseUrl`, is refused.

The copy is read at the first report and kept for an hour; the request that finds it older reads it again while the others keep the copy they have. A site file whose digest did not change is not read again. When the index cannot be read, the last good copy stays and the reading is tried again five minutes later; when one site file cannot, the last good copy of that site stays. Until the index was read once, a report answers `503 SERVICE_UNAVAILABLE`.

## Errors

The following table lists the answers of a report beyond the validation of its fields:

| Code | Status | When |
|---|---|---|
| `SOURCE_UNKNOWN` | 422 | The index of the extensions does not list the source. |
| `SOURCE_LANGUAGE_MISMATCH` | 422 | The source does not publish in the language reported. |
| `ADDRESS_NOT_ON_SOURCE` | 422 | The address of the novel is on another site, or is not a path from the root of the site. |
| `EDITION_FULL` | 422 | The edition would hold more than 20,000 chapters. |
| `TOO_MANY_ATTEMPTS` | 429 | The member sent 1,000 reports, created 30 works or added 60,000 chapters within the hour. |
| `SERVICE_UNAVAILABLE` | 503 | The server could not read the index of the extensions yet. |

The messages are in English and French, in `i18n/catalog/messages*.properties`, and the app shows its own text for each code.

## Tests

`SheetControllerTest` holds the HTTP contract: the statuses, the answer and the validation of the fields. `SheetServiceTest` holds the report end to end on PostgreSQL: the creation of the work and the edition by a first report, the chapters a second member adds with the fields left alone, the fields the creator writes once every 6 hours, the work `joinWorkId` names and the page another work holds already, a delta and a complete list with a chapter listed late, the numbering and the decimals, the limit of the edition and the limits of the member, a variant of a site reported under its family, the lookup by family key and the event the copies of the members learn their ids from. `SheetSpoilerGateTest` holds the spoiler gate on an edition the reports filled, and `SheetValidatorTest` the source, the language, the family of a variant, the host of the cover, the addresses that would leave the site and the chapters left out for theirs. `EditionServiceTest` holds the creator who alone writes the fields, `SheetServiceTest` too the member who takes over an edition without a reporter and the language a variant corrects, `EditionChapterServiceTest` the chapters a report stores and the chapter lists of 200 editions in one statement, and `CatalogAddOnlyGateTest` that no route, repository call or statement of `catalog` deletes a chapter or an edition. `ExtensionIndexClientTest` reads the fixtures of `apps/api/src/test/resources/extensions`, a variant naming its family included, and `ExtensionIndexServiceTest` holds the cache, the digests and the last good copy.

In the app, `LinkWorkerTest` holds the lane: the ids written by address, the key and the language of a variant, the delta and the whole list, the order of the queue, the library novels a sign-in asks for, the wait after a refusal or a limit, and the paged list completed before a first report; `SheetRequestsTest` holds the fields cut to the limits, and `NovelViewModelTest` the server's rows shown before the site confirms them.
