# System overview

Novel Realm is a reader of light novels with a social layer: readers keep a library, read chapters from the sites that publish them, discuss chapters and passages, follow each other, post to a feed and write to each other. This page explains the system as a whole, in the context and container views of the [C4 model](https://c4model.com/), then the qualities its architecture aims for. The other architecture guides, listed at the end, each describe one part in depth.

## Context

Two kinds of people meet Novel Realm. A reader uses it through the Android app, which the web site offers to download, and an operator runs the server it lives on and publishes its releases. An administrator is a reader whose email the server lists, as [Security and privacy](security.md#administrators) explains, and who follows and moderates the community in the [admin space](../features/administration.md) of the web site. Around the system stand seven external systems, each with one job.

The following diagram shows the system in its context:

```mermaid
flowchart LR
  accTitle: System context of Novel Realm
  accDescr: A reader uses Novel Realm and an operator releases it through GitHub. Novel Realm reads novels from their sites through its extensions, offers a Google sign-in that no client shows today, sends pushes through Firebase Cloud Messaging, searches GIFs on KLIPY, sends mail through an SMTP server, holds a tunnel to Cloudflare and downloads its extensions and the updates of the app from GitHub.
  reader(["Reader<br>[Person]<br>Reads, discusses and follows"])
  operator(["Operator<br>[Person]<br>Runs the server"])
  system["Novel Realm<br>[Software system]<br>Library, reader, discussions, feed, messages"]
  source["Novel sites<br>[External systems]<br>Publish the novels"]
  google["Google<br>[External system]<br>Sign-in, unused by the clients"]
  fcm["Firebase Cloud Messaging<br>[External system]<br>Push to Android devices"]
  klipy["KLIPY<br>[External system]<br>GIF search"]
  smtp["SMTP server<br>[External system]<br>Welcome mail"]
  cloudflare["Cloudflare<br>[External system]<br>Tunnel and HTTPS"]
  github["GitHub<br>[External system]<br>Actions, GHCR, Releases, extensions"]
  reader -- "Reads with the app" --> system
  operator -- "Starts a release" --> github
  github -- "Deploys the release<br>[self-hosted runner]" --> system
  system -- "Holds the tunnel open<br>[outbound connection]" --> cloudflare
  system -- "Reads novels through the extensions<br>[HTTPS]" --> source
  system -- "Downloads the extensions and the APK of an update<br>[HTTPS]" --> github
  system -- "Completes the sign-in<br>[OAuth2]" --> google
  system -- "Sends pushes<br>[HTTPS]" --> fcm
  system -- "Searches GIFs<br>[HTTPS, JSON]" --> klipy
  system -- "Sends mail<br>[SMTP]" --> smtp
  classDef person stroke-width:3px
  classDef container stroke-width:2px
  classDef external stroke-dasharray:6 4
  class reader,operator person
  class system container
  class source,google,fcm,klipy,smtp,cloudflare,github external
```

The C4 diagrams of these guides share one key: a person has a thick stroke and rounded ends, a container or a system a plain stroke, an external system a dashed stroke and a store is a cylinder. Every arrow points from the element that acts, and its label says what it does, with the protocol in brackets.

The novels come from the sites the app reads through its extensions, and members report them to the server, as [Sheet reports](../features/sheets.md) describes; the ingestion that mirrored [chikari.moe](https://chikari.moe) into the database is gone, as [Novel ingestion](../features/ingestion.md) recalls. The API still offers a Google sign-in through an OAuth2 round trip, which no client shows since the web site became a download page; the app signs in with an email and a password only. Firebase Cloud Messaging carries the pushes of the bell and of direct messages to Android devices, and the server sends none without a Firebase key. KLIPY answers the GIF search of the comments and messages, and the API stands between the app and KLIPY so that the key stays on the server. An SMTP server, Gmail's in `application.yml`, sends the welcome mail of an account.

Cloudflare brings the public HTTPS traffic in: `cloudflared` keeps an outbound connection to it, so the server opens no port on its router. GitHub plays four parts. Its Actions build a release when the operator starts one, GHCR keeps the images of the release and a self-hosted runner on the server deploys them. When the app changes, its APK is attached to the GitHub release, and the app downloads it from there when its update prompt offers a newer version, as [Releases and deployment](../operations/deployment.md#the-update-prompt-of-the-app) explains. Its repository [novel-realm/extensions](https://github.com/novel-realm/extensions) holds the extensions: the app downloads them to read the sites, and the API reads their index to check the sheets members report, as [Extensions](../features/extensions.md) explains.

## Containers

Inside the system, six containers share the work: two clients, the API, the database, the volume of the uploads and the tunnel. Every container but the app runs in the Docker Compose project `novelrealm` on one server, as [Configuration](../operations/configuration.md) details service by service.

The following diagram shows the containers and how they reach each other and the main external systems (the key is under the [context diagram](#context)):

```mermaid
flowchart LR
  accTitle: Containers of Novel Realm
  accDescr: The reader uses the Android app and downloads it from the web site. The app reads novels from their sites through its extensions and calls the API through Cloudflare and the cloudflared tunnel, the web site relays its requests to the API through nginx and the API stores its data in PostgreSQL and its images in the uploads volume. The API sends pushes through Firebase Cloud Messaging, which delivers them to the app, and completes the Google sign-in.
  reader(["Reader<br>[Person]"])
  subgraph system["Novel Realm [Software system]"]
    app["Android app<br>[Container: Kotlin, Jetpack Compose]<br>Every feature of the product"]
    web["Web site<br>[Container: nginx, React bundle]<br>Serves the site, relays the API"]
    tunnel["cloudflared<br>[Container: Cloudflare tunnel]<br>Brings public traffic in"]
    api["API<br>[Container: Spring Boot, Java 25]<br>Serves the contract, runs the jobs"]
    db[("Database<br>[Container: PostgreSQL 18]<br>Every table")]
    uploads[("Uploads<br>[Container: Docker volume]<br>Avatars, banners, images")]
  end
  cloudflare["Cloudflare<br>[External system]"]
  fcm["Firebase Cloud Messaging<br>[External system]"]
  source["Novel sites<br>[External systems]"]
  google["Google<br>[External system]"]
  reader -- "Reads with" --> app
  reader -- "Downloads the app<br>[browser]" --> web
  app -- "Calls and listens<br>[HTTPS, JSON, SSE, bearer token]" --> cloudflare
  app -- "Reads novels through the extensions<br>[HTTPS]" --> source
  cloudflare -- "Forwards<br>[tunnel]" --> tunnel
  tunnel -- "Forwards<br>[HTTP]" --> api
  web -- "Relays /api/ and /uploads/<br>[HTTP]" --> api
  api -- "Reads and writes<br>[JDBC]" --> db
  api -- "Writes and serves<br>[files]" --> uploads
  api -- "Sends pushes<br>[HTTPS]" --> fcm
  fcm -- "Delivers pushes" --> app
  api -- "Completes the sign-in<br>[OAuth2]" --> google
  classDef person stroke-width:3px
  classDef container stroke-width:2px
  classDef external stroke-dasharray:6 4
  class reader person
  class app,web,tunnel,api,db,uploads container
  class cloudflare,fcm,source,google external
```

The Android app runs on the reader's phone and holds every feature of the product. It sends its requests over HTTPS to the public address of the API, with its token in the `Authorization: Bearer` header. While it is on screen, it keeps streams of server-sent events open: one for the messages of the account, and one for the discussion of the chapter being read. Cloudflare passes those requests down the tunnel that `cloudflared` holds, and `cloudflared` forwards them to the API on the Compose network, at `api:8080`. Where each public hostname of the tunnel leads is set in the Cloudflare dashboard rather than in the repository, as [The Cloudflare tunnel](../operations/configuration.md#the-cloudflare-tunnel) explains. When the app is closed, the pushes of Firebase Cloud Messaging reach the phone instead.

The web site is a React bundle that Vite builds and nginx serves from the `web` container, published on a port of the server. nginx also relays `/api/` and `/uploads/` to the API, so the browser and the API share one origin. The web site is one page today, which offers the APK of the latest release; it is the skeleton of a future web app, and every feature of the product is the app's. In development, the Vite dev server serves the site in nginx's place and the browser calls the API on its own port, which the CORS settings of the API allow, as [Configuration](../operations/configuration.md#compose-files) describes.

The API is one Spring Boot application on Java 25, in the `api` container. It serves the OpenAPI contract both clients are generated from and runs the scheduled jobs. It is also the only container that reaches the database, the mail server and the services of Google, Firebase and KLIPY. PostgreSQL 18 holds every table in the volume `postgres18_data`, and the uploaded images live as files in the volume `uploads_data`, which the API serves under `/uploads/`. [The API and its modules](api.md) opens the API up, and [The data model](data.md) the database.

## Quality goals

The app keeps its library, its marks and its history in a database of the phone, which the sync copies to the server, reads the text of a chapter from its source and keeps downloaded chapters on the phone, for the times the source or the API cannot be reached; the chapters the ingestion mirrored before its removal keep their text in the database. The record [Keep a local copy of the novels of one source](../decisions/0005-keep-a-local-copy-of-the-novels-of-one-source.md) weighs this choice against reading the source live.

One server runs everything. A single Compose project holds the API, the database, the web site and the tunnel, deployed by a runner on the same machine and backed up every night to its disk. The API runs as one instance, which is why its streams and its sign-in counters can live in memory. [Self-host on one server](../decisions/0010-self-host-on-one-server.md) records the trade-off, and [Releases and deployment](../operations/deployment.md) the way it runs.

Two clients come from one contract. The API describes its endpoints in a committed OpenAPI file, from which the app generates its Kotlin client at every build and the web site its TypeScript types. A change of the API therefore shows in both clients before it ships. [The API contract](contract.md) explains the chain and the check of breaking changes, which matters because an installed app cannot be forced to update at once.

The app is the only client of the features: the web site presents it, offers it to download, and does nothing more. A feature of the product is therefore described from the app's side in the [feature guides](../features/reading.md).

## The architecture guides

[The API and its modules](api.md) explains the modular monolith, its events, its streams and its gate tests, and [The API contract](contract.md) how the clients are generated from it. [The data model](data.md) draws the schema domain by domain, and [Security and privacy](security.md) follows sessions, privacy, moderation and uploads across every part. [The Android app](mobile.md) and [The web site](web.md) describe the layers of each client, and the [Glossary](glossary.md) maps the words of the product to their labels in the interface and their names in the code.
