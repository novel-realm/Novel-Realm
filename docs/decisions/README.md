# Decision records

A decision record explains one choice that shaped Novel Realm: the context that called for it, the options weighed, the option chosen and what it costs. The records follow [MADR 4.0.0](https://adr.github.io/madr/) in its minimal form, with sentence-case headings, and each one fits on a screen. They hold the reasons that code cannot state. The reviewer rules `comments-explain-difficulty` and `web-comments-explain-difficulty` send here the reason a comment would otherwise carry, and a principle that no check holds yet is explained here rather than in a guide.

A record is named `NNNN-title-with-dashes.md`, with the next free number and a title that states the decision as an imperative phrase, and starts from [the template](template.md). Numbers are never reused, and a gap is never filled. The front matter gives the status, the date of the decision and who made it; a record written after the fact takes the date the history of the repository shows for the decision. A record is born `proposed`, and only the owner moves it to `accepted` or `rejected`. An accepted record changes only for a typo or a link: a decision reversed later gets a record of its own, and the old one becomes `superseded by NNNN`, links to its successor and stays.

The following table lists the records:

| Record | Status | Date |
|---|---|---|
| [0001 Build the API as a modular monolith](0001-build-the-api-as-a-modular-monolith.md) | proposed | 2026-12-04 |
| [0002 Generate both clients from the OpenAPI contract](0002-generate-both-clients-from-the-openapi-contract.md) | proposed | 2026-12-04 |
| [0003 Anchor passages by block index and text hash](0003-anchor-passages-by-block-index-and-text-hash.md) | proposed | 2026-08-02 |
| [0004 Gate spoilers by reading progress](0004-gate-spoilers-by-reading-progress.md) | proposed | 2026-12-06 |
| [0005 Keep a local copy of the novels of one source](0005-keep-a-local-copy-of-the-novels-of-one-source.md) | proposed | 2026-08-25 |
| [0006 Write the schema by hand with replayable migrations](0006-write-the-schema-by-hand-with-replayable-migrations.md) | proposed | 2026-06-04 |
| [0007 Keep sessions alive with sliding tokens](0007-keep-sessions-alive-with-sliding-tokens.md) | proposed | 2026-07-23 |
| [0008 Grant admin rights by an email allow-list](0008-grant-admin-rights-by-an-email-allow-list.md) | proposed | 2026-08-25 |
| [0009 Publish events in memory and keep outboxes on the client](0009-publish-events-in-memory-and-keep-outboxes-on-the-client.md) | proposed | 2026-12-04 |
| [0010 Self-host on one server](0010-self-host-on-one-server.md) | proposed | 2026-12-04 |
| [0011 Distribute the app outside the Play Store](0011-distribute-the-app-outside-the-play-store.md) | proposed | 2026-12-04 |
| [0012 Build the Android app on Mihon](0012-build-the-android-app-on-mihon.md) | proposed | 2026-07-24 |
| [0013 Organise the documentation by subject](0013-organise-the-documentation-by-subject.md) | proposed | 2026-12-06 |
| [0014 Read the chapters on the device and keep the community on the server](0014-read-the-chapters-on-the-device-and-keep-the-community-on-the-server.md) | proposed | 2026-12-13 |
| [0015 Publish a work in one edition per source and merge works by hand](0015-publish-a-work-in-one-edition-per-source-and-merge-works-by-hand.md) | proposed | 2026-12-14 |
| [0016 Ship the extensions as JSON files of the repository](0016-ship-the-extensions-as-json-files-of-the-repository.md) | proposed | 2026-12-14 |
| [0017 Record each migration once](0017-record-each-migration-once.md) | proposed | 2026-12-27 |
| [0018 Freeze quotes when they are shared](0018-freeze-quotes-when-they-are-shared.md) | proposed | 2026-12-30 |
| [0019 Run the extensions of other repositories](0019-run-the-extensions-of-other-repositories.md) | proposed | 2026-12-31 |

The guides that these decisions shape are listed in [Novel Realm documentation](../README.md).
