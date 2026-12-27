# Restore a backup

This guide shows you how to restore the database and the uploaded images from a backup, on the server or in the development stack, and how to keep copies of the backups off the server. A backup is two files of `db/backups/` with the same stamp: `novelrealm_<stamp>.dump`, a `pg_dump` of the database in the custom format, and `uploads_<stamp>.tar.gz`, the uploads folder of the API. [Releases and deployment](../operations/deployment.md#backups) explains when the backups are taken.

## Before you start

Restoring overwrites the current database: everything written since the backup is lost. Keep the `postgres` container running and stop application writes during the restore. The `api` container is needed for the uploads step. On the server, work in an SSH session with a terminal, since the restore asks you to type a word, and from the folder of the deployment, `~/novelrealm`.

## Choose a backup

On the server, `ls -lt ~/novelrealm/db/backups/` lists the backups, the most recent first; in the development stack, `mise db:backups` does the same. The stamp reads `YYYY-MM-DD_HHMMSS`. The daily backup runs at 03:17, and every deployment takes one once the site is closed, before it changes anything.

To keep the current state as well, take a backup of it before you restore: `bash ~/novelrealm/tools/server/backup.sh` on the server, or `mise db:backup` in the development stack.

> [!WARNING]
> For a manual rollback to a release that predates `schema_migration`, restore the matching backup first. The older deployment task replays every migration it ships. To go back across migration 50, keep the previous API out of service until you restore the backup taken immediately before that migration.

## Restore the database

The command below uses the tag checked out in `~/novelrealm`. The restore task of a release before migration history replaces only objects named in the dump, so a dump from migration 49 would leave the newer `schema_migration` table in place. When such a tag is checked out, wait for the deployment job to finish and check that `git status --short` is clean. Run `git checkout --detach <newer-tag>` with the tag of the attempted upgrade that added migration history. This selects the newer restore task without starting the API.

To restore the database on the server, follow these steps:

1. From `~/novelrealm`, run `bash tools/tasks/db/restore db/backups/novelrealm_<stamp>.dump`.
2. Type `restore` when it asks. The task decodes the entire dump with `pg_restore` before changing the database. It then drops and recreates the `public` schema and loads the dump in one transaction. If reading the dump or executing the SQL fails, the original schema stays in place.
3. Read the last line. You should see `Restored from db/backups/novelrealm_<stamp>.dump`.

For a rollback, [deploy the release matching the backup](publish-a-release.md#deploy-again-or-go-back) after the restore succeeds. The deployment checks out that release and starts its images. Keep traffic closed until you have checked the restored data and uploads.

In the development stack, `mise db:restore db/backups/novelrealm_<stamp>.dump` runs the same task.

Only the restored dump determines the migration history. A dump from migration 49 removes the newer `schema_migration` table along with any other newer objects. To upgrade that backup, run the target deployment or `mise db:migrate` in development before starting the target API. The first run on a database without history applies every file once. A dump with history resumes with the missing files.

## Restore the uploads

From `~/novelrealm` on the server, or from the root of the clone in the development stack, run the following command with the same stamp:

```bash
docker compose -p novelrealm exec -T api tar -xzf - -C /app < db/backups/uploads_<stamp>.tar.gz
```

The archive puts back every file it holds in `/app/uploads`, overwriting the files of the same name. On the server, `tar` runs as the user of the API image, so the files it writes belong to that user, whoever owned them in the archive. It does not delete the files uploaded after the backup: no row of the restored database names them any more, so no screen shows them, and they stay on the volume until someone removes them by hand.

## After a failed deployment

A deployment that fails puts the backup back and starts the previous release by itself, as [Rollback and migrations](../operations/deployment.md#rollback-and-migrations) explains. The steps below are for a job that ended with `the site stays closed`: the backup could not be put back, and nothing runs but the database. Follow them on the server, from `~/novelrealm`:

1. Read why the restore failed, in the log of the job or in the output of the script, and settle it, such as a full disk.
2. Restore the dump that the message names, as [Restore the database](#restore-the-database) shows. The clone still holds the tag that failed, whose restore task suits that dump.
3. Start the previous release with `bash tools/server/deploy.sh "$(cat .deployed)"`. You should see `Deployed` followed by its tag, and the app loads its library again.

`db/backups/failed-deployment.log` holds the log of the API that did not answer. It may name members, so read it on the server and copy none of it into an issue.

## Copy the backups off the server

The backups sit on the disk of the server, so a disk that dies takes them with it. From your machine, copy the latest pair from time to time, for instance with `scp`:

```bash
scp "<host>:novelrealm/db/backups/novelrealm_<stamp>.dump" "<host>:novelrealm/db/backups/uploads_<stamp>.tar.gz" .
```

The dump holds every account, so keep the copies somewhere as private as the server. To restore one of them on another server, copy it into that server's `~/novelrealm/db/backups/` and follow the steps above.

## Check the restore

Sign in to the app with an account of the backup: its library, its progress and its images should be as they were at the stamp.
