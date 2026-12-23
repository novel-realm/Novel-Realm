---
status: proposed
date: 2026-12-14
decision-makers: the owner
---

# Ship the extensions as JSON files of the repository

## Context and problem statement

Reading on the device ([record 0014](0014-read-the-chapters-on-the-device-and-keep-the-community-on-the-server.md)) needs a description of each site: where its lists, its novels, its chapters and their text are, and how to clean that text. Mihon installs one APK per source from repositories such as keiyoushi's, which runs code from outside the app and asks the reader to install, trust and update each one. LNReader downloads JavaScript plugins, and its code shows sources that return an empty chapter when anything fails. The sites themselves repeat a few templates: of the 224 Madara sites of keiyoushi, 47 % need only constants and 67 % constants plus a few named behaviours, and LNReader's 158 sources run on 13 templates. The question was in what form the app receives the description of a site, and from where it receives a fix when a site changes.

## Considered options

- One APK per source, installed by the reader, as Mihon and keiyoushi do.
- Plugins in JavaScript, downloaded and run by the app, as LNReader does.
- Sources written in Kotlin inside the app, a new site or a fix shipping with a release.
- An engine in the app, ported from Mihon and keiyoushi, fed by one JSON file per theme and per site, kept in the folder `extensions/` of the repository and downloaded from GitHub.

## Decision outcome

Chosen option: "an engine in the app fed by JSON files of the repository", because most sites differ from their theme by a few values, and a file that holds values runs no code.

The engine keeps the shape of Mihon's source API, and keiyoushi's `KeiSource` and Madara classes are ported to it, the values a keiyoushi site sets in Kotlin coming from its JSON file. A theme file gives the defaults of a template and a site file what it changes in them; a site that no theme describes names a Kotlin class of the app. Every file carries its `schema`, its `revision` and `minAppEngine`, the oldest engine that has the Kotlin it needs, and the index lists each file with its revision and the sha256 of its bytes. The behaviours a file may name form a closed list in the engine, which a new behaviour joins with an app release once three sites need it. The app downloads the index and the files it lacks from the raw files of the `main` branch, keeps them, and falls back on the copy bundled in its APK; the API reads the same index, kept an hour, to accept the source of a report. Adding a site to the app is instant and its updates are silent, with no installation and no prompt. The folder depends on nothing outside it, and the app finds it through one build setting and the API through one property, so that it can move to a repository of its own; the owner keeps it in this repository while the project is small.

### Consequences

- Good, because a fix to a site that a theme describes is a new revision of one file, which every app receives without a release.
- Good, because a file runs no code, so the worst it can do is read its own site wrongly, and it is reviewed like any change of the repository.
- Good, because the reader never installs, trusts or updates a source.
- Bad, because a site that the themes and the named behaviours cannot describe needs Kotlin in the app, and waits for a release, as does each fix of the Kotlin that reads it.
- Bad, because the public repository lists the sites the app can read.
- Bad, because GitHub serves every app: while it cannot be reached, the app and the API keep their last copies, and a new site waits.
- Bad, because no validator of the folder runs as a check of the repository yet: `node extensions/build-index.mjs --check` and the test `ExtensionsFolderGateTest` are what holds it. Since 2026-12-17 the CI of novel-realm/extensions runs the first on every change.

### Confirmation

`ExtensionsFolderGateTest` decodes every file of the folder as the app does and checks the index, `ExtensionIndexRepositoryTest` the download and the fallbacks of the app, `ExtensionIndexClientTest` and `ExtensionIndexServiceTest` the copy of the API, and the Madara tests the ported engine on recorded pages.

## More information

The owner chose the JSON files and the repository on 2026-12-13, then on 2026-12-14 the raw files of `main` and the folder `extensions/` at the root. [Extensions](../features/extensions.md) explains the folder, the engine and the sources, [the README of novel-realm/extensions](https://github.com/novel-realm/extensions#readme) how to change a file, and [Configuration](../operations/configuration.md) the settings of the index. On 2026-12-17 the owner moved the folder to the repository novel-realm/extensions, which checks it with `build-index.mjs --check` and which this one pins as the submodule `extensions/`, so that a fix of a site no longer touches the repository of the app. Revisit when a site needs a behaviour the closed list refuses.
