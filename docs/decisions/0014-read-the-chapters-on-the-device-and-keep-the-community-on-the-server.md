---
status: proposed
date: 2026-12-13
decision-makers: the owner
---

# Read the chapters on the device and keep the community on the server

## Context and problem statement

Since [record 0005](0005-keep-a-local-copy-of-the-novels-of-one-source.md), the API mirrors one site, chikari.moe, and the app reads every chapter from the server. The catalogue is then as wide as that one site, the server stores the text of every chapter it mirrors, and every request to the site leaves from the address of one server, which the site can slow down or block. [Mihon](https://github.com/mihonapp/mihon), on which the app is built ([record 0012](0012-build-the-android-app-on-mihon.md)), reads each site from the phone through its extensions and keeps no server at all. Novel Realm, however, lives on what members share around a book: reviews, comments on passages, quotes, libraries others can see. The question was where a chapter is read, and what the server still has to keep for the community to work.

## Decision drivers

- A catalogue of any site and any language, without a change of the server.
- No text of a third-party site stored on the server, and no single address reading the sites for everyone.
- Shared ids for the novels and chapters that reviews, passages, progress and libraries hang on.
- The behaviour of Mihon, which the readers of the app already know.

## Considered options

- Keep the mirror on the server, and add a source to the ingestion for each new site.
- Read on the device exactly as Mihon does, with a library kept on the phone and no server for the books.
- Read on the device as Mihon does, the server keeping the social data, the libraries, the progress, and the sheets and chapter rows the app reports.

## Decision outcome

Chosen option: "read on the device as Mihon does, the server keeping the community", because it opens the catalogue to every site an extension describes while every novel still gets the ids the social features need.

The phone reads the sites through the sources of the app, built from the files of `extensions/` ([record 0016](0016-ship-the-extensions-as-json-files-of-the-repository.md)), and the server never contacts a site for a member. The first use of a novel read on a site, its first chapter opened, its addition to the library, a rating, a comment or a favourite, reports its sheet and its chapters with `POST /api/sheets`, which answers the work, the edition and the ids of the chapters, as [Sheet reports](../features/sheets.md) explains. A report adds and never removes, within limits per call, per edition and per member. The update of the library asks the server first, `POST /api/library/news`, and reads on their sites only the editions no member checked within the hour, as [Library](../features/library.md) explains. A comment, a reaction or a quote on a chapter the server holds no text for keeps the anchor the app computed: the hashes of its block and of the blocks around it, and the excerpt the app cut, as [Reading](../features/reading.md#passage-anchors) explains.

The ingestion of chikari.moe and the text it stored stay until the switch, a later step that purges that text once the installed apps read every chapter from the sites and no anchor the app sends has differed from the server's for several days. The web site reads its chapters from the server and is left out of this change, which the owner accepted.

> [!NOTE]
> Once accepted, this record supersedes the parts of earlier records it contradicts. In [record 0005](0005-keep-a-local-copy-of-the-novels-of-one-source.md), the server's copy is no longer where members read, and reading no longer keeps working while a site is down; the ingestion it describes stays until the switch. In [record 0003](0003-anchor-passages-by-block-index-and-text-hash.md), the server no longer places every anchor on its own text: on a chapter read on its site, the app computes the anchor, which also holds the hashes of the neighbouring blocks and an excerpt, and the server keeps it as sent. Those records are left as they are.

### Consequences

- Good, because a new site, in any language, is a file of the repository and needs no change of the server.
- Good, because the server holds no text of the sites members read, and each site sees its readers' phones rather than one server.
- Good, because every novel read gets the server ids that the reviews, the passages, the progress and the libraries hang on.
- Bad, because a chapter reads only while its site answers, or from the cache and the downloads of the phone.
- Bad, because the server trusts what members report: it bounds the reports, but cannot check an anchor on a chapter it has no text for.
- Bad, because the same book on two sites is two works until an administrator merges them, as [record 0015](0015-publish-a-work-in-one-edition-per-source-and-merge-works-by-hand.md) explains.
- Bad, because the web site, which reads its chapters from the server, stops working for the books members report.

### Confirmation

`SheetServiceTest` and `SheetReportRepositoryTest` hold the report on both sides, `SiteFirstChapterTextTest` the text read from the site first, `LibraryNewsServiceTest` and `LibraryRefreshRepositoryTest` the update that asks the server first, and `PassageAnchorServiceTest` the anchors kept as the app sent them.

## More information

The owner chose this model on 2026-12-13 and answered the open points on 2026-12-14, among them the moments of a first use. The work ran in three milestones of lots, merged into the tree on 2026-12-14. [Explore](../features/explore.md), [Extensions](../features/extensions.md), [Sheet reports](../features/sheets.md), [Library](../features/library.md), [Migration](../features/migration.md) and [Reading](../features/reading.md) describe what it shaped. Revisit at the switch, which needs a record of its own to supersede records 0005 and 0003 for good.
