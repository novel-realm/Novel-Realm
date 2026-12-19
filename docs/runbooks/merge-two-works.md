# Merge two works

This guide shows you how to merge two works of the catalogue that are the same book, such as a title imported twice under two names, through the API. A merge keeps one work, the kept work, and moves into it the editions of the other, the absorbed work, with their chapters and what the members hold of it. The absorbed id then leads to the kept work. No screen offers a merge and the API never suggests one: an administrator decides each merge and asks for it by hand. [The data model](../architecture/data.md#catalogue) explains works and editions.

## Before you start

The merge endpoint answers only to the accounts whose email `ADMIN_EMAILS` lists. Make yourself an administrator first: add your email to `ADMIN_EMAILS` in `.env`, comma-separated from the others, then recreate the API so that it reads the list, with `mise stack:up` in the development stack, which `mise stack:restart-api` would not do, or by deploying the running release again on the server, as [Rotate the secrets](rotate-the-secrets.md#before-you-start) shows. The list is compared without regard to case. Then sign in to get a token. In the development stack the API answers on http://localhost:8080; on the server, use `http://127.0.0.1:8080` from the server itself:

```bash
curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email": "admin@example.com", "password": "..."}'
# The answer holds a "token" field.
```

> [!WARNING]
> The API has no way to undo a merge: the row of the absorbed work is deleted, and the duplicates of the members are resolved for good. Take a backup first, `bash ~/novelrealm/tools/server/backup.sh` on the server or `mise db:backup` in the development stack, so that [Restore a backup](restore-a-backup.md) can bring the two works back.

## Choose the kept work

Find the two ids among the works whose title matches, then read each work. In the development stack, `docker compose exec postgres psql` reads the database; on the server, run the same command from `~/novelrealm` with `-p novelrealm` after `docker compose`:

```bash
docker compose exec postgres psql -U novelrealm -d novelrealm -c \
  "SELECT id, title, author FROM novels WHERE title ILIKE '%shadow%' ORDER BY id"
curl -s http://localhost:8080/api/novels/<id>/detail -H 'Authorization: Bearer <token>'
```

The detail of a work lists its editions. Choose as the kept work the one whose title, author, description, cover and status should stay, since the absorbed work gives only its editions, with their chapters. The editions of the kept work stay first, so the kept work's default edition, the one a new member of the library reads in, does not change.

## Merge

Call the endpoint with both ids:

```bash
curl -i -X POST http://localhost:8080/api/admin/works/merge \
  -H 'Authorization: Bearer <token>' \
  -H 'Content-Type: application/json' \
  -d '{"keptNovelId": 12, "absorbedNovelId": 34}'
```

The answer is `200 OK` with the merge as the log keeps it, such as `{"keptNovelId": 12, "absorbedNovelId": 34, "absorbedTitle": "Shadow Slave (2)", "mergedBy": 1, "mergedAt": "2026-12-14T10:00:00Z"}`. The merge runs in one transaction: it is done whole, or not at all.

Asking for the same merge again is safe: the API answers the merge already done, with the same body, and changes nothing. The other answers are the following:

| Status | Code | Meaning |
|---|---|---|
| `400` | `WORK_MERGE_SAME_WORK` | The two ids are the same work. |
| `400` | `VALIDATION_FAILED` | An id is missing or is not positive. |
| `403` | `ADMIN_ONLY` | The account is not in `ADMIN_EMAILS`. |
| `404` | `NOVEL_NOT_FOUND` | One of the two works does not exist. |
| `409` | `WORK_ABSORBED` | A merge already absorbed one of the two works into another work. Merge into the work it went to instead. |

## What the merge moves

Each part of the API moves what it holds of the absorbed work in the same transaction. When a member had something on both works and only one can stay, the following rules decide:

| Data | After the merge |
|---|---|
| Editions and chapters | They belong to the kept work, with their ids. The reading progress, favourites, passages, comments, reactions and quotes of a chapter stay on it, and so on its edition. |
| Library entries | A member who followed both keeps one entry: the one in whose edition they read more chapters, the kept work's on a tie, with its edition, status and date. |
| Shelves | The kept work sits on every shelf that held either work. |
| Reviews and ratings | A member who reviewed both keeps the review they changed last, or the kept work's review on a tie. The other review is deleted and its shared post is withdrawn. Existing replies survive. |
| Chapter list settings | A member who set a view for both keeps the kept work's. |
| Showcase of a profile | A member who showcased both keeps the kept work at its own place. |
| Posts and notifications | They name the kept work. |
| Messages | A shared book keeps the absorbed id, which leads to the kept work. |

Old links and messages still open the kept work. Reads and writes that identify the review follow the chain of merges, even if a merge completes while a write is waiting. A save with an obsolete `expectedReviewId` returns HTTP 409 and a deletion with an obsolete `reviewId` returns HTTP 404. Both leave the surviving review intact.

## Check the result

Read the absorbed id: the answer should be the kept work, with the editions of both.

```bash
curl -s http://localhost:8080/api/novels/34 -H 'Authorization: Bearer <token>'
```

The log of the merges is the table `work_merge` of the database. In the development stack, `docker compose exec postgres psql -U novelrealm -d novelrealm -c 'SELECT * FROM work_merge ORDER BY merged_at DESC'` lists them, the latest first; on the server, run the same command from `~/novelrealm` with `-p novelrealm` after `docker compose`. The API also writes `Work 34 merged into work 12 by user 1.` in its logs.
