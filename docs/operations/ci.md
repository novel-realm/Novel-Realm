# Continuous integration

The GitHub Actions workflows of `.github/workflows/` run the checks of the repository on every pull request to `main` and every push to it, and two more workflows publish and deploy the releases. Every job reaches the commands of the repository through their mise tasks, as a developer does, and installs its tools from `mise.toml`, so CI and a laptop run the same commands with the same versions; the reviewer rule `workflows-call-mise-tasks` keeps it so. The workflows are adapted from the owner's Adaptive project: an orchestrator that finds what a change touches and runs the gates of each part, one reusable workflow per application, composite setup actions in `.github/actions/`, a per-commit report that never fails, and Dependabot for the actions.

## The workflows

The following diagram shows how the orchestrator, `ci.yml`, turns a change into the gates of the parts it touches and one result:

```mermaid
flowchart LR
  accTitle: The jobs of the CI orchestrator
  accDescr: A pull request or a push to main starts the job that detects the changed parts. It gates the reusable workflows of the API, the app, the web site and the images, and the repository-wide jobs of the diff linters, the shell scripts, the tooling and the commits. The CI result job reads every outcome.
  event(["Pull request or push to main"]) --> changes["Detect changed parts"]
  changes --> api["ci-api.yml"]
  changes --> mobile["ci-mobile.yml"]
  changes --> web["ci-web.yml"]
  changes --> images["ci-images.yml"]
  changes --> linters["Diff linters"]
  changes --> shell["Shell"]
  changes --> tooling["Tooling"]
  changes --> commits["Commits"]
  api --> result["CI result"]
  mobile --> result
  web --> result
  images --> result
  linters --> result
  shell --> result
  tooling --> result
  commits --> result
```

The following table gives the role and the trigger of each workflow file:

| File | Role | Trigger |
|---|---|---|
| `ci.yml` | The orchestrator: detects the changed parts with `dorny/paths-filter`, calls their gates and runs the repository-wide jobs; `CI result` is the one required check | pull request to `main`, push to `main`, by hand |
| `ci-api.yml` | The API: compilation and every test with Testcontainers on the runner's Docker, the OpenAPI contract gate included; the breaking changes of the contract as a warning and a comment | called by `ci.yml` |
| `ci-mobile.yml` | The app: detekt, then compilation, unit tests with the Konsist gates and Android Lint, even when detekt failed | called by `ci.yml` |
| `ci-web.yml` | The web site: Prettier, types, ESLint and its structure checks; vitest with coverage; API types, build and bundle budget | called by `ci.yml` |
| `ci-images.yml` | The production images of `docker-compose.yml` build; nothing is pushed, since `release.yml` pushes the images of a release | called by `ci.yml` |
| `workflow-security.yml` | zizmor on the workflows and actions, with its online audits | pull request or push touching `.github/` |
| `e2e-web.yml` | Playwright against the development stack, started with a throwaway `.env` and a seeded catalogue | by hand |
| `release.yml` | A release: the next version, a signed APK when the app changes, the images pushed to GHCR, the tag and the GitHub release, then `deploy.yml`; [Releases and deployment](deployment.md) explains it | by hand, on `main` |
| `deploy.yml` | Deploys a release on the server, through its self-hosted runner | called by `release.yml`; by hand, with a tag |

The following table gives each job of `ci.yml`, when it runs, the commands it runs and what fails it:

| Job of `ci.yml` | Runs when | Commands | Fails on |
|---|---|---|---|
| API | `apps/api/`, `db/` or the shared files changed | `mise run api:test`; on a pull request, `mise run api:breaking --base <base>` | a compile error or a failing test; the breaking changes only warn |
| Mobile | `apps/mobile/`, the contract, `tools/tasks/_lib/android.sh` | `mise run app:lint`, `mise run app:test` | either task; the reports are kept |
| Web | `apps/web/`, the contract, the web linters | `mise run web:format --check`, `mise run web:lint` with `LINT_BASE`, `mise run web:test`, `mise run web:build` | any of them |
| Images | a Dockerfile, the build files, `apps/web/nginx.conf`, `docker-compose.yml` | `docker/build-push-action` with `push: false` | an image that does not build |
| Diff linters | every change with a base | `mise run tools:lint --base <base> --head <head>`: the diff checks Weaver declares in `.weaver/project/checks.json`, those whose files the change touches | any of them |
| Shell | scripts, `tools/tasks/`, `.github/`, the shell configuration | `mise run lint:shell --base <base> --head <head>`, `mise run lint:workflows` | ShellCheck, shfmt, jactionlint, zizmor |
| Tooling | `tools/`, `.weaver/` or the shared files | `mise run tools:test` | a failing test |
| Commits | pull requests | `mise run tools:pr-description` on the description, then `mise run tools:commits --base <base> --head <head>` into the job summary and one comment | a description that names the agent which wrote the change; the commits that would fail the per-commit checks are only listed |
| CI result | always | reads the results of every job above | a failed or cancelled gate; a gate skipped because its part did not change passes |

The shared files are `mise.toml`, `ci.yml` and the `setup-mise` action, whose change runs every gate. The range of a change is the pull request's base and its merge commit, or the commit before the push and the commit pushed. On a pull request, a new push cancels the run in progress; on `main`, runs are never cancelled, and only those runs write the Gradle, npm and mise caches that later pull requests read. Every task the workflows call exists in `tools/tasks/`, and `mise tasks` lists them. On a runner, where `CI` is set, `app:lint` and `app:test` give Gradle 4 GB rather than the 2 GB of `apps/mobile/gradle.properties`, which the checks of the app fill.

## Conventions

The workflows and composite actions of `.github/` are judged by Weaver and by the Diff linters job. The `workflows` check of `.weaver/project/checks.json` runs jactionlint, zizmor and `tools/ci/linters/workflows/check-workflows.mjs` on every change to `.github/`, under its `workflows-*` rules, and the reviewer rules `workflows-least-privilege`, `workflows-untrusted-values-as-data`, `workflows-no-bot-commits`, `workflows-main-writes-caches` and `workflows-call-mise-tasks` of `.weaver/llm/rules.json` cover what needs judgement. `mise lint:workflows` runs the two tools on the whole of `.github/`.

## What the owner sets on GitHub

Every job uses the `GITHUB_TOKEN` with the permissions it declares. The only secrets are the release key of the app, which the APK job of `release.yml` reads and which `mise release:setup` sends, as [Set up the deployment](../runbooks/set-up-the-deployment.md) describes. The following table gives what the owner sets on GitHub, and why:

| Where | Setting | Why |
|---|---|---|
| Branch protection or a ruleset on `main` | The status check `CI result` (shown as `CI / CI result`) and pull requests required; the review of the code owners off. | `CI result` is the one check that sums up every gate, and GitHub does not let a single maintainer approve their own pull request. |
| Settings, Actions, General | Workflow permissions "Read repository contents", "Allow GitHub Actions to create and approve pull requests" off, and approval required for the workflows of every outside contributor; "Require actions to be pinned to a full-length commit SHA" may be turned on too. | The server runs a self-hosted runner. `mise release:setup` sets the first three. |
| Settings, Code security | Dependabot alerts and Dependabot security updates on. | `.github/dependabot.yml` opens weekly version updates for the GitHub Actions only, after a cooldown of 7 days, and the Gradle, npm and Docker dependencies get only the security pull requests. A Dependabot pull request is merged with squash, since its commit messages carry a body, which the per-commit checks refuse. |
| `.github/CODEOWNERS` | `OWNER_LOGIN` replaced with the owner's GitHub login, at sign included. | The file marks the oversight files that agents never edit, so that a pull request touching them asks for the owner's review. |
