# Configuration

This is the reference of how the Novel Realm stack is configured: its services and ports, the Compose files, the volumes, every environment variable, the Spring settings of the API and the build settings of the Android app and of the web site. The [README](../../README.md) says how to start the stack, and [Get started with Novel Realm](../contributing/getting-started.md) walks through a first run; this page says what each setting does and, where it is not obvious, why.

## The stack at a glance

The following diagram shows the four services of the Compose project and how they reach each other:

```mermaid
flowchart LR
  accTitle: The services of the Compose project
  accDescr: On the host, the Compose project novelrealm runs postgres, api, web and the optional cloudflared. The web service relays /api/ and /uploads/ to the API in production, the API reaches the database at postgres:5432, and cloudflared reaches the API at api:8080 and holds an outbound connection to Cloudflare.
  subgraph host["Host machine"]
    subgraph compose["Compose project novelrealm"]
      postgres[("postgres<br>PostgreSQL 18")]
      api["api<br>Spring Boot"]
      web["web<br>Vite (dev) or nginx (prod)"]
      tunnel["cloudflared<br>profile tunnel"]
    end
  end
  web -- "/api/ and /uploads/ (prod)" --> api
  api -- "postgres:5432" --> postgres
  tunnel -- "http://api:8080" --> api
  tunnel -- "outbound connection" --> cloudflare["Cloudflare"]
```

Inside the Compose network, services reach each other by their service name: the API reaches the database at `postgres:5432`, and nginx and the tunnel reach the API at `api:8080`. The host reaches them through the published ports of the next section. [System overview](../architecture/overview.md) places this stack among the clients and the external services it talks to.

## Services and ports

The following table lists the services, their containers and where each one is published:

| Service | Container | Image | Host port (default) | Container port | Publication variable |
|---|---|---|---|---|---|
| `postgres` | `novelrealm-postgres` | `postgres:18.7` | `5433` | `5432` | `DB_PUBLISH` |
| `api` | `novelrealm-api` | built from `apps/api` | `8080` | `8080` | `API_PUBLISH` |
| `api`, debugger (development only) | `novelrealm-api` | | `127.0.0.1:5005` | `5005` | none |
| `web` | `novelrealm-web` | built from `apps/web` | `5173` | `80` | `WEB_PUBLISH` |
| `cloudflared` (profile `tunnel`) | `novelrealm-tunnel` | `cloudflare/cloudflared:2026.12.0` | none | none | none |

PostgreSQL is published on 5433 rather than 5432, so that it does not clash with another PostgreSQL already running on the host. The web site listens on port 80 inside its container in both modes, since the Vite dev server is started with `--port 80`, so the host port stays 5173 whatever the mode. The debugger port is bound to `127.0.0.1` only, because a debugger runs the code it is sent; the reviewer rule `stack-debugger-local-only` keeps it there. Each `*_PUBLISH` variable takes a port or `address:port`: on a server, `127.0.0.1:8080` keeps the API reachable from the machine itself only, and `WEB_PUBLISH=80` serves the web site without a port in its address.

## Compose files

The following table gives the role of each Compose file:

| File | Role |
|---|---|
| `docker-compose.yml` | The base, and the production mode on its own: images built by the multi-stage `Dockerfile` of each app, no source mounted. |
| `docker-compose.dev.yml` | The development override, applied on top of the base: the `Dockerfile.dev` of each app, the sources mounted as volumes, the API debugger and the Spring profile `dev`. |
| `docker-compose.release.yml` | The release override, applied on top of the base by `tools/server/deploy.sh`: the images of a release pulled from GHCR under `NOVELREALM_VERSION`, and every service restarted after a reboot. [Releases and deployment](deployment.md) describes it. |

The tasks always run Compose with the project name `novelrealm` and the repository root as project directory, so that containers and volumes do not take the name of the clone's folder (`tools/tasks/_lib/common.sh`). `mise stack:up`, `mise stack:down`, `mise stack:logs`, `mise stack:ps`, `mise stack:restart-api`, `mise stack:rebuild` and `mise stack:clean` use the base and the development override; `mise stack:prod`, the tunnel tasks and the database tasks use the base alone. `mise stack:wait` waits until the API of the development stack answers, which takes a while because the development image compiles at start.

The following table says what each image is made of:

| Service and mode | Dockerfile | What it builds |
|---|---|---|
| API, production | `apps/api/Dockerfile` | A JDK 25 stage resolves the dependencies (a layer cached as long as the build files do not change), copies the sources, runs `./gradlew bootJar` and extracts the jar into its layers with the `tools` jar mode of Spring Boot. The final stage holds a JRE 25 and the layers, from the least to the most often changed: the dependencies, the loader of Spring Boot, the snapshot dependencies and the classes of the API, so that a release that changes only the API ships one small layer. It runs as `novelrealm` (uid and gid 10001), a user without a shell or a home; the code belongs to root, and only `/app/uploads` belongs to the user. |
| API, development | `apps/api/Dockerfile.dev` | A JDK 25 image that copies nothing and runs as root. The override mounts `apps/api` on `/app` and runs `./gradlew bootRun --no-daemon -PdebugPort=5005`; `apps/api/build.gradle` turns `debugPort` into a JDWP agent that listens without waiting for a debugger. `mise stack:restart-api` recompiles on start. |
| Web, production | `apps/web/Dockerfile` | A Node 24 stage runs `npm run build`, and nginx serves the result. `apps/web/nginx.conf` relays `/api/` and `/uploads/` to `api:8080` over kept-alive connections, so the browser calls its own origin and needs no CORS, and falls back to `index.html` for the routes of the site. It compresses the site with gzip, lets the browser keep the content-hashed files of `/assets/` for a year, and has it revalidate `index.html` at every visit. |
| Web, development | `apps/web/Dockerfile.dev` | The Vite dev server with hot reload, the sources mounted on `/app`. |

## Start order and healthchecks

Only `postgres` has a healthcheck: `pg_isready -U novelrealm -d novelrealm` every 5 seconds, with a timeout of 5 seconds, 5 retries and a start period of 30 seconds. The `api` service waits for that healthcheck to pass (`condition: service_healthy`), so it never starts against a database that does not answer yet. The `web` and `cloudflared` services wait for `api` to be started, not healthy, since the API has no healthcheck; nginx resolves the name `api` at run time through the Docker resolver `127.0.0.11` rather than at startup, so it starts even while the API is still booting. The tunnel restarts `unless-stopped`, which lets it survive network cuts and reboots, and the release override gives the same policy to the other services.

## Volumes

The following table lists the volumes and bind mounts of both modes:

| Volume | Mounted at | Mode | What it keeps |
|---|---|---|---|
| `postgres18_data` | `/var/lib/postgresql` in `postgres` | both | The database, which PostgreSQL 18 keeps in `18/docker` under that folder. The PostgreSQL 16 volume, `postgres_data`, stays beside it after the upgrade until the owner removes it, as [Upgrade PostgreSQL](../runbooks/upgrade-postgresql.md) explains. |
| `./db/init` (bind) | `/docker-entrypoint-initdb.d` in `postgres` | both | The schema scripts, played once on an empty data volume. |
| `uploads_data` | `/app/uploads` in `api` | production | The uploaded images, which survive a deployment that recreates the container. A new volume takes the owner of the folder of the image, the user `novelrealm`; a volume that an image running as root filled is handed over to that user at every deployment, as [Releases and deployment](deployment.md#what-a-release-does) explains. |
| `./apps/api/uploads` (bind) | `/app/uploads` in `api` | development | The same files, visible on the host; it replaces `uploads_data`, and `mise stack:clean` leaves it alone. |
| `./apps/api` (bind) | `/app` in `api` | development | The API sources. |
| `gradle_cache` | `/root/.gradle` in `api` | development | The Gradle dependency cache, so that a restart does not download everything again. |
| anonymous | `/app/.gradle` and `/app/build` in `api` | development | A Gradle project cache and a build output of the container's own, so that the container, which writes as root, and the Gradle of the host do not fight over the same lock or files. |
| `./apps/web` (bind) | `/app` in `web` | development | The web sources, for hot reload. |
| anonymous | `/app/node_modules` in `web` | development | The `node_modules` of the image, not the host's. |

`mise stack:down` keeps the volumes, and `mise stack:clean` deletes them after asking, which erases the database. `mise db:backup` saves the database and the uploads into `db/backups/`, which git ignores; [Restore a backup](../runbooks/restore-a-backup.md) brings them back.

## Logs and memory

Every service writes its log with the `json-file` driver, rotated over five files of 50 MB (the `x-logging` block of `docker-compose.yml`), so that a burst of traffic cannot fill the disk of the server, which PostgreSQL shares.

The `api` container is limited to `API_MEMORY_LIMIT`, 4 GB by default, and the production image gives three quarters of it to the heap through `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -XX:+UseCompactObjectHeaders` in `apps/api/Dockerfile`; the second option makes a JVM that runs out of memory exit rather than go on with threads that died half-way, and the `unless-stopped` policy of `docker-compose.release.yml` starts the container again. The third, a product option since Java 25, shrinks the header of every object from 12 bytes to 8: in the load test of 2026-12-07, against the same image on Java 21, it took the live heap of an idle API from 53 MB to 49 MB and the heap of an open event stream from 92 KB to 90 KB, with the same throughput, CPU per request and start time, about 3.7 seconds; the p95 latency stayed within the noise of the test machine, where Java 21 and Java 25 without the option fared no better. Each open event stream keeps about 107 KB of heap, so a 3 GB heap held 20,000 streams in the load test of 2026-12-06, which is the default of `SERVER_MAX_CONNECTIONS`; at that setting the API accepts no other connection, so about 18,000 open apps is the practical ceiling. Without a memory limit, the percentage would apply to the RAM of the whole host. A `JAVA_TOOL_OPTIONS` set on the container replaces the image's and has to keep all three options; on a Java 21 image, the third one stops the JVM at start. The development stack keeps the limit but runs `Dockerfile.dev` without the option, so its API, which `bootRun` starts beside Gradle in the same container, keeps the JVM's default quarter, 1 GB of heap. These settings apply only once the containers are created again.

## Environment variables

Compose reads `.env` at the repository root, which git ignores, and substitutes its values in the Compose files. `.env.example` is the template: `mise dev:setup` copies it to `.env` with a random `JWT_SECRET`, `tools/server/setup.sh` does the same on a server, and `mise dev:doctor` reports what is still missing.

> [!IMPORTANT]
> The base Compose file passes `JWT_SECRET`, `MAIL_USERNAME` and `MAIL_PASSWORD` to the API as they are in `.env`, without a default. A value missing from `.env` reaches Spring as an empty string, which wins over the default of `application.yml`. That is why the API does not start in the stack without `JWT_SECRET`.

### Set in `.env`

The following table lists the variables that `.env` sets, uncommented or commented in `.env.example`:

| Variable | Default | Read by | What it does |
|---|---|---|---|
| `JWT_SECRET` | none | API (`app.jwt.secret`) | Key that signs the session tokens (HMAC SHA-256), 32 bytes or more. `openssl rand -base64 48` generates one. Required. |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | empty | API (`spring.mail`) | The SMTP account (Gmail, `smtp.gmail.com:587` with STARTTLS) that sends the welcome email at registration. Optional: when sending fails, the registration still succeeds. |
| `KLIPY_API_KEY` | empty | API (`app.klipy.api-key`) | Key of the KLIPY API, which the API proxies to offer GIFs in comments, so the key never leaves the server. Empty turns the feature off, and the clients hide the GIF button. A free key comes from partner.klipy.com. |
| `MODERATION_DISCORD_WEBHOOK` | empty | API (`app.moderation.discord-webhook`) | The address of the webhook of a private Discord channel, which [hears of each new report](../architecture/security.md#reports-and-moderation). In Discord, open Edit channel, Integrations, Webhooks, create one and copy its URL. Whoever has the address can write in the channel, so it is a secret, and no log of the API holds it. Empty, the reports wait in the admin space and nobody is told; a value that is not an address does the same, with an error in the log. |
| `FRONTEND_URL` | `http://localhost:5173` | API (`app.frontend-url`) | The public address of the web site, without a trailing slash: the links of the emails and of the alerts of the moderation point to it. |
| `CLOUDFLARE_TUNNEL_TOKEN` | empty | `cloudflared` | Token of the Cloudflare tunnel; see [The Cloudflare tunnel](#the-cloudflare-tunnel). |
| `JWT_COOKIE_SECURE`, `JWT_COOKIE_SAMESITE`, `JWT_COOKIE_NAME`, `JWT_EXPIRATION_SECONDS` | see [Set by Compose or left to their defaults](#set-by-compose-or-left-to-their-defaults) | API (`app.jwt`) | The session cookie of the web site and the lifetime of a token, commented out in `.env.example`. |
| `ADMIN_EMAILS` | empty | API (`app.admin-emails`) | Comma-separated emails allowed on the admin endpoints, such as the merge of two works. Empty means nobody. [Security and privacy](../architecture/security.md#administrators) explains the allow-list. |
| `APP_MINIMUM_VERSION` | empty | API (`app.release.minimum-version`) | The oldest version of the app the server still serves, such as `1.3.0`: an older app asks its user to update before going on. Empty serves every version, and the app only suggests the update. See [The update prompt of the app](deployment.md#the-update-prompt-of-the-app). |
| `FIREBASE_CREDENTIALS_BASE64` | empty | API (`app.push.credentials-base64`) | The JSON key of the service account of the Firebase project, in base64 on one line, with which the API sends push notifications through FCM. Empty sends none, and the bell works as before. The key comes from the Firebase console, under Project settings, Service accounts, Generate new private key; `base64 -w0 <key>.json` encodes it. |
| `DB_PASSWORD` | `novelrealm` | `postgres` and API | Password of the database user `novelrealm`. PostgreSQL reads it only when it creates its data volume, so changing it later takes an `ALTER USER` in psql, as [Rotate the secrets](../runbooks/rotate-the-secrets.md) shows. |
| `SERVER_MAX_CONNECTIONS` | `20000` | API (`server.tomcat.max-connections`) | The connections the API holds at once, HTTP and event streams together: an open app holds one stream. Past it, Tomcat accepts no new connection, not even a sign-in. Raise it with `API_MEMORY_LIMIT`, about 107 KB of heap per stream, such as `30000` with `5g`. |
| `API_MEMORY_LIMIT` | `4g` | Compose (`mem_limit` of `api`) | The memory limit of the API container, three quarters of which is its heap, as [Logs and memory](#logs-and-memory) explains. Keep it within the RAM the server can spare beside PostgreSQL. |
| `DB_PUBLISH`, `API_PUBLISH`, `WEB_PUBLISH` | `5433`, `8080`, `5173` | Compose | Where the database, the API and the web site are published on the host. |

The server values, commented out at the end of `.env.example`, are `WEB_PUBLISH=80`, `API_PUBLISH=127.0.0.1:8080` and `DB_PUBLISH=127.0.0.1:5433`, which `tools/server/setup.sh` uncomments: users reach the web site, which relays `/api/` internally, and the API and the database answer on the server itself only.

### Set by Compose or left to their defaults

The following table lists the variables that Compose sets, or that keep the default of the code:

| Variable | Default | What it does |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_USER` | `localhost`, `5433`, `novelrealm` | Where the API finds the database. Compose sets `postgres`, `5432` and `novelrealm`; the defaults serve an API run on the host against the published port. |
| `SPRING_PROFILES_ACTIVE` | none | Set to `dev` by the development override. The `dev` profile reads `application-dev.yml`, which logs every SQL statement, serves the OpenAPI description of the API at `/v3/api-docs` and raises the sign-in limits per address. |
| `JWT_EXPIRATION_SECONDS` | `604800` | Lifetime of a session token, 7 days. Renewal is sliding, as [Security and privacy](../architecture/security.md#sessions-and-tokens) explains, so this is 7 days of inactivity rather than the length of a session. |
| `JWT_COOKIE_NAME` | `access_token` | Name of the httpOnly cookie that carries the token for the web site. |
| `JWT_COOKIE_SECURE` | `true` in the base Compose file, `false` in the development override and in `application.yml` | Marks the cookie `Secure`, sent over HTTPS only. A server's web site opened over plain `http://`, on the local network, needs `JWT_COOKIE_SECURE=false` in `.env` to sign in. |
| `JWT_COOKIE_SAMESITE` | `Lax` | `SameSite` attribute of the cookie. nginx serves the web site and relays its `/api/` on one origin, so `Lax` suits every stack. |
| `UPLOAD_DIR` | `uploads` | Folder of the uploaded files, relative to the working directory of the API (`/app` in the container). |
| `NOVELREALM_VERSION` | none | The deployed server version. Older deployments also use it as the app version. |
| `NOVELREALM_APP_VERSION` | `NOVELREALM_VERSION` when empty | The published APK version advertised by the API. Deploy supplies it through the release Compose override. |
| `EXTENSIONS_INDEX_URL` | the `index.json` of the `main` branch of novel-realm/extensions on GitHub | Where the API reads the index of the extensions, described in [Extensions index settings](#extensions-index-settings). Compose does not pass it. |
| `VITE_USE_POLLING` | `true` in development | Makes Vite poll the files, since file events do not always cross a Docker bind mount. |
| `VITE_API_URL` | `http://localhost:8080` in `apps/web/.env.development`, empty in `apps/web/.env.production` | Base address of the API for the web site. Empty in production, so that the bundle calls `/api/` on its own origin and nginx relays it: the same bundle works from any address. |

### Read by the tasks

The following table lists the variables that the tasks of `tools/tasks/` read:

| Variable | Default | What it does |
|---|---|---|
| `BACKUP_DIR` | `db/backups` | Where `mise db:backup` writes and `mise db:backups` lists. |
| `DEBUG_PORT` | `5005` | The port `mise api:debugger` waits on. |
| `ANDROID_HOME` | `~/Android/Sdk` on Linux, `~/Library/Android/sdk` on macOS | The Android SDK of the app tasks and of `mise dev:setup`. |
| `AVD` | `NovelRealm` | The virtual device that `mise app:emulator` starts and `mise dev:setup` creates. |

## The API configuration

`apps/api/src/main/resources/application.yml` is the configuration of the API. `application-dev.yml` adds the settings of the `dev` profile, which the development stack runs, and `META-INF/additional-spring-configuration-metadata.json` describes the custom `app.*` and `novelrealm.*` properties for the IDE. The following table gives the settings that shape how the API behaves:

| Setting | Value | What it does |
|---|---|---|
| `spring.jpa.hibernate.ddl-auto` | `none` | Hibernate creates and alters no table: the schema is the SQL of `db/`, as [The data model](../architecture/data.md#schema-and-migrations) explains. The reviewer rule `backend-sql-reviewed` holds this setting and the next. |
| `spring.jpa.open-in-view` | `false` | No database session stays open while the response is written: the services load what a response needs inside their transactions, and a lazy relation touched outside one fails loudly instead of firing hidden queries. |
| `spring.modulith.detection-strategy` | `explicitly-annotated` | The modules are the packages annotated with `@ApplicationModule`, as [The API and its modules](../architecture/api.md) describes. |
| `hibernate.format_sql` and the `org.hibernate.SQL` logger | `true` and `debug` in the `dev` profile only | Every statement appears, formatted, in the logs of the development stack. Production logs none: in the load test the formatting alone took 5 % of the CPU and the log about 1 KB per request. An environment variable cannot turn it back on, since Spring lowercases the logger names it reads from the environment; a server that needs it for a while adds `-Dlogging.level.org.hibernate.SQL=debug` to the `JAVA_TOOL_OPTIONS` of the `api` container, next to the two options of the image. |
| `server.tomcat.max-connections` | `SERVER_MAX_CONNECTIONS`, 20,000 | Tomcat's own default is 8,192, which the streams of open apps filled in the load test. The Hikari pool stays at 10 connections and the request threads at Tomcat's 200 platform threads, with virtual threads off: a larger pool only moved the wait into PostgreSQL, and virtual threads let every request wait for the pool at once until the heap ran out. |
| `spring.servlet.multipart` | `8MB` per file, `9MB` per request | The transport limit of an upload; the limit of each kind of image is checked by the API, as [Security and privacy](../architecture/security.md#uploads) explains. |
| `app.auth.throttle` | per email, address, account or member | The limits of the sign-in, the registration and the check of the current password, described in [Security and privacy](../architecture/security.md#sign-in-limits), and of the sheet reports, 1,000 reports, 30 works created and 60,000 chapters added per member and hour, described in [Sheet reports](../features/sheets.md#who-may-report-and-how-much); `application-dev.yml` raises the limits per address for the web e2e specs. |
| `app.community.terms-version` | `1` | The version of the rules a member accepts before they share anything. A higher one asks every member again, as [Security and privacy](../architecture/security.md#community-contributions) explains. |
| `app.community.limits` | one limit per action | How many posts, comments, messages and other actions a member may do within a minute or a day, listed in [Security and privacy](../architecture/security.md#community-contributions). |
| `app.community.pending-evidence-days` | `180` | How long the evidence of a report nobody reviewed is kept. |
| `app.live.max-devices` | `10` | The event streams a member may hold at once, one per open device: the oldest gives way to the next. |
| `app.images.migrate` | `false` | `true` converts the profile pictures stored before they were re-encoded when the instance starts, as [Security and privacy](../architecture/security.md#uploads) explains. |
| `spring.task.scheduling.pool.size` | `2` | The scheduler that the jobs of every module share, so that one slow job never holds back the heartbeat of the streams; [The API and its modules](../architecture/api.md#scheduled-work) lists the jobs. |
| `springdoc.api-docs.enabled` | `false`, `true` in the `dev` profile and the tests | Production serves no description of its API. The other `springdoc` settings keep the committed `apps/api/openapi.json` stable: OpenAPI 3.0, keys sorted and pretty-printed, the records of query parameters flattened, `application/json` as the default media type. There is no Swagger UI. |
| `server.request.header.forwarded.strategy` | `framework` | Behind the tunnel or nginx, requests reach Spring at `http://api:8080`. This setting trusts the `X-Forwarded-*` headers of the proxy to rebuild the public address in the addresses the API builds itself. |
| `server.compression` | JSON responses of 1 KB or more | JSON shrinks to about a fifth; the streams of server-sent events stay out, since a compressed event would wait for the next ones. |
| `server.port` | `8080` | The port of the API in its container. |
| `app.klipy.base-url`, `spring.mail.host` | `https://api.klipy.com/api/v1`, `smtp.gmail.com` | Fixed in the file, not variables. |

The environment of the `api` container changes any of these settings without a new image, under the name of the setting in upper case with an underscore for each dot and dash: `APP_COMMUNITY_LIMITS_COMMENT=60` lowers the limit of the comments. `SPRING_APPLICATION_JSON` changes several at once, such as `{"app":{"community":{"terms-version":2,"limits":{"comment":60}}}}`. Compose gives the container only the variables that its `api` service lists, so a variable written in `.env` alone changes nothing: the service has to list it too, with a line such as `SPRING_APPLICATION_JSON: ${SPRING_APPLICATION_JSON:-}`.

The security chain leaves `/api/auth/**`, `GET /api/releases/latest`, `/uploads/**` and, where it is served, `/v3/api-docs/**` public, and CORS accepts `http://localhost:5173` with credentials for the web site of the development stack. [Security and privacy](../architecture/security.md) explains the sessions, the public endpoints and CORS.

## Extensions index settings

The block `novelrealm.extensions` of `application.yml` says where the API reads the index of the extensions, the same `index.json` the app reads, with the site files it lists. The API checks the sheet report of a source of the index against it: the source must be listed, publish in the language reported and serve the addresses reported, as [Sheet reports](../features/sheets.md#the-index-of-the-extensions-on-the-server) explains. The following table lists the setting:

| Property | Variable | Default | Role |
|---|---|---|---|
| `index-url` | `EXTENSIONS_INDEX_URL` | `https://raw.githubusercontent.com/novel-realm/extensions/main/index.json` | The address of the index, read through the resource loader of Spring: an `https:` address, a `file:` path or a `classpath:` resource. Each site file is read relative to it, at the `path` the index gives. |

The API reads the index at the first report, keeps it for an hour, and keeps its last good copy when a later reading fails, trying again five minutes later. A local stack that tests extensions not yet merged into `main` points the variable at the folder of the repository, such as `file:/extensions/index.json` with the folder `extensions` mounted read-only into the `api` container: Compose passes neither, so both are added to the `api` service of a local override. The tests read the fixtures of `apps/api/src/test/resources/extensions` and never the network.

## The Android app build

`apps/mobile/app/build.gradle.kts` reads the settings of the machine from `apps/mobile/local.properties`, which git ignores and whose `sdk.dir` `mise dev:setup` writes. The address of the API is compiled into the app as `BuildConfig.BASE_URL`, and it comes from the first of these sources:

1. The Gradle property `-Pnovelrealm.baseUrl=<url>`, which describes one build; `mise app:run` passes it, and `mise app:run --api <url>` changes it.
2. `novelrealm.baseUrl` in `local.properties`, which describes a habit of the machine.
3. The default of the build type: `http://localhost:8080/`, the local stack, for a debug, benchmark or profile build, and `https://novel-api.iap.software/`, the production API behind the Cloudflare tunnel, for a release build.

The property wins over the file so that a forgotten local address never ships in a release build. A release build defaults to production because an installed app leaves the home network, where a local address would give an app that connects to nothing. Every other build defaults to the local stack, so that a test run from Android Studio never writes among the members. The build refuses an address without `http://` or `https://`, and adds the trailing slash Retrofit requires. The following table gives the usual addresses in development:

| Device | Address |
|---|---|
| Emulator or phone over USB, with `adb reverse tcp:8080 tcp:8080` (what `mise app:run` does) | `http://localhost:8080/` |
| Emulator without `adb reverse` | `http://10.0.2.2:8080/` |
| Phone on the same Wi-Fi | `http://<LAN address of the host>:8080/`, with the host's firewall open |

Those addresses are plain HTTP, which the app accepts for a development API alone, as [Security and privacy](../architecture/security.md#plain-http) explains; production is HTTPS, with the certificate of Cloudflare.

The app targets `compileSdk` 36.1 and `targetSdk` 36, runs from `minSdk` 26 (Android 8.0) and compiles to Java 11 bytecode; `mise dev:setup` installs the matching SDK packages. The release build runs R8 with `isMinifyEnabled` and `isShrinkResources`.

Release signing reads `novelrealm.storeFile` (relative to `apps/mobile`, or absolute), `novelrealm.storePassword`, `novelrealm.keyAlias` and `novelrealm.keyPassword` from `local.properties`, else the variables `NOVELREALM_STORE_FILE`, `NOVELREALM_STORE_PASSWORD`, `NOVELREALM_KEY_ALIAS` and `NOVELREALM_KEY_PASSWORD`, which the Release workflow sets. `mise release:setup` creates the key and writes the four lines. Without them the release build is signed with the debug key and Gradle warns: such an APK serves to measure a release on your own phone, and `mise app:release` refuses it. Android installs an update only when it carries the signature of the installed version, which is why [Set up the deployment](../runbooks/set-up-the-deployment.md) asks to back the key up.

The version comes from `-Pnovelrealm.version=1.3.0`, which `mise app:release` passes: `versionName` is the version, and `versionCode` follows from it (1.3.0 gives 10300), because Android installs an update only over a lower `versionCode`. Without the property, the build is a development build named `dev`. [Releases and deployment](deployment.md) describes the releases.

Push notifications need the four values of the Firebase project, written as defaults in `app/build.gradle.kts` and public by nature, since every APK carries them. `novelrealm.firebase.projectId`, `novelrealm.firebase.applicationId`, `novelrealm.firebase.apiKey` and `novelrealm.firebase.senderId` in `local.properties` override them, for a build against another Firebase project. The app reads no `google-services.json` and applies no google-services plugin: `NovelRealmApp` initialises Firebase from these `BuildConfig` fields, and a build where one of them is blank has no push but works otherwise. The API rings the phones only with the key of the same project, `FIREBASE_CREDENTIALS_BASE64`.

The client of the API is generated before every compilation by the task `generateApiClient` (the openapi-generator plugin) from `apps/api/openapi.json`, into `app/build/generated`. It is never committed, and detekt and Android Lint leave it out, so a change of the contract needs no step in the app: the next build uses it. [The API contract](../architecture/contract.md) explains how the contract reaches both clients. detekt reads `apps/mobile/config/detekt/detekt.yml` on top of its defaults, with the Compose rules, and `apps/mobile/config/detekt/baseline.xml`; the check `mobile-detekt` runs it.

## The web site build

The configuration of `apps/web` sits at the root of the folder, one file per tool, and most of it is the configuration of a Weaver check. The guard `protected-files` keeps the files of the checks to the owner. The following table lists them:

| File | What it sets | Weaver check |
|---|---|---|
| `vite.config.ts` | The React and Tailwind plugins, the alias `@` for `src/`, a dev server that listens on every interface and polls the files when `VITE_USE_POLLING` is set. | none |
| `.env.development`, `.env.production` | `VITE_API_URL`, compiled into the bundle: the API on port 8080 in development, empty in production so that the bundle calls its own origin. | none |
| `tsconfig.json`, `tsconfig.app.json`, `tsconfig.node.json`, `tsconfig.test.json` | The TypeScript projects of the sources, the tool configurations and the tests, all strict. | `web-types` |
| `eslint.config.js`, `eslint/` | ESLint, its local plugin and the limits of `eslint/gates.js`. | `web-lint`, `web-lint-rules` |
| `ast-grep/` | The ast-grep rules and their tests. | `web-ast-grep`, `web-lint-rules` |
| `.prettierrc`, `.prettierignore` | Prettier, under the rule `web-prettier-formats`. | `web-format` |
| `vitest.config.ts` | The unit tests in jsdom, from `__tests__/unit/`, and the coverage floor of the whole suite. | `web-tests`, `web-coverage` |
| `playwright.config.ts` | The end-to-end tests of `__tests__/e2e/`, one worker, against http://localhost:5173 or `E2E_BASE_URL`. | none |
| `.dependency-cruiser.cjs`, `knip.jsonc`, `.jscpd.json` | Import cycles, unused code, duplicated code. | `web-cycles`, `web-unused`, `web-duplication` |
| `bundle-budget.json` | The gzipped ceilings of the bundle that `scripts/check-bundle-budget.mjs` checks after a build. | `web-build` |
| `components.json` | Where the shadcn CLI writes its primitives, `src/components/primitives/`. | none |
| `scripts/generate-api-types.mjs` | Writes `src/lib/api/schema.d.ts` from `../api/openapi.json`, or checks it with `--check`. | `web-api-types` |

The folder, naming, comment, English, assertion and test-count checks of a change (`web-folders`, `web-naming`, `web-comments`, `web-english`, `web-assertions`, `web-test-counts`) run the linters of `tools/ci/linters/web/`, which hold their own lists, and `.weaver/project/checks.json` names the rules of each check. [Novel Realm on the web](../../apps/web/README.md) gives the commands that run them.

## The Cloudflare tunnel

The `cloudflared` service opens an outbound connection to Cloudflare and keeps it open, and public traffic comes back down through it. Nothing is opened on the router, no public IP is needed, and Cloudflare provides the HTTPS certificate, so the Android app reaches `https://novel-api.iap.software/api/...` from anywhere.

The service sits in the Compose profile `tunnel`, so `mise stack:prod` ignores it and `mise stack:tunnel` starts the production stack with it; on a server, `tools/server/deploy.sh` adds the profile when `.env` holds a token. The token goes in `CLOUDFLARE_TUNNEL_TOKEN` and carries the identity and the keys of the tunnel, so it is a secret. It is created in the Cloudflare dashboard, under Zero Trust, Networks, Tunnels, with a public hostname of type HTTP pointing to `api:8080`, the service name on the Compose network; where the tunnel sends traffic is set in that dashboard, not in the Compose file.

The Compose file gives the token an empty default rather than requiring it, because Compose substitutes variables before it filters profiles: a required token would make `mise stack:prod` fail too, so `mise stack:tunnel` checks the token instead. The service runs with `--no-autoupdate`, so the image is updated by pulling a new one rather than silently. A running container does not mean a connected tunnel, since it also runs with an invalid token: `mise stack:tunnel-logs` shows `Registered tunnel connection` once it is connected. With the tunnel, `API_PUBLISH=127.0.0.1:8080` makes Cloudflare the only way in, since the tunnel reaches the API on the Compose network. `mise stack:tunnel-quick` opens a throwaway `*.trycloudflare.com` address to the API until Ctrl+C, with no token and no account, and the address changes every time.

## The tools of the host

`mise.toml` pins the JDK (Temurin 21) and Node 24 that run the builds and the checks on the host, the tools of the checks (oasdiff for the breaking changes of the contract, ShellCheck, shfmt and bats for the shell scripts, jactionlint and zizmor for the workflows), and declares `tools/tasks/` as the folder of the tasks, one file per task. Gradle runs on that JDK 21 for both applications, but the API compiles, runs its tests and runs in production on Temurin 25, the toolchain of `apps/api/build.gradle`: on a machine without it, Gradle downloads it once into `~/.gradle/jdks` through the Foojay resolver of `apps/api/settings.gradle`, since Gradle does not look into the other JDKs that mise installs. VS Code is configured in `.vscode/`: recommended extensions, tasks that run the mise tasks, and the launch configuration "API: attach (stack)", which starts the stack, waits for the debugger with `mise api:debugger` and attaches to port 5005.

## Known pitfalls

The API and the stack cannot both run on the host. An API started on the host with `./gradlew bootRun` and the stack both want port 8080, so one of them has to stop before the other starts.

Red "package does not exist" errors in VS Code came from several Java language servers installed together, which do not read the Gradle classpath. `.vscode/extensions.json` recommends the Java extension pack and the Kotlin extension of JetBrains, and marks the older Kotlin extensions as unwanted; when such errors appear, look for another Java language server before suspecting Gradle.

Under WSL2, a browser on Windows reaches the Vite dev server only because it listens on every interface (`host: true` in `vite.config.ts`).
