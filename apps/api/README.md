# Novel Realm API

The API of Novel Realm, a Spring Boot 4.2 application in Java 25 on PostgreSQL 18, with Spring Data JPA and Spring Security. It serves the Android app of `apps/mobile` and the web site of `apps/web` under `/api/**`, and describes itself in the OpenAPI contract `openapi.json`, which both clients are generated from. It is one application split into business modules and technical libraries that Spring Modulith verifies; [The API and its modules](../../docs/architecture/api.md) describes them, and [The API contract](../../docs/architecture/contract.md) the contract.

## Requirements

The API builds with the Gradle wrapper of this folder, which runs on the JDK 21 that `mise.toml` pins (`mise install` at the repository root installs it) and compiles the API with the Temurin 25 of its toolchain, which Gradle downloads once into `~/.gradle/jdks` when the machine has none. Docker runs the development stack and the tests: the tests that need a database start their own PostgreSQL with Testcontainers. `mise dev:doctor` says what the machine still lacks.

## Run

`mise stack:up` at the repository root runs the API in a container at http://localhost:8080, from the sources of this folder mounted into it, with `./gradlew bootRun` and the database of the stack. `mise stack:restart-api` restarts it after a change, which recompiles the code changed since it started, and `mise stack:logs api` follows its log.

The container opens a debugger port, 5005, on `127.0.0.1` only. `mise api:debugger` waits until the API accepts a debugger on it, and the VS Code launch configuration "API: attach (stack)" starts the stack, waits that way and attaches.

`./gradlew bootRun` from this folder also runs the API on the host, against the database of the stack on port 5433, which are the defaults of `application.yml`. Stop the API of the stack first, since both listen on port 8080, and export the variables of `.env`, since the mail account has no default. [Configuration](../../docs/operations/configuration.md) lists every variable.

## Check

The following table gives the commands of the API, run from the repository root, with the Weaver check that runs the same thing at the end of an agent's task:

| Command | What it runs | Weaver check |
|---|---|---|
| `mise api:build` | Compiles the API and its tests. | `api-gradle` |
| `mise api:test` | Compiles the API and runs all its tests, the gate tests included. Docker must run. | none: the API job of CI runs it |
| `mise api:openapi` | Rewrites `openapi.json` from the controllers, through `OpenApiContractGateTest`. Docker must run. | `api-contract`, which compares instead of writing |
| `mise api:breaking --base <commit>` | Lists, with oasdiff, the breaking changes of `openapi.json` since a commit, `HEAD` by default. | `api-breaking`, which flags them for the owner |
| `mise api:coverage` | Runs the tests with JaCoCo and writes the coverage report, to open in a browser at `apps/api/build/reports/jacoco/test/html/index.html`, with its XML beside it. Docker must run. | none: read by hand, with no threshold |
| `mise api:module-graph` | Rewrites the graph of the modules in `docs/architecture/api.md`, through `ModuleGraphGateTest`. | none: `mise api:test` runs the test |

The diff checks of the Java code, `api-packages`, `jvm-naming`, `jvm-comments`, `jvm-spacing`, `jvm-english` and `jvm-test-counts`, run the linters of `tools/ci/linters/jvm/`; the table of [AGENTS.md](../../AGENTS.md) gives the command of each.

## Tests

The tests live under `src/test/java/`, in the package of the class they test, and the `review` module shows the three kinds. `ReviewServiceTest` is a plain unit test with Mockito, `ReviewControllerTest` a `@WebMvcTest` of the controller with `MockMvcTester` and `ReviewRepositoryTest` a `@DataJpaTest` that imports `PostgresContainerConfiguration`. That configuration, in `src/testFixtures/`, starts one `postgres:18.7` container for the whole run, created from `db/init/01_init.sql` like the development database.

The gate tests check no single class but the rules of the whole API, so they sit at the root package `com.novelrealm`; [Tests of the API](../../docs/architecture/api.md#tests-of-the-api) says what each one holds. `ModularityGateTest`, `ArchitectureGateTest` and `ModuleGraphGateTest` read the code without a database, while `OpenApiContractGateTest` and `EventStreamGateTest` start the API on the PostgreSQL container.

`-PgateModule=<module>` narrows the architecture gates to the violations of one module or library, such as `./gradlew test --tests com.novelrealm.ArchitectureGateTest -PgateModule=review` from this folder.
