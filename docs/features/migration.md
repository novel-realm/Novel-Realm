# Migration

The migration moves a novel of the library to another source, as Mihon's migration does: the member picks the target sources, the app searches them on the device for the same novel by its title and its alternative titles, shows each match beside the novel, and then moves the entry of the library, with the chapters read and the shelves, to the match, on the rows of the phone. This page explains the screens of the app, the search on the device and the move. [Explore](explore.md) describes the tab the migration starts from, and [Sheet reports](sheets.md) the report the match goes through afterwards.

> [!NOTE]
> The move needs nothing from the server. The match joins the work of the old novel on the server later, when its first sheet report carries `joinWorkId`, so that the new site becomes an edition of the same work rather than a new one.

## Where it starts

The **Migrer** (Migrate) tab of Explorer, `MigrateSourcesPanel` in `feature/explore/migratesources`, lists the sources the library reads its novels through, with the count of novels of each, as Mihon's tab does: the app remembers whether to sort by name or count and in which direction. Sources marked **Non installé** (Not installed) come first in ascending order and last in descending order. They include missing or unreadable sites and sources whose repository extension was removed or failed to load. A source opens `MigrateNovelsScreen` in `feature/explore/migratenovels`, the novels of the library read through it, to select; a tap on a cover opens the novel. The list follows the library counts as novels move from one source to another. The page of a novel of the library offers **Migrer** in its menu, and the selection of the library offers it in its bar, before **Retirer de la bibliothèque**. All three lead to the choice of the target sources with the novels chosen.

## The target sources

`MigrationConfigScreen` in `feature/explore/migrationconfig` is Mihon's choice of the target sources. It lists the sources of the added extensions in the enabled languages, those hidden by hand included, but not those the [content filter](explore.md) leaves out, as Mihon loads no extension its content filter leaves out: those selected first, in the order the member drags them to, then the others by name. A first migration selects the pinned sources, or every visible source when none is pinned; the next ones start from the sources chosen last. The bar selects all of them or none, and its menu the visible or the pinned ones. `SourcePreferences` in `core/preference/settings` keeps the choice under Mihon's preference keys, and `CandidateRepository.chosenSources` reads it for the manual search and for the list alike: with no source selected, both search nowhere, as in Mihon.

**Continuer** opens the search of a single novel by hand, or for several novels the sheet of Mihon's options, `MigrationOptionsSheet`: the data to carry (the chapters read, the shelves, the custom cover and the notes), words added to every search, hiding the novels without a match or without newer chapters, and the two slower options, the deep search and the match furthest ahead.

## The search on the device

The candidates are found on the device, with no suggestion from the server and no alternative title kept there. `CandidateRepository` in `core/data/migration/search` reads alternative titles from the original source when available. A built-in site can supply them even if the member never added it. A repository extension must be installed. The app then searches each target source with `SmartSearchEngine`, a port of Mihon's smart search. The regular search asks the title and each alternative title; the deep search asks the cleaned title, its longest words and its first words, then each cleaned alternative title, keeping the letters of a title in another script. A result scores the normalized Levenshtein similarity of its title to the closest of ours, the best one at 0.4 or above wins, and when one query brings a single result that result is taken. The very edition migrated is never its own match, whichever language variant of its site finds it.

`MigrationListScreen` in `feature/explore/migrationlist` searches the novels one after the other, the target sources in their order, the first source to find the novel winning; with the match furthest ahead, it searches five sources at a time and keeps the match with the highest chapter number. Each row shows the novel and its match, with the count of chapters, the source and the latest number. A row can **Rechercher manuellement** (Search manually), which opens `MigrateSearchScreen` in `feature/explore/migratesearch`: the global search on the target sources in their order, asking the title of the novel, whose pick, by a tap, becomes the match of the row, while a long press opens the page of the novel. A source with results moves ahead of those without, each result shows the library badge as soon as its novel joins the library, and the same words searched again ask only the sites that failed. Opened for a single novel, from its page, the pick opens the dialog of one migration. The bar migrates or copies every match, after a confirmation; a row can migrate or copy at once, or **Ne pas migrer** (Don't migrate). The list closes once it is empty, and a novel whose move failed stays with the reason.

Automatic matching uses the hidden site check alone, from reading alternative titles to fetching the details and chapters of candidates. A manual search across the target sources also leaves a failed check in the source row. Tapping the source name or the arrow beside it opens the same query on that site alone, where the [verification page can open automatically](../architecture/mobile.md#the-shared-core). When the search started from a migration list, tapping a novel closes both searches and returns directly to that list with the match on the original row. For a single migration, tapping a novel opens the migration dialog. A long press opens the novel for inspection.

## The dialog of one migration

`MigrateDialogScreen` in `feature/explore/migratedialog` is Mihon's `MigrateMangaDialog`: the data to carry, then **Migrer** (Migrate), **Copier** (Copy) or **Ouvrir le roman** (Open novel). Its route names the novel of the library and the target, and it opens over the screen that asks for it. From the manual search, **Ouvrir le roman** opens the target, and the page of the target takes the place of the search once the novel moved. From the duplicate that Explorer, the page of a novel and the History warn of, the member already has the target before them: no search opens, **Ouvrir le roman** opens the novel of the library, and the screen under the dialog stays once the novel moved, as in Mihon. The custom cover and the notes have a box only when the novel has them. The choice is kept for the next migration, in this dialog and in the sheet of the list. A move the site refuses leaves the dialog open with the reason, and a dialog closed while the novel moves lets the move end.

## The move

When the member migrates or copies the whole list, the app reads each target's chapters again using only the hidden check. If the check succeeds, the move continues. If it fails, the original stays in the library, the row shows the reason and the app proceeds to the next novel. The list stays open with the failed rows. Migrating or copying one novel from its row can open the verification page immediately and resume after the member passes the check.

`MigrateNovelUseCase` in `core/data/migration/migrate` moves one novel, a port of Mihon's `MigrateMangaUseCase`. It first reads the chapters of the match from its site: a list the site did not give whole refuses the move with "The whole chapter list of this novel could not be read", and the old novel stays as it was, since the marks could not be carried to chapters that are missing. Then it carries the marks by number with `ChapterNumberMatch`, as Mihon does: every chapter of the match up to the highest chapter read is read, and a bookmark follows its chapter. It puts the match on the shelves of the old novel when the shelves are chosen, gives it the custom cover and the notes of the old novel when they are chosen and the old novel has some, and adds it to the library with the date the old novel was added, or now for a copy. A move takes the old novel out of the library and writes where it went, the family of the match's site and its address, which the sync carries to the other devices. The link lane then reports the match to the server; its first report reads that record on the old novel and sends the work of the old novel as `joinWorkId`. The following diagram shows a migration of one novel:

```mermaid
sequenceDiagram
  accTitle: The migration of one novel
  accDescr: The app reads the chapters of the match from its site, carries the marks and the shelves on the phone, writes where the old novel went, then reports the match to the server, which adds it to the work of the old novel.
  participant App
  participant Site as Site of the match
  participant Api as API
  App->>Site: the details and the whole chapter list of the match
  App->>App: marks by number, shelves, the match in the library, the old novel moved
  App->>Api: POST /api/sheets, the sheet of the match with joinWorkId
  Api-->>App: the edition of the match in the work of the old novel
```

| Data | Carried |
|---|---|
| The entry of the library and its display of the chapter list | Always; the old entry stays with a copy |
| The shelves of the novel | When the shelves are chosen |
| The read and bookmarked chapters | When the chapters are chosen, by chapter number |
| The custom cover | When the cover is chosen; the old novel keeps it too |
| The notes | When the notes are chosen; the old novel keeps them too |
| Comments, reviews, quotes and posts | Never: they stay with their work, which a move joins |

## What stays on the device

The data the app keys by the old novel stays with it, as the safe default: the chapters downloaded, the positions in the chapters and the history of the device. A copy keeps the old entry with all of them; a move leaves them to the old novel, which the member opens again from its page.
