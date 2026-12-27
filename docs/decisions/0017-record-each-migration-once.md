---
status: proposed
date: 2026-12-27
decision-makers: the owner
---

# Record each migration once

## Context and problem statement

[Record 0006](0006-write-the-schema-by-hand-with-replayable-migrations.md) relies on replaying every SQL file at each deployment. A file can be safe to retry on its own and still undo a later change. After migration 51, migration 33 rejects notices for followed members and allows only one recipient per reply. Even a successful replay can delete notices for hidden comments in migration 28 or briefly expose hidden replies between migrations 32 and 48.

## Considered options

- Keep replaying the directory and patch old files when they conflict with newer ones.
- Adopt a migration framework.
- Record each successful filename in PostgreSQL and run only missing files.

## Decision outcome

Record each successful filename in PostgreSQL. This amends the replay policy of record 0006 while keeping hand-written SQL, immutable migrations and the existing deployment tools.

The task holds one session advisory lock while it creates and checks `schema_migration`, runs missing files in name order and records each success. A database at migration 49 has no history and runs the directory once more. A fresh database starts with the names already covered by the init.

### Consequences

- Good, because later deployments leave newer checks, visibility rules and data intact.
- Good, because a backup carries the history of the schema it contains.
- Bad, because each new file also needs a line in the init.
- Bad, because a file can commit before its name is recorded. It must remain safe to retry after an interruption, including during a concurrent index build.

### Confirmation

`mise db:check-schema` compares the init with a database whose history is rebuilt from the files. The task tests cover repeat runs, failures, new files and restoring an older backup.

## More information

[The data model](../architecture/data.md#schema-and-migrations) explains how to add a migration. [Restore a backup](../runbooks/restore-a-backup.md) covers dumps from before the change.
