# Novel Realm documentation

The following drawing shows the Android app as a reader meets it: its five tabs and the screens that open full screen above them.

![Five phone outlines, one per tab of the Android app: Library, Recents, Explore, Feed and Profile, each listing what it holds. Arrows lead from Library and Recents to the reader, from Explore and Feed to the novel page, from Profile to the settings, and from the novel page to the reader.](assets/diagrams/product-tour.excalidraw.svg)

The app has five tabs, in this order. **Bibliothèque** (Library) holds the shelves you name, counts the unread chapters on each cover, filters by reading status and continues a novel where you stopped. **Récents** (Recents) holds **Nouveautés** (Updates), the new chapters of your novels to mark read or download, and **Historique** (History), the chapters you read, to resume. **Explorer** (Explore) reads the novel sites you add, as Mihon does: the sources of your extensions, the popular and latest novels of each with its own search and filters, a search across your sources, and the extensions to add or remove. **Fil** (Feed) shows posts about what members read, from the members you follow or the whole community, and opens the composer and your direct messages. **Profil** (Profile), whose icon is your avatar, shows your favourite novels, followers and follows, quotes, reviews and reading stats, and opens the settings.

Other screens open full screen above the tabs. **Bibliothèque** and **Récents** lead to the reader, **Explorer** and **Fil** to the page of a novel, and **Profil** to the settings. The page of a novel shows its synopsis, chapters and reviews, adds it to your library and opens a chapter in the reader. In the reader you comment on passages, react and make quotes. [Navigation](design/navigation.md) maps every screen and where it opens from.

This folder explains how Novel Realm is built and how it runs: the architecture of the API and of its two clients, each feature from the screen to the database, the design system, the configuration and deployment of a server, the procedures of an operator and the decisions behind the code. The [README](../README.md) of the repository says what the project does and how to start it, and the READMEs of [the API](../apps/api/README.md), [the Android app](../apps/mobile/README.md) and [the web site](../apps/web/README.md) give the commands of each application.

The guides are grouped in folders by subject, and each guide is of one type: a tutorial takes you through a first task from start to finish, a how-to guide reaches one goal with exact steps, a reference describes something you look up, and an explanation says how a part works and why. The tables below give the type of every guide. The folder `assets/diagrams/` holds the illustrations of the product drawn in Excalidraw, such as the drawing above. Two more folders appear with their first file: `assets/screenshots/`, for the screenshots of the app, and `audits/`, where the `milestone-audit` workflow of `.agents/skills/` writes the audit of each milestone. The decision record [Organise the documentation by subject](decisions/0013-organise-the-documentation-by-subject.md) explains this layout, its names and its drawings.

## Find your way

To discover the project, read [System overview](architecture/overview.md) first: it places Novel Realm among the services it relies on and names the containers that run it. The [Glossary](architecture/glossary.md) then maps the words of the interface to the names of the code, and the guides of [Features](#features) follow what a reader does down to the tables that keep it.

To contribute, follow [Get started with Novel Realm](contributing/getting-started.md), which takes a fresh clone to a novel read in the app and the checks run. Read next the architecture guide of the part you change, then [Add an endpoint](contributing/add-an-endpoint.md), which carries one change through the API, its contract and both clients. The [decision records](decisions/README.md) say why the code has the shape it has.

To operate a server, read [Configuration](operations/configuration.md) and [Releases and deployment](operations/deployment.md) to learn how the stack is set up and shipped. The [Runbooks](#runbooks) then give each procedure of an operator with its exact commands, from the first setup of a server to the restore of a backup.

## Architecture

The architecture guides explain how the code is organised, from the system as a whole down to the layers of each client. The following table lists them:

| Guide | What it covers | Type |
|---|---|---|
| [System overview](architecture/overview.md) | The system among the services it relies on, its containers and its quality goals | Explanation |
| [The API and its modules](architecture/api.md) | The modules and libraries of the API, the graph of their dependencies, events, streams of server-sent events, HTTP caching, scheduled work and gate tests | Explanation |
| [The API contract](architecture/contract.md) | The OpenAPI contract, how it is produced, the two clients generated from it and the check of breaking changes | Explanation |
| [The data model](architecture/data.md) | The schema and its migrations, the tables each module writes and one entity-relationship diagram per domain | Reference |
| [Security and privacy](architecture/security.md) | Sessions and tokens, administrators, sign-in limits, privacy and blocking, reports and moderation, uploads | Explanation |
| [The Android app](architecture/mobile.md) | The layers and features of the app, its shared core and reading database, its dependency container, offline use and cache, the data of each account | Explanation |
| [The web site](architecture/web.md) | The layers and folders of the web site, the path from the contract to a screen, the routes | Explanation |
| [Glossary](architecture/glossary.md) | The terms of the domain, their French labels in the interface and their names in the code | Reference |

## Features

The feature guides follow one part of the product end to end, through the app, the web site, the API and the database. The following table lists them:

| Guide | What it covers | Type |
|---|---|---|
| [Reading](features/reading.md) | Chapters and blocks, progress and its sync, passage anchors, the spoiler gate, offline chapters, reader settings | Explanation |
| [The library](features/library.md) | The library on the phone and its shelves, the server's entries and categories, Updates and new chapters, the update of the library, the Recents tab | Explanation |
| [Comments, reviews and quotes](features/community.md) | Comments under a chapter and on a passage, reactions, votes, mentions, GIFs, reviews, quotes and quote cards | Explanation |
| [The feed and members](features/social.md) | Posts and the feed, replies, follows and suggestions, public profiles, media, the post outbox | Explanation |
| [Direct messages](features/messaging.md) | Conversations and requests, sending and the outbox, sharing a post or a quote, the messaging stream, settings and reports | Explanation |
| [Administration](features/administration.md) | The admin space of the web site: its pages and what they count, the reading kept by day, the cases, the decisions, their log and their mail, the duplicated works | Explanation |
| [Notifications](features/notifications.md) | The bell, social notices, push notifications, live badges, the catch-up of the app, preferences | Explanation |
| [Novel ingestion](features/ingestion.md) | How novels were mirrored from chikari.moe until the local-first rebuild removed it, and the source the app still reads | Explanation |
| [Explore](features/explore.md) | The Sources, Extensions and Migrate tabs, the browse of a source and its filters, the global search, the page of a novel read on its site and its report to the server | Explanation |
| [Migration](features/migration.md) | The move of a novel of the library to another source: the target sources, the search of the candidates on the device, the options of Mihon and the move of the entry on the server | Explanation |
| [Extensions](features/extensions.md) | The site and theme files of `extensions/`, their index and how the app refreshes it, the sources of the app: Chikari, Wattpad, Archive of Our Own, Royal Road, NovelBin and NovelFrance | Explanation |
| [Extension repositories](features/extension-repositories.md) | The repositories a member adds by a link, the fixed names of their sources, the installation and the updates of an extension, the engine that runs those of LNReader, and how to add an engine | Explanation |
| [Sheet reports](features/sheets.md) | How the app tells the server what it read on a source: the report of a sheet and its chapters, the lookup of known novels, the server copy of the index of the extensions | Explanation |
| [Sync](features/sync.md) | The exchange that keeps a member's library on the server and their other devices, the custom covers, the chapter lists by edition and the locators of novels and chapters, and how the phone runs it | Explanation |

## Design

The design guides describe how both clients look and how the screens of the app connect. The following table lists them:

| Guide | What it covers | Type |
|---|---|---|
| [Design system](design/design-system.md) | Colour, type, space, shape, movement and touch, the Nr kit of the app by family, the ambience of the reader, the debug catalogue | Explanation |
| [Navigation](design/navigation.md) | The five tabs of the app, the screens above the shell and the deep links | Reference |

## Operations

The operations guides describe the stack an operator runs and how a release reaches it. The following table lists them:

| Guide | What it covers | Type |
|---|---|---|
| [Configuration](operations/configuration.md) | Services, ports, Compose files, volumes, every variable, the settings of the API and of the ingestion, the builds of both clients, the tunnel, tooling and known pitfalls | Reference |
| [Releases and deployment](operations/deployment.md) | What a release does, the deployment topology, the update prompt of the app, backups, rollback and migrations | Explanation |
| [Continuous integration](operations/ci.md) | The workflows, their jobs and triggers, and what the owner sets on GitHub | Reference |

## Runbooks

The runbooks are the procedures of an operator, each one a sequence of commands to run in order. The following table lists them:

| Guide | What it covers | Type |
|---|---|---|
| [Set up the deployment](runbooks/set-up-the-deployment.md) | Prepare GitHub once, then a server, with `mise release:setup` and `mise server:install` | How-to guide |
| [Publish a release](runbooks/publish-a-release.md) | Start a release, follow it, deploy again or go back, raise the minimum version of the app | How-to guide |
| [Restore a backup](runbooks/restore-a-backup.md) | Restore the database and the uploads from a backup | How-to guide |
| [Upgrade PostgreSQL](runbooks/upgrade-postgresql.md) | Move the database from PostgreSQL 16 to 18, on the server and in the development stack, and go back | How-to guide |
| [Move to a new server](runbooks/move-to-a-new-server.md) | Move the deployment, its data and its runner to another server | How-to guide |
| [Rotate the secrets](runbooks/rotate-the-secrets.md) | Replace each secret of `.env` and of GitHub, and what each replacement breaks | How-to guide |
| [Merge two works](runbooks/merge-two-works.md) | Merge two works of the catalogue that are the same book, through the API | How-to guide |

## Decisions

A decision record explains one choice that shapes the code: its context, the options weighed and the consequences accepted. The following table lists the index of the records and their template:

| Guide | What it covers | Type |
|---|---|---|
| [Decision records](decisions/README.md) | Every record with its status and date, and how a status moves | Reference |
| [Template](decisions/template.md) | The front matter and the headings a record fills | Template |

## Contributing

The contributing guides take you through your first steps in the repository and through its most common change. The following table lists them:

| Guide | What it covers | Type |
|---|---|---|
| [Get started with Novel Realm](contributing/getting-started.md) | From a fresh clone to a novel read in the app, then the checks run | Tutorial |
| [Add an endpoint](contributing/add-an-endpoint.md) | Add an endpoint to a module of the API and call it from the app and the web site | How-to guide |
