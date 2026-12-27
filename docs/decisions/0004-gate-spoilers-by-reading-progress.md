---
status: proposed
date: 2026-12-06
decision-makers: the owner
---

# Gate spoilers by reading progress

## Context and problem statement

What members write about a chapter can reveal what happens in it. The planning canvas of the first version set a strong rule for the passage features: never show the comments of an unread chapter. Inside the reader that rule holds by construction, since the comments of a chapter sit at its end. The social features took this writing out of the reader: posts about a chapter in the feed, comments and quotes on a member's profile, chapters and quotes shared in a direct message, and notifications. Each of these places needed the same answer to one question: may this viewer see this item about this chapter?

## Considered options

- A spoiler mark set by the author, and nothing else.
- A veil that falls on an item once enough members report it as a spoiler.
- One gate in the database that opens an item by the viewer's reading progress, tuned by a mode the viewer chooses.

## Decision outcome

One gate in the database can compare each chapter with the progress and library the viewer has synced. A mark cannot answer that question. The client handles the independent mark when it can reveal an item, and the server protects excerpts. [The spoiler gate](../features/reading.md#the-spoiler-gate) defines the rules for both.

### Consequences

- The feed, profiles, messages and notifications can use the same chapter decision.
- Changes on a device affect the decision only after sync.
- Changing the function requires a migration. Migration 50 separates marks from the chapter decision and adds an index for the read positions.
- A query that checks many chapters pays the cost of a lookup per item.

### Confirmation

`SpoilerRulesGateTest` runs the decision table against PostgreSQL. `SpoilerCatalogueGateTest` identifies new response types that carry words without declaring how they handle marks. Integration tests exercise the individual read paths.

## More information

The gate came with `db/migrations/2026-12-08_13_spoiler_gate.sql` and the author's mark on posts with `2026-12-08_12_post_spoiler.sql`, both committed on 2026-12-06. The automatic veil after reports, planned in the canvas, was never built. [Reading](../features/reading.md) describes the gate from the reader's side.
