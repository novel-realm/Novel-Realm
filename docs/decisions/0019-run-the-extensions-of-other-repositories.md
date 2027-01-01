---
status: proposed
date: 2026-12-31
decision-makers: the owner
---

# Run the extensions of other repositories

## Context and problem statement

The app reads a handful of sites, which the owner writes and repairs alone ([record 0016](0016-ship-the-extensions-as-json-files-of-the-repository.md)). Readers ask for more sites than one person can maintain, and communities already maintain hundreds of them: LNReader's repository lists 394 extensions in JavaScript, and other projects have their own format. Mihon left the sites to outside repositories, which a reader adds by a link, and keeps the app as what runs them. The question was how Novel Realm runs the extensions of other projects without giving up what its readers already have: their library, their place in a novel, and a community that recognises the novel they read.

## Considered options

- Keep every site in the app, and add sites as files or as Kotlin.
- Translate the extensions of other projects into the files of the app.
- Run the extensions as they are, one engine per provider, in repositories the reader adds.

## Decision outcome

Chosen option: "run the extensions as they are, one engine per provider", because an extension that runs unchanged keeps receiving the repairs of the people who wrote it.

The app does not moderate the extensions: it runs them, with the tools, the pace and the settings their authors expect, as the app they were written for does. Each provider has an engine built on its official tools, a tool that several providers share exists once, and an accelerator is added only where a measure shows a slow step, and can be removed. LNReader comes first; the sites of the app become a provider of their own later, in Kotlin, and until then stay as they are.

A source is named after its repository and its extension, as in `lnreader:royalroad`, and its number on the phone comes from that name. The name never changes, a register maps the names an extension left behind, and an update only comes from the repository the extension was installed from. The same site read through two providers is therefore two sources, and a reader moves a novel from one to the other with the migration they know.

The behaviour a reader sees is Mihon's: a repository is added by its link, after a question; the updates are looked for when the app opens, at most once a day, counted on the tab and told by a notification; an extension its repository dropped is marked and keeps working; a broken one shows its error and leaves the others alone. When a site asks whether the visitor is a person, the app shows its page, then goes on by itself; what the app does ahead of the reader, such as preparing the next chapter, never brings that page over what they read.

The server accepts the novels of every source. A novel read on a personal server, such as Komga, is saved with the account and stays out of the community.

### Consequences

- Good, because a reader opens hundreds of sites that the project neither writes nor repairs.
- Good, because nothing moves in the library of a reader who adds no repository.
- Good, because a new provider is a new engine behind the same interface, with the same pages and the same updates.
- Bad, because the app runs code its owner did not review. An extension reaches the network and its own storage, never the account, but nothing keeps it from the other sites or from the home network of the reader, as in Mihon.
- Bad, because some extensions are broken or slow by the fault of their site or their author, and the reader sees it in Novel Realm.
- Bad, because the app must allow plain http, which some sites still need: the code, no longer the system, refuses it for everything that is not the site of an extension.
- Bad, because the engine and its libraries make the app heavier.

### Confirmation

The tests of `core/data/extension` hold the names, the repositories, the installation, the updates and the engine on recorded programs; `SourceKeyValidatorTest` holds the names on the server.

## More information

The owner settled the eighteen questions of the system on 2026-12-31. [Extension repositories](../features/extension-repositories.md) explains the parts and how to add an engine, [Explore](../features/explore.md) the screens, and [Security](../architecture/security.md) what each client of the network may reach. Revisit when the sites of the app move to a provider of their own, and if an extension is found to abuse what it can reach.
