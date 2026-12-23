# The web site

The web site in `apps/web` is a React 19 application in TypeScript, built by Vite. TanStack Query holds the server state, React Router routes it in data mode, zod parses the data the contract leaves untyped (the error bodies) and Tailwind CSS 4 with the shadcn primitives styles it. Today it is one page, which presents the app in French and English and offers the APK of its latest release; the catalogue, the library, the reader, the bell, the profile and the admin page it once held are gone, since the app covers them. What stays is a skeleton for a future web app: its layers, its typed access to the API, its tests and its checks. This page describes how its code is organised and how the contract reaches a screen; [apps/web/README.md](../../apps/web/README.md) says how to run and test it.

## Layers

The sources live in `src/`, with `main.tsx`, the entry `index.html` loads, and `vite-env.d.ts`, the types of Vite, at its root. The following table gives what each layer holds:

| Layer | Holds |
|---|---|
| `app` | The start of the application (`bootstrap/`: the query client and the providers) and the router (`router/`: the route tree and the error boundary). |
| `pages/<domain>` | One route module per page, `<name>.page.tsx`, which the router loads lazily and which composes features. |
| `features/<domain>/<feature>` | The screens and their parts, grouped by domain. `features/release/landing`, the public page, is the only one today. |
| `modules/<subject>` | What no domain owns and several need, each behind an `index.ts` entry. The layer is empty today. |
| `components/<subject>` | Presentational components, such as `async-region`, `icon` and `logo`; `components/primitives/` holds the shadcn primitives as the shadcn CLI writes them. |
| `hooks` | Hooks of the interface. The layer is empty today. |
| `lib/<subject>` | Code outside React: the API transport (`api/`), the route paths (`routing/`), the configuration (`config/`), the errors and the styling helpers. |
| `styles` | The stylesheet `index.css` and its tokens, which [Design system](../design/design-system.md) describes. |

A domain is named after a business module of the API: the public page lives in `release`, after the module `release` of the API. `eslint.config.js` lists the domains the rule `web-no-cross-domain-imports` keeps apart; the list still names the domains of the former site, and only matters once a second domain has features.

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

The site signs nobody in today. The API still accepts the session cookie of a browser and still offers the Google sign-in, so a future web app can bring the sign-in back; [The API contract](contract.md) explains how the contract and its types are produced, and [Add an endpoint](../contributing/add-an-endpoint.md) walks through a new operation from the API to both clients.

The rule `web-query-keys-beside-fetchers` of the check `web-lint` and the reviewer rules `web-api-from-contract`, `web-external-data-parsed` and `web-no-server-state-copies` hold this path. The check `web-api-types` fails when `schema.d.ts` is behind the contract.

## The public page

`LandingScreen` composes the page from its sections. `LanguageProvider` holds its language, French for a browser set to French and English for any other, which the bar switches for the visit; the texts of a section sit in its `constants/`, once per language.

The captures of the app live in `src/assets/landing/`, one file per screen, language and theme, such as `library-fr-dark.webp`. `Capture` picks the file: the language is the one of the page, and the theme the one of the device, as for the colours, which [Design system](../design/design-system.md#the-web-site) describes. They show the accounts and the books of a demonstration server. A new capture replaces the file of the same name, and a new screen adds its name to `CaptureName` and its description to `captures.constants.ts`.

The phones and the rift are drawn in the page rather than in the captures. The class `phone` of `src/styles/index.css` puts a body around a capture, sized by `--phone-width`; `TurnedPhone` stacks its outline in depth to give the first one its side. `riftGap` and `riftWall` compute the polygons of the rift from the bends listed in `rift.constants.ts`.

## Routes

`src/lib/routing/paths.constants.ts` lists the paths of the site, and `src/app/router/routes/app.routes.tsx` builds the route tree from them. The public page answers at `/`, and a loader sends any other path there, so that the links of the former site, such as `/profil` where the Google sign-in of the API returns, still land on a page.
