---
status: proposed
date: 2026-12-30
decision-makers: the owner
---

# Freeze quotes when they are shared

## Context and problem statement

A reader might send a friend a card, publish a different version and then change the copy on their profile. Reading the latest design in all three places changes what the friend received and what the replies to the post discuss. Deleting the private quote can also lose the only link to the passage. [The server has no chapter text](0014-read-the-chapters-on-the-device-and-keep-the-community-on-the-server.md) from which to recover it.

## Considered options

- Keep reading the latest design and ask each client to draw it.
- Copy the card and the passage separately into each post and message.
- Keep a print of the passage and any rendered card, and let each place point to the version it needs.

## Decision outcome

Keep a print. The private quote selects the current print for the collection and profile. A publication or a direct quote message chooses its print once. The print keeps the words, chapter, book and passage hashes even for a plain quote. A rendered print includes the JPEG, recipe and optional source photo. A message linking to a post still follows the post's availability.

A spoiler mark protects the reader. It follows the source while it exists and keeps its last value afterwards. Every read checks the audience and spoiler rules of the post or conversation. The [reading gate](0004-gate-spoilers-by-reading-progress.md) also applies to its image.

Android 1.15 supplied only a design and sometimes a photo. After migration, the first rendered print for a quote fills in the missing image of the design it last saved, once. A post or a message that left with an earlier design keeps its words, since that print shows another card. The server preserves the designs for installed clients. It cannot restore an anchor that had already disappeared before migration.

### Consequences

- A friend sees the same card on a device with different fonts and can keep its style.
- A reply, pin or like survives removal of the private quote. A report can preserve the image the reader saw.
- Closing the account removes private copies. A print and its files remain while a post or message needs them.
- The server stores more images. Unattached uploads need time for the next request to arrive, and file cleanup must account for several prints sharing one image.

### Confirmation

`QuotePrintControllerIntegrationTest` covers concurrent saves, profile visibility, reports and cleanup. `QuotePrintControllerLegacyIntegrationTest` exercises Android 1.15 uploads. `QuotePrintControllerMessageIntegrationTest` checks messages and links to withdrawn posts. `QuotePrintMigrationGateTest` replays the migration twice over existing cards, plain quotes and messages.

## More information

See [Quotes and quote cards](../features/community.md#quotes-and-quote-cards), [Shared posts and quotes](../features/messaging.md#shared-posts-and-quotes) and [the data model](../architecture/data.md#discussion-and-passages).
