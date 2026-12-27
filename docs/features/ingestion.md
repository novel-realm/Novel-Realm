# Novel ingestion

> [!IMPORTANT]
> The local-first rebuild removed the ingestion from the API: the members' sheet reports are now the only way novels and chapters enter the catalogue, as [Sheet reports](sheets.md) explains. This page keeps the description of chikari.moe, which the source of the app reads, and records what the ingestion wrote into the tables, whose columns stay until a later migration drops them.

Novel Realm fills its catalogue from [chikari.moe](https://chikari.moe), through the public JSON API of that site. The ingestion runs inside the API, as a scheduled job and as admin endpoints, with no separate worker, no scraper and no extra dependency. A scheduled run, at 03:00 every day by default, first discovers the titles the database does not hold yet, then updates the chapters of the titles it already holds. An administrator can also import one title at once, follow the import live or start a full run by hand, from the admin page of the web site (`apps/web/src/features/ingestion`). Every step is idempotent, so that a run interrupted halfway is picked up by the next one. A source that fails never brings the API down: the failure is logged, and the next run tries again.

> [!NOTE]
> Novel Realm ships no content of its own. The ingestion mirrors a third-party source that the operator chooses to connect: respect its terms and the rights of authors, as the [README](../../README.md) of the repository says.

This page explains how the ingestion works and how it is built. [Record 0005](../decisions/0005-keep-a-local-copy-of-the-novels-of-one-source.md) explains why the catalogue is a local copy of one source, while its settings, its endpoints and the guide to run it went with the module.

## The source

chikari.moe is a SvelteKit site with a JSON API. It hosts both webtoons (`/api/series/*`, images) and light novels in text (`/api/novels/*`). Novel Realm is a reader of text novels, so it reads the `/api/novels/*` family only. The following table gives the four requests the ingestion makes:

| Need | Request | What the ingestion reads |
|---|---|---|
| The catalogue | `GET /api/series?type=novel&offset=N&limit=N&sort=added` | `items[]` (id, slug, title, status, cover, NSFW flag, chapter count, last chapter date), `total` |
| One novel | `GET /api/novels/<slug>` | stable numeric `id`, title, description, cover, status, `is_nsfw`, `chapter_count`, `latest_number`, `last_chapter_at`, `genres[]`, `authors[]` with their role |
| Its chapters | `GET /api/novels/<slug>/chapters?offset=N&limit=100` | `items[]` with `number` and `title`, `total` |
| One chapter | `GET /api/novels/<slug>/chapters/<number>/read` | `body` (the text), `title`, `locked` |

A few facts of this API shape the design. A novel has a stable numeric `id` and a `slug`, which together with the name of the source make a clean key to update it. The detail of a novel carries three freshness signals, `chapter_count`, `latest_number` and `last_chapter_at`: when none of them moved, nothing changed, and the ingestion can tell so without fetching a single chapter. Some chapters are `locked`, premium or time-limited, and their body is withheld. Chapter numbers come as floats, which in practice are integers, with rare exceptions such as `1.5`. Since it is someone else's site, the ingestion waits between chapters, sends the User-Agent of a browser and backs off on errors.

## Addresses

The ingestion names a novel and its chapters as the Chikari source of the app does, so that a page the app reports and a page the ingestion stored meet on one edition. The address of a novel is the path of its page, `/novels/<slug>`, and that of a chapter is `/novels/<slug>/<number>`, with the number as the site writes it, without trailing zeros: `2.00` becomes `2`, and `2.50` becomes `2.5`. `SourcePort.novelAddress` and `SourcePort.chapterAddress` give them, so that the form stays with the adapter of the source. An edition stored already keeps its address, and the migration `2026-12-14_21_works_and_editions.sql` gave this form to the editions and chapters of chikari stored before.

The ingestion stays the authority on the chapters of the works it imports, edition by edition. A member who reads such a novel on its site and reports it adds no chapter, numbers nothing and leaves the freshness signals alone, which maintenance reads to decide whether a novel changed, as [Sheet reports](sheets.md) explains. A page of the source the ingestion has not imported, such as an adult novel its discovery leaves out, takes its chapters from the reports, and so does a novel members reported with its chapters before the ingestion adopted it: the ingestion then writes the fields of the work and stores none of its chapters.

## How a run works

A run starts from the schedule or from an administrator, and takes a lock so that two runs never overlap. It discovers unknown titles first, then maintains the titles already stored, while single imports go through the same queue. The following flowchart shows a run:

```mermaid
flowchart TD
  accTitle: A run of the ingestion
  accDescr: The cron or the sync endpoint starts a run that is skipped when the advisory lock is held. Otherwise discovery imports unknown titles, then maintenance compares the freshness signals of each stored title and fetches the new chapters of those that changed. The admin import goes through the single-thread queue to the same import of one title.
  trigger["Cron (03:00) or POST /api/admin/ingestion/sync"] --> lock{"Advisory lock free?"}
  lock -- no --> skip["Run skipped, logged"]
  lock -- yes --> discover["Discovery: import unknown titles, up to discovery-cap"]
  discover --> maintain["Maintenance: for each stored title, compare the freshness signals"]
  maintain -- unchanged --> touch["Record the sync date only"]
  maintain -- changed --> pull["Fetch the chapters above the highest stored number"]
  admin["POST /api/admin/ingestion/novels/{slug}"] --> queue["Single-thread ingestion queue"]
  queue --> import["Import one title: every missing chapter"]
  discover --> import
```

> [!IMPORTANT]
> In the Docker stack the scheduled run is off: `docker-compose.yml` passes `INGESTION_ENABLED=false` unless `.env` says otherwise. The admin endpoints work either way. An API started outside Docker uses the default of `application.yml`, which is `true`.

## Discovery

Discovery walks the catalogue of the source sorted by `added`, the most recently added first, page after page of `catalog-page-size` titles. It skips the titles marked NSFW when `skip-nsfw` is on, skips the titles already stored, matched by source and source id, and imports the others until it has added `discovery-cap` titles in this run. If the catalogue does not answer, discovery stops for this run.

There is no cursor to keep between runs. Since the titles already stored are skipped, each run reaches further into the catalogue than the previous one. A fresh database is therefore filled in waves, `discovery-cap` titles a night, until the whole catalogue is mirrored; after that, each run only picks up the titles added to the source since the last one.

`discovery-cap` is the throughput of the mirror. A high value catches up faster but crawls the source harder and grows the database faster, since a full mirror of the text catalogue weighs several gigabytes of text.

## The import of a title

An import, whether it comes from discovery or from the admin endpoint, takes the following steps:

1. It fetches the detail of the novel and stores it. An existing novel with the same source and source id is updated. Otherwise, the work a member reported from the same page of chikari.moe, as [Sheet reports](sheets.md) explains, is adopted: it receives the identity of the source, so that the novel stays one work whichever came first. Its edition receives the chapters of the ingestion when the reports stored none there; otherwise its chapters stay those the reports number, the import stores none, and records neither the freshness nor the check of that edition, and maintenance only refreshes the fields of the work. The import takes the lock of the page that reports take, so that a report and the import agree on who stores the chapters. Otherwise, an older novel with the same slug and no source at all, stored before this ingestion existed, is adopted the same way. Otherwise a novel is created under the slug of the source. When another title already holds that slug, the novel takes it suffixed with `-chikari` (then `-chikari-2` and so on), since the slug is unique and appears in the URLs of the reader. It then records the edition of the source, in English, which an adopted novel takes over from its `legacy` edition, as [The data model](../architecture/data.md#catalogue) explains.
2. On creation it links the genres, reusing a genre of the same name or creating it. The author is the first one whose role is `author`, else the first one listed, else `Inconnu`, since the column is mandatory. A status with a word that starts with `complet` or `finish`, or the word `end` or `ended`, becomes `COMPLETED`; any other, such as `suspended`, becomes `ONGOING`.
3. It records the three freshness signals at once, on the novel and on its edition, so that an import interrupted later still leaves consistent signals behind.
4. It lists the chapters by pages of 100 and, for each chapter not stored yet, fetches its body and saves it in the edition of the source with its address, then waits `delay-ms`. A locked or empty chapter is not saved, so that a later import tries it again. A chapter whose number is not an integer is skipped and logged, because `chapters.chapter_number` is an integer that the reader, the progress and a unique constraint rely on. A chapter without a title is stored with a blank title, which each client names by its number in its own language.
5. At the end it records the signals again with the date of the sync, announces the chapters it stored and logs its counters: chapters added, locked or empty, decimal and failed.

Each chapter is saved in its own transaction, on purpose. A crash at chapter 1,800 of 3,000 leaves 1,799 chapters stored, and the next import resumes from there. A single transaction around thousands of chapters would hold a long write and lose everything at the first error.

## Maintenance

For each stored novel of the source, maintenance fetches the detail once. When the three freshness signals are unchanged, it records the date of the check and moves on, without a single chapter request. Otherwise it fetches the chapters whose number is above the highest number stored, refreshes the fields of the novel (title, author, description, cover, status and NSFW flag) and its signals, and announces the chapters it stored. The genres are left as they are.

Each novel is handled in its own error boundary: a title that fails is logged and counted, and the run goes on with the next one. Maintenance only looks above the highest stored chapter, so a chapter that was locked below that number comes back only through an import of the title from the admin endpoint, which checks every missing chapter.

## New chapters reach the readers

Once an import or a maintenance is done with a novel, it hands the numbers of the chapters it stored to the catalogue (`ChapterCatalogService.announceAdded`). The catalogue publishes one `ChaptersAddedEvent` for the novel when it held chapters before the run, so that the first import of a novel announces nothing. The notifications then write one `NEW_CHAPTER` line for each reader whose library entry is `READING` or `PLAN_TO_READ` and who turned the automatic update of the library on, which counts the chapters of the run and opens the first of them. They ring the phones of these readers at normal priority, as [Notifications](notifications.md#the-bell) explains. An announcement that fails is logged and fails neither the novel nor the run, since the chapters stay stored. The chapters stored by a run that was cut short before the end of the novel are not announced.

## Robustness

The ingestion treats the source as unreliable and keeps its own failures away from the rest of the API. A request to the source has a connect timeout of 5 seconds and a read timeout of 15 seconds. A response `429` or `5xx`, or a network error, is retried up to `max-retries` times, after 1, 2, 4 seconds and so on, capped at 10 seconds. Beyond that the source is reported unavailable for that request, and only that title or chapter is given up for this run.

The scheduled run is handed to the thread of the ingestion, so that the scheduler of the API stays free for the heartbeat of the streams and the other jobs during the hours of a run. It is wrapped in a last error boundary, so that no exception ever escapes from it.

The scheduled run and the manual full run take a PostgreSQL advisory lock (`pg_try_advisory_lock`) on a dedicated connection. When the lock is held, by another instance of the API or by a run already going, the new run is skipped, not queued, which needs no table and no extra library. Admin imports, manual full runs and the scheduled run execute on a single background thread with a queue of 50 tasks. Two of them never run at once, and a run asked for while another goes waits its turn. When the queue is full, the scheduled run is skipped and logged. An admin import takes the same advisory lock, and while another run holds it, the import is skipped, logged and removed from the queue.

## Admin endpoints

The three endpoints answer `401` to an unauthenticated call, like the rest of the API. They require a valid session and an email listed in `ADMIN_EMAILS`; any other member gets `403`. [Record 0008](../decisions/0008-grant-admin-rights-by-an-email-allow-list.md) explains this allow-list, and [Security and privacy](../architecture/security.md#administrators) how it is checked. The following table gives the endpoints:

| Request | Answer | What it does |
|---|---|---|
| `POST /api/admin/ingestion/novels/{slug}` | `202 Accepted`, or `503` when 50 tasks already wait | Queues the import of one title. The slug is the one of the source URL, `https://chikari.moe/novels/<slug>/`. NSFW titles are imported too, since `skip-nsfw` only applies to discovery. |
| `GET /api/admin/ingestion/status` | `200` | The import running now, with its phase (`fetching-detail`, `listing-chapters`, `downloading`, `finishing`), the chapters done, total and skipped and the imports waiting in the queue. |
| `POST /api/admin/ingestion/sync` | `202 Accepted`, or `503` when 50 tasks already wait | Queues a full run, discovery then maintenance. It is skipped if a run already holds the lock. |

The endpoints answer `202` at once and the work goes on in the background, because an import of 3,000 chapters at 500 ms each takes about 25 minutes, far beyond any HTTP timeout. The two `POST` answers have the shape `{"accepted": true, "source": "chikari", "target": "<slug or full-sync>", "message": "..."}`. The progress lives in memory only: a restart of the API forgets it, along with the imports that were waiting.

## What is not stored

The ingestion keeps on each novel and chapter what it needs to find them again at the source and to tell whether they changed. That is the source and its ids, the three freshness signals, the date of the last sync and the NSFW flag, and for a chapter its number at the source and whether it is locked. [The data model](../architecture/data.md#catalogue) describes these columns. Some data of the source is deliberately left out. Its ratings and view counts are not stored, because Novel Realm computes its own ratings from its reviews and two sources of truth would confuse readers. The cover thumbhash, the language and the volume are not stored either.
