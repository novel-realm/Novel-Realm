# The web site

The web site in `apps/web` is a React 19 application in TypeScript, built by Vite. TanStack Query holds the server state, React Router routes it in data mode, zod parses the data the contract leaves untyped (the error bodies) and Tailwind CSS 4 with the shadcn primitives styles it. It holds two things: the public page, which presents the app in French and English and offers the APK of its latest release, and the admin space, where an administrator follows and moderates the community. The catalogue, the library, the reader, the bell and the profile it once held are gone, since the app covers them, and a future web app would start from the same layers, typed access to the API, tests and checks. This page describes how its code is organised and how the contract reaches a screen; [apps/web/README.md](../../apps/web/README.md) says how to run and test it.

## Layers

The sources live in `src/`, with `main.tsx`, the entry `index.html` loads, and `vite-env.d.ts`, the types of Vite, at its root. The following table gives what each layer holds:

| Layer | Holds |
|---|---|
| `app` | The start of the application (`bootstrap/`: the query client and the providers) and the router (`router/`: the route tree and the error boundary). |
| `pages/<domain>` | One route module per page, `<name>.page.tsx`, which the router loads lazily and which composes features. |
| `features/<domain>/<feature>` | The screens and their parts, grouped by domain. `features/release/landing` is the public page and the privacy policy, and `features/admin/` holds one feature per page of the admin space, beside what they share. |
| `modules/<subject>` | What no domain owns and several need, each behind an `index.ts` entry, such as `session`: who is signed in, the sign-in and the gate of the admin space. |
| `components/<subject>` | Presentational components, such as `async-region`, `data-table` and `chart`; `components/primitives/` holds the shadcn primitives as the shadcn CLI writes them. |
| `hooks` | Hooks of the interface. The layer is empty today. |
| `lib/<subject>` | Code outside React: the API transport (`api/`), the route paths (`routing/`), the configuration (`config/`), the errors, the languages (`i18n/`) and the styling helpers. |
| `locales` | The catalogs of texts of the admin space, which `mise web:i18n` writes. |
| `styles` | The stylesheet `index.css` and its tokens, which [Design system](../design/design-system.md) describes. |

A domain is named after a business module of the API, such as `release`; `admin` is the exception, since its pages answer for every module. `eslint.config.js` lists the domains the rule `web-no-cross-domain-imports` keeps apart, and `admin` is not among them: its features import each other through their `index.ts`.

The following diagram shows how the layers import each other. Each arrow goes to the next layer down that a layer imports; a layer also imports layers further down, such as `app` importing `lib`, which the diagram leaves out for clarity.

```mermaid
flowchart TB
  accTitle: Layers of the web site
  accDescr: main.tsx starts app, which loads the pages. Pages compose features, which use modules. Modules use components, which use hooks and lib. The API transport in lib is typed by the generated schema.
  main["main.tsx"] --> app["app"]
  app --> pages["pages"]
  pages --> features["features"]
  features --> modules["modules"]
  modules --> components["components"]
  components --> hooks["hooks"]
  components --> lib["lib"]
  lib --> schema["lib/api/schema.d.ts"]
```

The Weaver check `web-lint` holds these imports with the rules `web-app-imported-by-main-only`, `web-shared-layers-import-no-feature`, `web-modules-imported-by-their-entry`, `web-module-boundaries`, `web-layers-read-what-they-name` and `web-no-cross-domain-imports`, and the check `web-cycles` holds `web-no-import-cycle` with dependency-cruiser. The other checks whose name starts with `web-` run the remaining tools, among them ast-grep, knip, jscpd and the bundle budget, and [Configuration](../operations/configuration.md#the-web-site-build) lists each tool with its check.

## Folders inside a feature

Inside a feature, a module or a shared component, files sit in kind folders, and the suffix of a file names its kind, such as `release.queries.ts` in `hooks/` or `download-link.tsx` in `ui/`. A large feature first splits into subjects, each with its own kind folders: the public page has one per section, such as `hero` and `feed`, and one per thing the sections share, such as `captures` and `language`. Tests live outside `src/`, in `__tests__/`.

The following table gives where each kind of file lives, with an example from the code:

| Kind | Folder | Example |
|---|---|---|
| Route modules | `pages/<domain>/` | `pages/release/landing.page.tsx` |
| Components | `ui/` | `features/release/landing/download/ui/download-link.tsx` |
| Hooks, queries and writes | `hooks/` | `features/release/landing/download/hooks/release.queries.ts` |
| Code outside React | `lib/` | `lib/styling/class-names.ts` |
| Types, constants, shared state | `types/`, `constants/`, `state/` | `features/release/landing/language/state/language.provider.tsx` |
| Unit tests | `__tests__/unit/`, mirroring `src/` | `__tests__/unit/features/release/landing/screen/ui/landing-screen.test.tsx` |
| End-to-end journeys | `__tests__/e2e/specs/` | `__tests__/e2e/specs/landing.spec.ts` |

The Weaver check `web-folders` holds the layers and the folders (rules `web-closed-layer-list`, `web-layers-hold-what-they-name`, `web-one-name-per-folder-kind`, `web-index-only-as-module-entry`, `web-six-files-per-folder`, `web-files-or-folders-not-both` and `web-no-bucket-folder`), and the check `web-naming` the names (rules `web-kebab-case-file-names`, `web-file-suffix-table` and `web-unit-test-mirrors-source`), with the suffixes of each kind folder listed in `tools/ci/linters/web/check-naming.mjs`. The reviewer rules `web-folders-name-a-subject` and `files-name-their-role` judge what the checks cannot, such as whether a name fits what the file does. Two places follow their generator: `src/components/primitives/` is written by the shadcn CLI, which `components.json` points there, and `src/lib/api/schema.d.ts` by `mise web:api-types`.

## From the contract to a screen

The contract reaches a screen in three steps. `src/lib/api/` is a thin typed transport over `fetch`: `call(method, path, options)` takes its path, parameters, body and response types from `schema.d.ts`, which `mise web:api-types` generates from `apps/api/openapi.json`, sends the request with the cookie of a session, when there is one, and turns a failure into an `ApiError`; `readOptions(path, options)` builds the TanStack Query definition of a `GET`, keyed on the path and its parameters, so two reads of one operation share one cache entry wherever they are declared. A feature or a module declares its reads in a `*.queries.ts` beside the operations it calls, or in `src/lib/queries/` when several domains read them, and its writes in a `*.mutations.ts`, which update or invalidate the reads they change. A component reads through a hook and renders its loading and error states with `AsyncRegion` from `src/components/async-region/`. The public page follows this path with one exception: `latestReleaseQuery` in `release.queries.ts` reads `GET /api/releases/latest`, a public operation, but `DownloadLink` shows neither loading nor error. It leads to the latest release on GitHub until the server names an APK, so the button works at once, and on a server that runs no release.

The admin space alone signs in, with an email and a password: the API sets the session cookie, which JavaScript cannot read, and `AdminGate` reads the profile it opens to let an administrator in or lead back to the sign-in. [The API contract](contract.md) explains how the contract and its types are produced, and [Add an endpoint](../contributing/add-an-endpoint.md) walks through a new operation from the API to both clients.

The rule `web-query-keys-beside-fetchers` of the check `web-lint` and the reviewer rules `web-api-from-contract`, `web-external-data-parsed` and `web-no-server-state-copies` hold this path. The check `web-api-types` fails when `schema.d.ts` is behind the contract.

## The languages

The site speaks French and English. A browser set to French reads French, and any other reads English, which `preferredLanguage` in `src/lib/i18n/` decides for the two parts of the site; each part then keeps its texts its own way.

The public page holds its texts in the `constants/` of each section, once per language. It loads no catalog, so that a first visit stays light.

The admin space goes through [Lingui](https://lingui.dev), which `lingui.config.js` sets up. A text is written in English where it shows, with the macro `t`, or `plural` for a count; a record of labels holds descriptors, written with `msg` and read with `i18n.t`. `t` asks for the text at once, so it never sits at the top level of a module, which runs before the language is chosen: Lingui throws there. `mise web:i18n` collects the texts into `src/locales/en/messages.po` and `src/locales/fr/messages.po`, and the French is then written by hand in the second. The build fails on a text without its French, and `catalogs.gate.test.ts` on a catalog behind the code.

`LanguageProvider` of the admin space reads the language chosen on this browser, activates its catalog with `activateLanguage` and renders the space again when it changes. `activateLanguage` also sets the `lang` of the document, which the client of the API sends as `Accept-Language`. The dates, the numbers and the names of languages come from formatters built by `perLanguage`, which gives the one of the language in use.

## The public page

`LandingScreen` composes the page from its sections. `PublicFrame` surrounds it and the privacy policy with the bar and with `LanguageProvider`, which holds their language: the bar switches it for the visit, and it stays from one page to the other.

The captures of the app live in `src/assets/landing/`, one file per screen, language and theme, such as `library-fr-dark.webp`. `Capture` picks the file: the language is the one of the page, and the theme the one of the device, as for the colours, which [Design system](../design/design-system.md#the-web-site) describes. They show the accounts and the books of a demonstration server. A new capture replaces the file of the same name, and a new screen adds its name to `CaptureName` and its description to `captures.constants.ts`.

The phones and the rift are drawn in the page rather than in the captures. The class `phone` of `src/styles/index.css` puts a body around a capture, sized by `--phone-width`; `TurnedPhone` stacks its outline in depth to give the first one its side. `riftGap` and `riftWall` compute the polygons of the rift from the bends listed in `rift.constants.ts`.

## The privacy policy

`PrivacyScreen` shows the policy at `/privacy`, which the footer of the public pages leads to. Its text is in `privacy/constants/privacy.constants.ts`, once per language, with the day it last changed: a change of the text changes that day.

The policy states facts the code decides, so a change of one of these changes the page in the same commit:

- the backups are kept 14 days, `BACKUP_KEEP_DAYS` in `tools/server/backup.sh`;
- the copy of a reported content is kept 90 days after the decision, in `ReportQueueService`, or 180 days without one, `pending-evidence-days` in the `application.yml` of the API;
- `ProfileService.deleteAccount`, and what listens to `AccountDeletedEvent`, choose what the deletion of an account erases and what it leaves under « Compte supprimé »;
- the admin space shows of a private conversation only the reported message, through `CaseThreadService`;
- the outside services are Firebase and Gmail, Cloudflare, KLIPY and GitHub, and the app holds no tool of analytics nor of crash reports.

## The admin space

`AdminSpace` gives the document the colours of the space, and `AdminShell` draws the header and the rail around the page: the header holds the search, the language, the theme and the account, the same on every page. A page is an `AdminPage`, whose own line holds the title, the tabs of its subject and the filters, and a `PageRegion`, which shows a read as it waits, fails or answers. What the pages share sits in features of its own: `scope` for the period and the group, `metrics` for the figures and their chart, `actions` for the actions of moderation, which a message at the bottom of the page says and undoes. [Administration](../features/administration.md) explains what the pages show.

A `DataTable` shows as many rows as fill the screen under what stands above it, so that a page does not scroll, and its pager leads to the others; `FittedRows` gives the same number to a list the API pages. A table that starts too low for five rows fills a screen of its own instead.

The charts are drawn in SVG by `components/chart`, without a library: bars for a figure by day, a line over the period before, and a curve of shares. The keyboard reads them day by day with the arrows, and the tables under them hold the numbers.

## Routes

`src/lib/routing/paths.constants.ts` lists the paths of the site, and `src/app/router/routes/app.routes.tsx` builds the route tree from them. The public page answers at `/`, the privacy policy at `/privacy`, the admin space under `/admin`, whose tree is in `admin.routes.tsx`, and a loader sends any other path to the public page, so that the links of the former site still land on a page.
