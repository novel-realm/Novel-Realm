---
status: proposed
date: 2026-06-04
decision-makers: the owner
---

# Write the schema by hand with replayable migrations

[Record 0017](0017-record-each-migration-once.md) amends the replay policy.

## Context and problem statement

The API maps its tables with Spring Data JPA, and Hibernate can create and alter them from the entities. The planning canvas of the first version named Flyway for the migrations. When the project restarted on 2026-06-04, it put the whole schema in one SQL file, `db/init/01_init.sql`, which PostgreSQL plays once, when it creates an empty data volume. The first migration, on 2026-08-02, met databases already filled, which the init never touches again. The question was how a change reaches a database in service without letting the entities decide the schema.

## Considered options

- Let Hibernate create and update the tables (`ddl-auto: update`).
- Adopt Flyway or Liquibase, with versioned migrations applied when the API starts.
- Keep the schema in hand-written SQL: the init for an empty database, and dated migrations that a task replays on a database in service.

## Decision outcome

Chosen option: "hand-written SQL with replayable migrations", because the schema stays plain SQL that a reviewer reads, and a migration applies with no new dependency and no table of applied versions.

`spring.jpa.hibernate.ddl-auto` is `none`, so Hibernate only maps the tables. `db/init/01_init.sql` creates the whole schema of an empty database. `db/migrations/` holds one dated file per change for a database in service. Each has no effect the second time it runs (`IF NOT EXISTS`, `CREATE OR REPLACE`, or a `WHERE` that matches only the rows not yet changed). `mise db:migrate` takes a backup, then plays every migration in the order of their names, and only the missing ones take effect; a deployment plays them with the same script. A structural change therefore lands twice, as a migration and in the init, and `mise db:check-schema` builds a throwaway database from each path and compares them.

### Consequences

- Good, because the schema is reviewed as SQL, comments included, and no change of an entity alters a table by surprise.
- Good, because a deployment applies the migrations with no tool beyond `psql`, after the backup it takes first ([record 0010](0010-self-host-on-one-server.md)).
- Bad, because every structural change is written twice, and only `mise db:check-schema` notices the two paths drifting apart.
- Bad, because nothing records which migrations a database has played: idempotence replaces a version table, and a migration that is not idempotent breaks the next run.
- Bad, because a migration once applied can never be corrected, not even its comments, since databases in service have played it.

### Confirmation

The reviewer rule `backend-sql-reviewed` keeps `ddl-auto` at `none`, and `backend-sql-semantics` and `backend-migrations-idempotent` judge each migration. The Weaver check `change-scan` refuses a change to an applied migration (rule `applied-migrations-frozen`) and lists every change of the schema for the owner (rule `schema-changes-flagged`).

## More information

`db/init/01_init.sql` and `ddl-auto: none` date from 2026-06-04, and the first migrations from 2026-08-02. [The data model](../architecture/data.md#schema-and-migrations) describes the schema and its migrations.
