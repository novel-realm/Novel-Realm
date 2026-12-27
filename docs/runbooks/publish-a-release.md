# Publish a release

This guide shows you how to publish a release of the app, the API and the web site, follow it to the server, deploy a release again or go back to an earlier one, and make older apps update. [Releases and deployment](../operations/deployment.md) explains what each job does.

## Before you start

The deployment is set up as [Set up the deployment](set-up-the-deployment.md) describes, and the changes to release are merged into `main` with a green `CI result`. To see which version the release will take, run `mise release:next` on an up-to-date `main` with its tags fetched: it prints the version that the bump `auto` would choose.

Measure the release on the phone before you publish it: `mise app:bench` installs it, runs the opening and scrolling journeys and fails when one exceeds its budget or regresses on the last release, as [The check before a release](../../apps/mobile/README.md#the-check-before-a-release) describes. A journey that fails gets a Perfetto trace before any fix.

## Start a release

To publish a release, follow these steps on GitHub:

1. Open Actions, then Release, then Run workflow.
2. Keep the branch `main` and pick the bump: `auto` reads the commits since the last tag, and `patch`, `minor` or `major` force it.
3. Open the run. The summary of the job "Version and notes" shows the version and its notes.
4. Wait for the image builds and "GitHub release". When the app changed, "Signed APK" also runs and the release carries `novel-realm-<version>.apk` and its `.sha256`. Otherwise the notes link to the current app release.
5. Follow the job "Deploy", which runs on the server. Its log ends with `Deployed v<version>.`

Once it is deployed, an app older than the advertised APK shows the update dialog the next time it starts, as [The update prompt of the app](../operations/deployment.md#the-update-prompt-of-the-app) describes.

## Deploy again or go back

> [!WARNING]
> Before manually deploying a tag that predates `schema_migration`, [restore its matching backup](restore-a-backup.md) with the newer restore task. That tag runs its own migration task, which replays every file. Going back across migration 50 requires the backup taken immediately before the upgrade.

To deploy a release again, or an earlier one to go back, open Actions, then Deploy, then Run workflow, with the tag of the release, such as `v1.4.0`. The workflow checks out the deployment script from the requested tag. Use it when the server clone still runs a script that predates separate app versions. With the updated script, the following command also reads the app version from the tagged API image:

```bash
bash ~/novelrealm/tools/server/deploy.sh v1.4.0
```

`~/novelrealm/.deployed` names the release that runs. Going back does not undo the migrations of the newer release; when the data has to go back too, [Restore a backup](restore-a-backup.md) restores the one the deployment took first. Going back across the move to PostgreSQL 18 starts the former release on the PostgreSQL 16 volume, as it was at the upgrade: [Upgrade PostgreSQL](upgrade-postgresql.md#go-back-to-postgresql-16) says what that leaves behind.

When a deployment fails, the script puts the backup of the database back and starts the previous release again by itself. When it says that the site stays closed, follow [After a failed deployment](restore-a-backup.md#after-a-failed-deployment). It has nothing to go back to when no release was recorded yet, and it then says so; to start a release by hand, run the following from `~/novelrealm` on the server, with its tag, image version and the app version named in its release notes, and add `--profile tunnel` after `-p novelrealm` when the `.env` holds a tunnel token:

```bash
git fetch --tags origin
git checkout --detach v1.4.0
NOVELREALM_VERSION=1.4.0 NOVELREALM_APP_VERSION=1.4.0 docker compose -p novelrealm -f docker-compose.yml -f docker-compose.release.yml up -d --no-build
```

`docker compose -p novelrealm logs api`, from the same folder, shows what the API that runs says, and `db/backups/failed-deployment.log` why the release that failed did not answer.

## Raise the minimum app version

When a release breaks the older apps, make them update before they go on:

1. On the server, set `APP_MINIMUM_VERSION` in `~/novelrealm/.env` to the oldest version that still works, such as `1.5.0`. Choose a published app version at or below the APK this deployment advertises.
2. Deploy the running release again, so that Compose recreates the API with the new value: run the Deploy workflow with the tag of `~/novelrealm/.deployed`, or run `bash ~/novelrealm/tools/server/deploy.sh "$(cat ~/novelrealm/.deployed)"` on the server.
3. On the server, run `curl -s http://127.0.0.1/api/releases/latest`. The answer should carry the new `minimumVersion`.

An older app then shows a dialog it cannot put off. Emptying `APP_MINIMUM_VERSION` and deploying again turns the requirement off.

## Check the release

Check that `~/novelrealm/.deployed` names the deployed tag. Call `GET /api/releases/latest` and open its `notesUrl`. That page should carry the APK named by `apkUrl` and its checksum. For a server-only release, the app version and both URLs should still match the previous app release.
