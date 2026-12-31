# Releases and deployment

Each release tags the API and web images. When the Android app changes, the same tag also carries its signed APK. The owner starts Release on GitHub, and the self-hosted runner deploys the published release. This page explains how a release travels from the workflow to the server and to the phones, and what happens when a deployment fails. The procedures live in the runbooks: [Set up the deployment](../runbooks/set-up-the-deployment.md) once, then [Publish a release](../runbooks/publish-a-release.md) each time; [Self-host on one server](../decisions/0010-self-host-on-one-server.md) and [Distribute the app outside the Play Store](../decisions/0011-distribute-the-app-outside-the-play-store.md) record why it works this way.

## What a release does

The following diagram shows the path of a release, from the owner's click to the new images running on the server:

```mermaid
flowchart LR
  accTitle: The path of a release
  accDescr: The owner runs the Release workflow, which computes the next version and its notes, builds a signed APK if the app changed and pushes the API and web images to GHCR, then creates the tag and the GitHub release. The server then deploys it: it closes the site, takes a backup, runs the migrations and starts the API, then opens the site once the API answers; when a step fails, the backup is put back and the previous release starts again.
  owner(["Owner runs the workflow"]) --> version["Next version and notes"]
  version -- "App changed" --> apk["Signed APK"]
  version --> images["API and web images on GHCR"]
  apk --> release["Tag and GitHub release"]
  images --> release
  release --> deploy["Deploy on the server"]
  deploy --> close["Site closed"]
  close --> backup["Backup"]
  backup --> migrate["Migrations and new API"]
  migrate --> probe{"API answers?"}
  probe -- "yes" --> open["Site open again"]
  probe -- "no" --> rollback["Backup put back, previous release started again"]
```

The workflow is `.github/workflows/release.yml`, and each of its steps is a mise task or a script of the repository, which runs the same way by hand. It starts only on `main`, one release at a time, and a release in progress is never cancelled.

The first job computes the version with `mise release:next`, from the Conventional Commits since the last tag `vX.Y.Z`: a breaking change (`feat!:` or a `BREAKING CHANGE:` footer) bumps the major, a `feat` the minor and anything else the patch, unless the owner forces the bump when starting the workflow. The notes list the breaking changes, features, fixes and performance changes, and the summary of the job shows them. The first release followed 1.2.0, the last APK distributed by hand.

The version job runs `mise release:app-version <version>` on a full checkout. It checks reachable release tags from highest to lowest version for a published GitHub release with the uploaded asset `novel-realm-<version>.apk`. It compares that tag's tree to the commit being released. The comparison covers the main and release source sets (including the committed baseline and startup profiles), the Android build configuration, Gradle wrapper, catalog and app lockfile, R8 rules and APK packaging task. It includes `apps/api/openapi.json` because `generateApiClient` reads that file to generate Kotlin sources for the app. Tests, benchmarks, documentation and Markdown are outside the comparison. The first release builds an APK, as does a release for which the previous APK or comparison cannot be verified.

The image jobs run on every release. When the shipped inputs changed, the APK job runs alongside them. `mise app:release <version>` builds the APK, signed with the release key held in the secrets of the repository, as `novel-realm-<version>.apk` with its SHA-256; the version reaches Gradle as a property, as [The Android app build](configuration.md#the-android-app-build) explains, so each release installs over the previous one. The task then copies the baseline profile Gradle compiled into the APK at `assets/art-profile/baseline.prof` and signs it again with the same key: Android 15 compiles the app from it at install, so an APK installed from the release page or by the update prompt does not run interpreted until the phone's overnight compilation. The images of the API and the web site are pushed to GHCR as `ghcr.io/novel-realm/novel-realm-api` and `novel-realm-web`, tagged with the version and `latest`, and built without the layer cache of CI so that a published image holds only what this run built.

Once the builds succeed, the workflow tags their commit and publishes the release notes. An app release attaches the APK and its checksum. A server-only release links to the app version that remains current. Nothing is committed: the version lives in the tag alone, and the reviewer rule `workflows-no-bot-commits` lets `release.yml` alone publish. The last job calls `.github/workflows/deploy.yml`, which runs on the runner of the server, labelled `novelrealm`, in the GitHub environment `production`, one deployment at a time.

The runner calls `tools/server/deploy.sh` with the server tag and the selected app version. A manual Deploy takes just the server tag. For releases using separate versions, the script reads the app version from the pulled API image label `com.novelrealm.app-version`. Earlier releases shipped an APK under their own tag. The script pulls the images of the release and moves the clone of the server to the tag while the former release still answers. It then closes the site: it stops the tunnel, the web site and the API, so that nobody writes any more. Behind closed doors, it backs up the database and the uploads, moves the data to a new PostgreSQL major when the release brings one, runs the migrations of `db/migrations`, hands the uploads over to the user of the API image and starts the API alone. Once the API answers, it opens the web site, checks that it relays the API, and opens the tunnel last. The stack runs over `docker-compose.release.yml`, which uses the images of the release and restarts every service after a reboot. The app therefore finds no server for as long as the backup, the migrations and the start of the API take; it goes on reading what the phone holds and synchronises afterwards. [Rollback and migrations](#rollback-and-migrations) describes what happens when a step fails.

The API image runs as the user `novelrealm` (uid 10001) rather than root, and the image gives that user its uploads folder, which a new `uploads_data` volume copies with its owner. Earlier images ran as root, so the folders of an existing volume belong to root, and the API of a newer image could not add an image there: uploads would fail with a 500. Before the API starts, `deploy.sh` therefore runs `chown -R novelrealm:novelrealm /app/uploads` as root in a one-shot container of the new API image (`docker compose run --rm --no-deps --user root --entrypoint chown api`). It does so at every deployment, which changes nothing on a volume already handed over, and a failure there starts the previous release again like any failed start. Going back to an image that runs as root needs nothing, since root writes to a folder of any owner. A stack started by hand on such a volume, with `mise stack:prod` for instance, skips that step: `docker compose -p novelrealm run --rm --no-deps --user root --entrypoint chown api -R novelrealm:novelrealm /app/uploads` hands the volume over.

## The deployment

The following diagram shows where each part of a release runs once it is deployed, in the notation of [System overview](../architecture/overview.md):

```mermaid
flowchart LR
  accTitle: Deployment of Novel Realm
  accDescr: The owner runs the Release workflow on GitHub Actions, which pushes the images to GHCR and the APK to GitHub Releases. On the server, the self-hosted runner takes the Deploy job, pulls the images and starts the Compose project, where nginx relays to the API, the API uses PostgreSQL and cloudflared connects the API to Cloudflare. A daily cron job backs the database up. The Android app reaches the API through Cloudflare and downloads its updates from GitHub Releases.
  owner(["Owner<br>[Person]<br>Starts a release"])
  subgraph github["GitHub [External system]"]
    actions["GitHub Actions<br>[Hosted runners]<br>Builds the release"]
    ghcr["GHCR<br>[Container registry]<br>API and web images"]
    releases["GitHub Releases<br>[Release pages]<br>APK and notes"]
  end
  subgraph host["Server [Docker Engine]"]
    runner["Self-hosted runner<br>[~/actions-runner-novelrealm]<br>Runs deploy.sh"]
    subgraph stack["Compose project novelrealm in ~/novelrealm"]
      web["web<br>[Container: nginx]<br>Serves the site"]
      api["api<br>[Container: Spring Boot]<br>Serves the contract"]
      db[("postgres<br>[Container: PostgreSQL 18]<br>The database")]
      tunnel["cloudflared<br>[Container]<br>Outbound tunnel"]
    end
    cron["Daily backup<br>[cron at 03:17]<br>Writes db/backups/"]
  end
  cloudflare["Cloudflare<br>[External system]<br>HTTPS and the tunnel"]
  app["Android app<br>[Container: Kotlin, Compose]<br>Reads and discusses"]
  owner -- "Runs Release" --> actions
  actions -- "Pushes images" --> ghcr
  actions -- "Publishes the APK" --> releases
  runner -- "Takes the Deploy job [HTTPS]" --> actions
  runner -- "Pulls images [HTTPS]" --> ghcr
  web -- "Relays /api/ and /uploads/ [HTTP]" --> api
  api -- "Reads and writes [JDBC]" --> db
  tunnel -- "Forwards to api:8080 [HTTP]" --> api
  tunnel -- "Holds a connection [outbound]" --> cloudflare
  cron -- "pg_dump and tar" --> db
  app -- "Calls the API [HTTPS]" --> cloudflare
  app -- "Downloads updates [HTTPS]" --> releases
  classDef person stroke-width:3px
  classDef container stroke-width:2px
  classDef external stroke-dasharray:6 4
  class owner person
  class runner,web,api,db,tunnel,cron,app container
  class actions,ghcr,releases,cloudflare external
```

The deployment is the clone `~/novelrealm` that `mise server:install` sets up, and its `.env`, its backups and the record of the deployed release, `~/novelrealm/.deployed`, stay there from one release to the next. The runner lives beside it in `~/actions-runner-novelrealm` and runs as a service of a user of the `docker` group; it holds an outbound connection to GitHub, so the server opens no port for it. The images are public on GHCR, so the server pulls them without a login, although the Deploy job logs in to keep working if the packages turn private. The tunnel starts with the stack when the `.env` holds its token, and [Configuration](configuration.md#the-cloudflare-tunnel) describes it.

## The update prompt of the app

On Android, **About** shows the installed version and the UTC day it was built, formatted with the member’s date preference. A tap on the version copies the version, Android version and device model. **What’s new** opens the GitHub tag of that installed version. Development builds omit the date and release link. The Discord and GitHub buttons use the project links from the web release page.

The app asks the API which Android release it serves, through `GET /api/releases/latest`, when it starts and when it comes back to the screen: at most every three hours, and at once if the last check failed or if **À propos** (about) still shows the result of a check. **Rechercher une mise à jour** (check for an update) asks whenever the member wants. The endpoint is open without a session, so an app too old to sign in still learns that it has to update. Compose passes the server version in `NOVELREALM_VERSION` and the app version in `NOVELREALM_APP_VERSION`. The API returns the app version and links to its APK and release notes. A server-only release therefore leaves the update offer unchanged. Deployments that supply only the server version continue to advertise that version. A development stack has no version and advertises no release, and a development build of the app, `dev`, never asks.

The following diagram shows what happens between the app, the API and GitHub when a newer release exists:

```mermaid
sequenceDiagram
  accTitle: The update prompt of the app
  accDescr: At its start and when it comes back to the screen, the app asks the API for the latest release. When that release is newer than the app, the app shows a dialog; on Mettre à jour it downloads the APK from GitHub Releases without the session token and hands it to the Android installer, which checks the signature. Otherwise the app shows nothing.
  actor reader as Reader
  participant app as Android app
  participant api as API
  participant github as GitHub Releases
  participant installer as Android installer
  app->>api: GET /api/releases/latest
  api-->>app: version, apkUrl, notesUrl, minimumVersion
  alt the release is newer than the app
    app->>reader: Dialog, required below minimumVersion
    reader->>app: Mettre à jour
    app->>github: GET apkUrl, without the session token
    github-->>app: The APK of the release
    app->>installer: Hands over the APK
    installer->>installer: Checks the signature of the installed app
  else no release, a dev build or up to date
    app->>app: Shows nothing
  end
```

When the release is newer than the app, the dialog offers three choices. **Nouveautés** opens the page of the release on GitHub. **Plus tard** hides this release until the next one, which the app remembers on the device (`core/data/release/ReleaseStore.kt`); it stops a check still running, and the download, during which it stays available. **Mettre à jour** downloads the APK into the cache of the app, through a client that carries no session token, then hands it to the installer of Android. A complete APK of the same release already in the cache is not downloaded again; a damaged one is. The first time, Android asks the user to allow the app to install apps, and the installer then checks that the APK carries the signature of the installed app.

When the server sets `APP_MINIMUM_VERSION` and the app is older, the dialog is titled **Mise à jour requise** and offers no **Plus tard**. A failed check the member did not ask for stays silent, so the app works without the server's answer. The code lives in `module/release` on the API side and in `app/update` and `core/data/release` in the app; [Publish a release](../runbooks/publish-a-release.md#raise-the-minimum-app-version) says when to raise the minimum.

## Backups

Cron runs `tools/server/backup.sh` every day at 03:17, a job that `tools/server/setup.sh` writes into the crontab of the user. The script runs the same task as `mise db:backup`: a `pg_dump` of the database in the custom format, compressed and restorable one table at a time, and a `tar` of the uploads, both stamped with the date into `~/novelrealm/db/backups/`. It then removes the backups older than 14 days, or `BACKUP_KEEP_DAYS`, and appends its output to `db/backups/backup.log`.

Every deployment also takes a backup once the site is closed, when the database runs, so it holds everything written until then, and a failed deployment puts it back. All of these backups sit on the disk of the server, so a disk that dies takes them with it; [Restore a backup](../runbooks/restore-a-backup.md) says how to copy them elsewhere and how to bring one back.

## Rollback and migrations

> [!WARNING]
> Migration 50 removes the four-argument `spoiler_open`, `social_review_open` and `social_post.review_gate`. If the images of a release before it start against the migrated database, the session probe can still pass while the feed, profile comments, passage anchors, rating summaries, notifications and direct messages fail. A deployment that fails puts the backup back by itself. To go back across this migration by hand, [restore the backup taken immediately before it](../runbooks/restore-a-backup.md) first, then start the matching release, and check an authenticated feed and inbox as well as the session probe.
>
> Migration 56 moves the picture, the words and the veil of a shared quote to `quote_print` and drops `dm_message.quote_spoiler`. An API image from before it cannot read or write a direct message on the migrated database, while the session probe still passes. The same rule holds: restore the backup taken immediately before it, then start the matching release.

An Android update can reach a phone while the API still runs the version before migration 56. That API answers `404 RESOURCE_NOT_FOUND` for the new print and style endpoints. The phone retries saved cards, styles and messages automatically after deployment. If publication was interrupted, the author can retry the pending post from the feed. A specific `QUOTE_NOT_FOUND` still means the quote is gone.

The deployment runs `tools/tasks/db/migrate` from the requested tag. The first upgrade from migration 49 runs every file once more and records its name in `schema_migration`. This last replay still runs migration 28, which can remove notices for hidden comments. Keep the pre-upgrade backup. Later deployments run only missing files.

A manual deployment of a tag from before this change runs that tag's old task, which replays every file. Restore the backup matching that tag with the newer restore task before starting the manual deployment.

`deploy.sh` waits up to three minutes (`PROBE_SECONDS`, 180 by default) for the API, then for the web site: `/api/users/me` has to answer `401` on their published ports, which a running API returns without a session while nginx returns `502` as long as the API does not answer. The tunnel opens after both, and the script writes the tag into `.deployed`.

When a step fails, or when the job is stopped, the script goes back by itself. If the migrations had started, it closes what it had opened and puts the backup of the database back, the one it took once the site was closed: nobody could write in between, so nothing is lost. It then moves the clone to the tag recorded in `.deployed`, reads its app version from the previous API image, starts that release again, waits for its answer and fails the job. The uploads need no way back, since the deployment only changes their owner. The log of the API that failed stays on the server, in `db/backups/failed-deployment.log`, because it may name members and the log of the workflow is public.

A release that brings a new PostgreSQL major moves the data before anything starts: `mise db:upgrade`, which the script runs, dumps the former cluster while the API is stopped, restores it into a new volume and compares the row count of every table, and leaves the former volume untouched. When a step fails, the new volume is removed and the previous release starts again on the former one; [Upgrade PostgreSQL](../runbooks/upgrade-postgresql.md) gives the procedure and the way back.

A deployment asked for an earlier release does not undo the migrations, which [The data model](../architecture/data.md#schema-and-migrations) describes: that release then runs on the schema the newer one migrated, unless its backup is restored first. A migration therefore keeps the schema usable by the release before it. It also stays short, since the site is closed while it runs: it adds a column without rewriting the table, validates a constraint after adding it, and backfills a large table by batches. The migrations of `chapters`, the largest table, set `lock_timeout` to 5 seconds, so that a statement which waits behind a long query, such as a backup, fails rather than hold the deployment; the next deployment retries the unrecorded file from the beginning.

The releases published before the repository moved to the `novel-realm` organization keep their images under `ghcr.io/snubkinkaju/novel-realm`, where `deploy.sh` no longer looks. A rollback to one of them finds its images once the server tags them under the new name, such as `docker tag ghcr.io/snubkinkaju/novel-realm-api:1.7.0 ghcr.io/novel-realm/novel-realm-api:1.7.0` and the same for `-web`; a deployment of one of them, which pulls its images first, needs `NOVELREALM_IMAGES=ghcr.io/snubkinkaju/novel-realm` in the environment of `deploy.sh`.

> [!WARNING]
> When the backup cannot be put back, the script leaves the site closed rather than start the previous release on a database it does not know, and names [After a failed deployment](../runbooks/restore-a-backup.md#after-a-failed-deployment), which opens it again. The script refuses to deploy when the clone of the server has local changes, which a release would overwrite, and stops before touching anything when an image is missing from GHCR. [Publish a release](../runbooks/publish-a-release.md#deploy-again-or-go-back) shows how to deploy a release again or go back by hand, and [Restore a backup](../runbooks/restore-a-backup.md) how to restore the data.
