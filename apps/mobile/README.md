# Novel Realm for Android

The native Android client of Novel Realm, written in Kotlin with Jetpack Compose and Material 3. It is the client with every feature of the project, beside the web site of `apps/web`: it talks to the Spring Boot API of `apps/api` over `/api/**`, through a client generated from the API's contract, and its interface is in French. The [README](../../README.md) of the repository says what it does, and the guides of [docs/features/](../../docs/features/) follow each feature end to end. [The Android app](../../docs/architecture/mobile.md) describes its layers and its structure, and the [Design system](../../docs/design/design-system.md) its visual identity.

## Requirements

`mise dev:setup` at the repository root installs what the app needs and asks first: the Android SDK packages (platform 36.1, build tools, platform tools), the emulator with a virtual device named `NovelRealm`, and `local.properties` pointing at the SDK. `mise dev:doctor` says what is still missing. Android Studio is not required; open `apps/mobile` in it if you prefer.

The following table gives the toolchain of the app; the exact versions live in `gradle/libs.versions.toml`:

| Part | What it uses |
|---|---|
| Language | Kotlin 2.2, Jetpack Compose, Material 3 |
| Build | Android Gradle Plugin 9.1 with its built-in Kotlin support, Gradle 9.3 through the wrapper |
| SDK | `compileSdk` 36.1, `targetSdk` 36, `minSdk` 26 (Android 8.0) |
| Libraries | Retrofit and OkHttp with kotlinx.serialization, behind the client that openapi-generator writes from `apps/api/openapi.json`; Navigation 3, Coil (covers, animated GIFs), AndroidX Security (encrypted token storage); Firebase Cloud Messaging (push notifications) and WorkManager (downloads, the sync of reading progress, the catch-up of missed notifications) |
| Tests | JUnit, Konsist for the architecture gates, Compose UI tests on a device; Macrobenchmark and UI Automator in the `baselineprofile` module |

## Run

Start the stack first (`mise stack:up` at the repository root), then:

```bash
mise app:emulator   # start the virtual device and wait for it to boot, if no device is connected
mise app:run        # build the debug app, install it on the device and launch it
mise app:logs       # follow the logs of the app (logcat)
```

`mise app:run` starts the emulator itself when needed, or uses a phone plugged in over USB with debugging on. It runs `adb reverse tcp:8080 tcp:8080`, so that `localhost:8080` on the device is the API of the stack, and builds the app for `http://localhost:8080/`. `mise app:run --api <url>` builds it for another API.

The address of the API is compiled into the app, and a build without one talks to the production API: [The Android app build](../../docs/operations/configuration.md#the-android-app-build) says where the address comes from and lists the addresses for an emulator, a phone over USB and a phone on Wi-Fi. The same section says how the four Firebase values that give the app its push notifications are set and overridden.

## Check

The following table gives the checks of the app, run from the repository root:

| Command | What it runs |
|---|---|
| `mise app:lint` | detekt on the Kotlin of the app, with the Compose rules: `config/detekt/detekt.yml` on top of the defaults. |
| `mise app:test` | The unit tests, the Konsist gates of `app/src/test/` and Android Lint. |

The limits of size and complexity are configured in `config/detekt/detekt.yml`, which the Weaver check `mobile-detekt` runs (rule `mobile-detekt-passes`); `config/detekt/baseline.xml` holds the debt that came before it. The guard `protected-files` keeps both files to the owner, and the reviewer rule `size-and-complexity` judges what detekt has no rule for.

Unit tests live in `app/src/test/`, with the Konsist gates `ArchitectureGateTest`, `ScreenAnatomyGateTest` and `BackupRulesGateTest` at its root, and instrumented tests in `app/src/androidTest/`. `LoadOrderGateTest`, in the package `loadorder`, reads the compiled classes instead, and fails when a value may be read before it is set.

A release build runs from this folder with `./gradlew :app:assembleRelease`. Without a release key in `local.properties` it is signed with the debug key, which serves to measure a release on your own phone; [The Android app build](../../docs/operations/configuration.md#the-android-app-build) says how a distributed build is signed.

The versions that the build resolves, transitive ones included, are locked in `app/gradle.lockfile` and `baselineprofile/gradle.lockfile`. After a change of `gradle/libs.versions.toml` or of the dependencies of a build file, write them again from this folder with `./gradlew :app:dependencies :baselineprofile:dependencies --write-locks`, and commit their diff with the change: a library that moves another, Compose say, shows there.

## Measure

The `baselineprofile` module measures the app on a device and generates its baseline profile, with Macrobenchmark and UI Automator. It drives the `benchmarkRelease` build of the app: release code, profileable, signed with the debug key and installed as its own app, Novel Realm Bench (`com.novelrealm.mobile.benchmark`), beside the real one, so that a run on a phone never replaces the app nor signs it out. On their first launch the tests sign in with an account that the command passes as instrumentation arguments, so that no password is written in the sources, then ask the app to make up its library, so that every run starts from the same one:

```bash
cd apps/mobile
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pnovelrealm.baseUrl=http://localhost:8080/ \
  -Pandroid.testInstrumentationRunnerArguments.benchmarkEmail=<email> \
  -Pandroid.testInstrumentationRunnerArguments.benchmarkPassword=<password>
```

The following table gives the tests of the module:

| Test | What it measures |
|---|---|
| `StartupBenchmark` | The cold, warm and hot starts to the library, without compiled code and with the baseline profile of the APK: the time to initial and to full display. |
| `NavigationBenchmark` | The frames and the latency of opening Profil, the first of its kind in a new process. |
| `SocialJourneys` | The frames of the social screens, each journey also failing when its screen shows no content: opening and scrolling the Fil, a post and back, the post bubble and its quote drawer, the gallery of quote cards and La Forge, the favourite novels, the pinned quote and the shared shelves of the profile, the member lists, and opening and browsing the public profile of another member. None writes to the server. |
| `LibraryScreenJourneys`, `NovelScreenJourneys`, `ReaderScreenJourneys`, `HistoryScreenJourneys`, `ExploreScreenJourneys` | One journey per screen of the reading side, on the library the app made up: opening and scrolling the library, opening a novel from it and scrolling its chapters, resuming it in the reader, scrolling the text and the reader settings, opening History and resuming the novel read last, and the sources and the Migrer tab of Explorer. `ExploreScreenJourneys` also browses, searches and searches globally a source, which reads its site. A journey fails when its screen does not show its content. |
| `ProfileMessagesSettingsJourneys` | One journey per screen of the member's own space, each also failing when its screen shows no content: the profile, its tabs and its form, the notifications and their filter, the mailbox, its folders, a conversation and its composer, a new message, the settings of the messages, and the settings with their search and each of their pages. None writes to the server or changes a setting. |
| `BaselineProfileGenerator` | The start of the app to its library, which the baseline profile and the startup profile record, on an emulator of API 33 or later. |

The library the tests make up is the one of `core/data/seed`: 300 novels of 1,000 chapters, the library of the speed targets, on five shelves named `Seed 1` to `Seed 5`, under a source of its own that reaches no site, part of each novel read, with its history and the texts of the chapter read last and of the next one downloaded. It goes through the repositories, but the sync leaves its novels out, so it stays on the phone; only its five empty shelves reach the account. The app makes it up once, and a later run finds it in place. The same broadcast makes it up by hand for a check on a phone, on any build but the release:

```bash
adb shell am broadcast -a com.novelrealm.mobile.seed.GENERATE -p com.novelrealm.mobile --ei novels 300 --ei chapters 1000
```

Other arguments adjust a run: `benchmarkSeedNovels` and `benchmarkSeedChapters` size the library the tests make up, smaller for an emulator whose data partition the 300,000 chapters and the write-ahead log of their writes fill, `benchmarkSource` names the source the Explorer journeys browse (Chikari by default) and `benchmarkNovel` the title they search it for (Shadow Slave by default), `benchmarkIterations` sets the iterations of every measurement, 10 by default, `androidx.benchmark.suppressErrors=EMULATOR` lets the measurements run on an emulator, and `androidx.benchmark.dryRunMode.enable=true` runs each test once, to check its journey. The results, a JSON file and a Perfetto trace per iteration, land in `baselineprofile/build/outputs/connected_android_test_additional_output/`.

The opening journeys also measure what an opening costs the runtime and how long it makes the member wait. `ArtMetric` counts the class loading, verification and JIT of each one, `artClassLoadCount` and the like: much of it is code the baseline profile misses, little of it leaves the cost to composition and text. The app writes an asynchronous trace section, `open:reader`, `open:novel`, `open:newMessage`, `open:settings`, `open:profile` and `open:mailbox`, from the tap that pushes the screen's route to the first frame that draws its content (`app/src/main/java/com/novelrealm/mobile/core/ui/opening/OpeningTrace.kt`), and `TraceSectionMetric` reports it as `tapToReaderFirstMs` and the like: the latency of the opening rather than its worst frame. It reads the section from the app's process, so the Xiaomi, whose trace loses the RenderThread, reports it too. The reader opens where the reading of the novel stopped, from the resume button of the novel page (`openReader`) and from History (`resumeFromHistory`). The app also writes a section around its database work (`app/src/main/java/com/novelrealm/mobile/core/database/trace/TraceSection.kt`): `first:library`, `first:novel`, `first:reader`, `first:history` and `first:updates` from the start of a screen's view model to its first state with content, `write:favorite`, `write:readOne` and `write:readMany` around a write of the member, `db:open` around the open of a profile's database and `sync:applyChunk` around each chunk a pull applies; the journeys report the ones they run as `novelFirstMs` and the like. The page of a novel is read while its route is pushed (`RoutePreparation`), for 120 ms at most, so that its first frame holds its header and its rows.

The baseline profile of the app, `app/src/release/generated/baselineProfiles/baseline-prof.txt`, and its startup profile, `startup-prof.txt` beside it, are generated, never written by hand. Generate them again after a change of the screens or of a library, on an emulator of API 33 or later that reaches the development stack, with an account of its database:

```bash
cd apps/mobile
ANDROID_SERIAL=emulator-5554 ./gradlew :app:generateBaselineProfile \
  -Pnovelrealm.baseUrl=http://10.0.2.2:8080/ \
  -Pandroid.testInstrumentationRunnerArguments.benchmarkEmail=<email> \
  -Pandroid.testInstrumentationRunnerArguments.benchmarkPassword=<password>
```

The command runs `BaselineProfileGenerator` and every journey of the module but those the argument `notClass` names, such as the Explorer journeys that read a site, and their rule collects, three times, the code that the journey runs rather than measuring its frames, then merges it all: the profile covers each screen a journey visits. The release build compiles it into the APK, at `assets/dexopt/baseline.prof`, and into the dex metadata beside it, which `mise app:release` copies to `assets/art-profile/baseline.prof`; the startup profile orders the classes of the dex files for the start.

> [!NOTE]
> A Xiaomi phone needs three things. It asks to confirm each install over USB, Gradle's included. It drops the broadcasts that Macrobenchmark sends to the stopped app, to install its profile and to clear its shader cache, unless the app may start on its own: `adb shell cmd appops set com.novelrealm.mobile.benchmark 10008 allow`, the Autostart switch of its Security app. And its system trace loses the name of the app's RenderThread in some iterations, which fails the frame measurements: `benchmarkFrames=gfxinfo` reads the frames from `dumpsys gfxinfo` instead.

### The check before a release

`mise app:bench` measures the release on the phone before it ships, from the repository root, with the development stack up and the account of the journeys in two variables:

```bash
NOVELREALM_BENCH_EMAIL=<email> NOVELREALM_BENCH_PASSWORD=<password> mise app:bench
```

It refuses a phone whose battery is under 50 %, that charges, whose battery is at 35 °C or more, or that saves power, and says which: charging warms the phone and throttles it, so reach it over wireless debugging (`adb pair`, then `adb connect`) rather than USB. It then installs the release APK over the app as a member installs it, built by `mise app:release` at the version of the last tag, or given with `--apk`, and says whether ART compiled its profile at install (`speed-profile`) or queued it for its background compilation. An app that adb refuses to replace, one signed with another key, is never uninstalled. Novel Realm Bench and the tests are installed beside it, built for the API of `--api` or given with `--bench-apks`.

The journeys it runs are those of `baselineprofile/budgets.json`, 10 iterations each, their frames read from `dumpsys gfxinfo`. It writes `summary.txt` and `medians.json` to `.cache/agents/bench/<tag or commit>/`, and compares them with the latest earlier run of the same phone model, or with the run of `--base`. A journey offends when a median exceeds its budget, when its jank exceeds 5 % over 60 frames or more, or when a budgeted median grows by more than 20 % and 2 ms on the earlier run; an offending journey runs a second time, and the check fails only when it offends again, never on one run. Each budget caps the median of a metric of the JSON, the worst frame being read as `gfxFrameTime99thPercentileMs`: `dumpsys gfxinfo` gives no longest frame, so the frames over 50 ms and the frozen frames are left to a Perfetto trace of the journey.

`--emulator` runs the check on an emulator, for the check itself rather than for its numbers: it skips the battery, lets Macrobenchmark measure an emulator, turns off the task snapshots that crash the system server of the repository's emulator image, and fails only on a regression against the earlier runs of the emulator, the budgets being the phone's.
