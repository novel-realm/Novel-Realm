---
status: proposed
date: 2026-12-04
decision-makers: the owner
---

# Publish events in memory and keep outboxes on the client

## Context and problem statement

The modules of the API react to facts that other modules own ([record 0001](0001-build-the-api-as-a-modular-monolith.md)): a reply in `discussion` lights the bell in `notification`, a follow in `social` writes a notice, and a direct message in `messaging` rings the devices of its recipient. Some of this work has to commit with the fact, such as a message and its notifications. Other work, such as a push through FCM or a server-sent event, has to wait for the commit, so that a fact rolled back rings nobody. The API runs as one instance on one server ([record 0010](0010-self-host-on-one-server.md)). The question was how reliable these events had to be, and where the reliability of what members send should live.

## Considered options

- The event publication registry of Spring Modulith, which stores each event in a table and replays it after a crash.
- A message broker between the modules.
- Spring application events in memory, with the delivery of what members send made reliable by outboxes in the app.

## Decision outcome

Chosen option: "Spring application events in memory, with outboxes in the app", because the facts that matter are written in the transaction of their cause. What follows the commit is a signal the clients can recover without.

A listener that has to commit with the fact is an `@EventListener` and runs in its transaction, as `NotificationListener` does, so that a message never exists without its notifications. A listener that has to wait is a `@TransactionalEventListener` that runs after the commit, as the push, the bell stream, the chapter stream and the messaging stream do. The API declares no `@ApplicationModuleListener` and keeps no publication registry: only `spring-modulith-api` ships, and `spring-modulith-core` and `spring-modulith-docs` serve the tests.

The app keeps what a member sends until the server holds it. `PostOutboxRepository` keeps the draft of a post and its images until the server stores the post under its `Idempotency-Key`. `MessageOutboxRepository` keeps messages across the death of the process and sends them again, each with its client ID, once the network is back.

### Consequences

- Good, because the API needs no event table, no broker and no replay job.
- Good, because a post or a message is neither lost nor stored twice when the network fails, since the server recognises a retry by its key.
- Bad, because a push or a server-sent event is lost if the API stops right after the commit, although the bell stays durable and the clients catch up later.
- Bad, because the streams reach only the clients connected to the instance that committed, which holds while the API runs as one instance.
- Bad, because a listener in the transaction makes the publisher wait for it and fail with it.

### Confirmation

The receipts of the server hold the idempotence: `social_post_receipt` for posts and the unique `(sender_id, client_id)` of `dm_message` for messages. `PostOutboxRepositoryTest` and `MessageOutboxRepositoryTest` cover the outboxes of the app, and `EventStreamGateTest` covers a stream on the real server.

## More information

The events between modules arrived on 2026-12-04, with the rebuilt discussion and notification modules, and the outboxes of the app on 2026-12-06. [The API and its modules](../architecture/api.md) lists the events, their publishers and their listeners; [The feed and members](../features/social.md) and [Direct messages](../features/messaging.md) describe the two outboxes.
