# Novel Realm on the web

The web site of Novel Realm, a React 19 application in TypeScript built by Vite. It holds the public page, which presents the app and offers the APK of its latest release, read from `GET /api/releases/latest`, and the admin space at `/admin`, which [Administration](../../docs/features/administration.md) explains. Both are in French and in English. [The web site](../../docs/architecture/web.md) describes its layers, its folders and how the API contract reaches its screens.

## Requirements

Node 24, which `mise.toml` pins (`mise install` at the repository root), and the dependencies of this folder, installed with `npm install` here. The development stack runs the site in its own container; the checks, the tests and the build run on the host from `node_modules`.

The following table gives the toolchain of the site; the exact versions live in `package.json`:

| Part | What it uses |
|---|---|
| Language | TypeScript 6 in strict mode, React 19 |
| Build | Vite 8, Tailwind CSS 4 through its Vite plugin |
| Libraries | TanStack Query 5 (server state), React Router in data mode, zod (untyped data), Radix and shadcn primitives, Hugeicons |
| Tests | Vitest with jsdom and Testing Library, Playwright |
| Checks | ESLint 10 with typescript-eslint and the local plugin of `eslint/`, ast-grep, Prettier, knip, dependency-cruiser, jscpd |

## Run

`mise stack:up` at the repository root serves the site at http://localhost:5173 with hot reload, against the API of the stack. Outside the stack, `npm run dev` starts the same Vite server on the host; it calls the API named by `VITE_API_URL` in `.env.development`, http://localhost:8080.

A production build is `npm run build`, which writes `dist/`; the production image of `Dockerfile` serves it with nginx, which relays `/api/` and `/uploads/` to the API, as [Compose files](../../docs/operations/configuration.md#compose-files) describes.

## Check

The following table gives the checks of the site, run from the repository root:

| Command | What it runs |
|---|---|
| `mise web:lint` | `tsc -b`, ESLint, the tests of the local ESLint rules and of the ast-grep rules, the folder, naming and ast-grep checks of the change, dependency-cruiser and knip. |
| `mise web:test` | The unit tests with their coverage. |
| `mise web:build` | The API types against the contract, the build, then the bundle budget. |
| `mise web:format` | Prettier on the sources and the tests; `--check` only lists the files it would change. |
| `mise web:api-types` | Regenerates `src/lib/api/schema.d.ts` from `apps/api/openapi.json`; `--check` only tells whether it is current. |
| `mise web:i18n` | Collects the texts of the admin space into `src/locales/`, where their French is written, as [The languages](../../docs/architecture/web.md#the-languages) explains. |
| `mise web:e2e` | The Playwright tests, against the running stack. |

Each task runs a script of `package.json`, which also runs alone from this folder: `npm run typecheck`, `npm run lint`, `npm run lint:rules`, `npm run lint:structure`, `npm run lint:deps`, `npm run lint:unused`, `npm run lint:duplication`, `npm test`, `npm run test:coverage`, `npm run api:check`, `npm run bundle:check` and `npm run e2e`.

The tools of the checks read their configuration from this folder, which the guard `protected-files` keeps to the owner. [The web site build](../../docs/operations/configuration.md#the-web-site-build) lists each file of configuration with the Weaver check that runs it.

## Recipes

[Add an endpoint](../../docs/contributing/add-an-endpoint.md) shows how a page reads and writes the API. The two recipes below add a page and a feature.

### Add a page

1. Add its path to `src/lib/routing/paths.constants.ts`.
2. Write `src/pages/<domain>/<name>.page.tsx`, which exports `Component` and composes the features of the page.
3. Add the route to `src/app/router/routes/app.routes.tsx` with `lazy: () => import('@/pages/<domain>/<name>.page')`.

### Add a feature

1. Create `src/features/<domain>/<feature>/`, where `<domain>` is the API module whose operations it calls.
2. Put its files in the kind folders that [The web site](../../docs/architecture/web.md) describes, and export what pages use from its `index.ts`.
3. Mirror each source file you test under `__tests__/unit/features/<domain>/<feature>/`.

## Tests

The unit tests live in `__tests__/unit/` and run with Vitest in jsdom. `__tests__/support/` holds what they share: `stub-api.ts` answers `fetch` by route, and `render-with-client.tsx` renders with a fresh query client and a memory router.

The end-to-end tests live in `__tests__/e2e/` and run Playwright against the running development stack, at http://localhost:5173 or at `E2E_BASE_URL`. They open the public page, whose download button leads to the APK of a deployed server or, on a development stack, to the releases on GitHub. Install the browser once with `npx playwright install chromium`.
