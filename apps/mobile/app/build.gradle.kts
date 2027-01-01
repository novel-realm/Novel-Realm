import dev.detekt.gradle.Detekt
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Properties
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.openapi.generator)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.sqldelight)
}

// The base URL of the API, set without editing this file. Precedence: -Pnovelrealm.baseUrl, then local.properties
// (never committed), then the default of the build type. The flag wins over the file because it describes one build,
// while the file describes a habit of the machine: the other way round, a forgotten local address would ship in a
// release APK. The release alone defaults to production, for an installed APK to work away from the home network. Every
// other build defaults to the local stack: one started without a word on its server must not write among the members.
//   emulator         http://10.0.2.2:8080/
//   phone over USB   http://localhost:8080/ with `adb reverse tcp:8080 tcp:8080`
//   phone over Wi-Fi http://<LAN-IP-of-the-machine>:8080/
// These local addresses are plain http: res/xml/network_security_config.xml lets every build reach the first two, and
// only the debug build reaches a LAN address.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

val productionApi = "https://novel-api.iap.software/"
val localApi = "http://localhost:8080/"

fun apiBaseUrl(default: String): String {
    val raw = (project.findProperty("novelrealm.baseUrl") as String?)
        ?: localProperties.getProperty("novelrealm.baseUrl")
        ?: default

    val trimmed = raw.trim()

    // Without a scheme the app builds and installs, then crashes at launch with an obfuscated trace: fail here instead.
    require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        """
        novelrealm.baseUrl must start with http:// or https://, got "$trimmed".
        Fix it in local.properties (never committed), for example:
          novelrealm.baseUrl=http://localhost:8080/   phone over USB (with adb reverse tcp:8080 tcp:8080)
          novelrealm.baseUrl=http://10.0.2.2:8080/    emulator
        """.trimIndent()
    }

    // Retrofit refuses a base URL that does not end with a slash.
    return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
}

// The Firebase app of Novel Realm, which push notifications reach the phone through. The values are public by nature,
// every APK carries them, so they are written here; a key of local.properties (never committed) overrides each one, to
// point a build at another Firebase project. The app reads no google-services.json and applies no google-services
// plugin: NovelRealmApp initializes Firebase from these BuildConfig fields, and a build whose values are blank has no
// push, nothing else missing.
//   novelrealm.firebase.projectId, novelrealm.firebase.applicationId, novelrealm.firebase.apiKey,
//   novelrealm.firebase.senderId
val firebaseValues: Map<String, String> = mapOf(
    "FIREBASE_PROJECT_ID" to ("projectId" to "novel-realm-4f080"),
    "FIREBASE_APPLICATION_ID" to ("applicationId" to "1:1057879941740:android:84678e41ab996d6eb9ae49"),
    "FIREBASE_API_KEY" to ("apiKey" to "AIzaSyA36E1utlRda9-yxQ6N_SFh52A0k_QpsZ0"),
    "FIREBASE_SENDER_ID" to ("senderId" to "1057879941740"),
).mapValues { (_, keyAndDefault) ->
    val (key, default) = keyAndDefault
    (localProperties.getProperty("novelrealm.firebase.$key") ?: default).trim()
}

abstract class ReleaseDate : ValueSource<String, ValueSourceParameters.None> {
    override fun obtain(): String = LocalDate.now(ZoneOffset.UTC).toString()
}

// The version of a release, which the Release workflow passes as -Pnovelrealm.version=1.3.0 (mise app:release).
// versionCode follows from it, 1.3.0 giving 10300, so that each release installs over the last: Android refuses an
// update whose versionCode is not higher. A build without the flag is a development build, "dev", below every release.
val releaseVersion: String? = (project.findProperty("novelrealm.version") as String?)?.trim()

val releaseVersionCode: Int = releaseVersion?.let { version ->
    val parts = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(version)?.destructured

    requireNotNull(parts) { "novelrealm.version must read major.minor.patch, such as 1.3.0, got \"$version\"." }

    val (major, minor, patch) = parts.toList().map(String::toInt)

    require(minor < 100 && patch < 100) { "novelrealm.version $version: minor and patch must stay below 100." }

    major * 10_000 + minor * 100 + patch
} ?: 1

// A signing value from local.properties, else from the environment of the Release workflow, which has no such file.
fun signingValue(key: String, variable: String): String? = localProperties.getProperty(key) ?: System.getenv(variable)

android {
    namespace = "com.novelrealm.mobile"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.novelrealm.mobile"
        minSdk = 26
        targetSdk = 36

        versionCode = releaseVersionCode
        versionName = releaseVersion ?: "dev"

        val date = releaseVersion?.let { providers.of(ReleaseDate::class) {}.get() }.orEmpty()
        buildConfigField("String", "RELEASE_DATE", "\"$date\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "BASE_URL", "\"${apiBaseUrl(localApi)}\"")
        // The index of the extensions (site and theme files) the app downloads silently, from the repository
        // novel-realm/extensions, which this one pins as the submodule extensions/.
        buildConfigField(
            "String",
            "EXTENSIONS_INDEX_URL",
            "\"https://raw.githubusercontent.com/novel-realm/extensions/main/index.json\"",
        )
        firebaseValues.forEach { (field, value) -> buildConfigField("String", field, "\"$value\"") }
    }

    // The languages of res/xml/locales_config.xml, and none of the libraries' others, so the app never shows a system
    // dialog or a library string in a language the app itself does not speak.
    androidResources {
        localeFilters += listOf("en", "fr")
    }

    // The release signing key, declared only when local.properties or the environment names it. Android installs an
    // update only when it carries the same signature as the installed app, so losing or changing this key strands
    // every user. `mise release:setup` writes the four lines on the owner's machine and the secrets of the workflow:
    //   novelrealm.storeFile=/home/me/.config/novelrealm/release.jks   (NOVELREALM_STORE_FILE; relative to the project root)
    //   novelrealm.storePassword=...                                   (NOVELREALM_STORE_PASSWORD)
    //   novelrealm.keyAlias=novelrealm                                 (NOVELREALM_KEY_ALIAS)
    //   novelrealm.keyPassword=...                                     (NOVELREALM_KEY_PASSWORD)
    val releaseKeystore = signingValue("novelrealm.storeFile", "NOVELREALM_STORE_FILE")
        ?.let { rootProject.file(it) }
        ?.takeIf { it.exists() }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = signingValue("novelrealm.storePassword", "NOVELREALM_STORE_PASSWORD")
                keyAlias = signingValue("novelrealm.keyAlias", "NOVELREALM_KEY_ALIAS")
                keyPassword = signingValue("novelrealm.keyPassword", "NOVELREALM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            buildConfigField("String", "BASE_URL", "\"${apiBaseUrl(productionApi)}\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            // Without a release key, fall back to the debug key so that a release build can be installed and measured
            // on a development phone. Such an APK must never be distributed: the debug key is public and expires.
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                logger.warn(
                    "NovelRealm: release build signed with the DEBUG key " +
                        "(no novelrealm.storeFile in local.properties, no NOVELREALM_STORE_FILE). " +
                        "Fine for testing on your own phone, never for distribution."
                )
                signingConfigs.getByName("debug")
            }
        }

        // The builds of the :baselineprofile module, which its plugin completes from the release (profileable, not
        // debuggable): benchmarkRelease is the one it measures, named "Novel Realm Bench" by src/benchmarkRelease/res,
        // and nonMinifiedRelease the one it profiles on an emulator. Both install as their own app beside the real
        // one, so a run on a phone never replaces its Novel Realm nor signs it out. They are signed with the debug key.
        listOf("benchmarkRelease", "nonMinifiedRelease").forEach { name ->
            create(name) {
                initWith(getByName("release"))
                buildConfigField("String", "BASE_URL", "\"${apiBaseUrl(localApi)}\"")
                applicationIdSuffix = ".benchmark"
                signingConfig = signingConfigs.getByName("debug")
                matchingFallbacks += "release"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // What the unit tests share, such as the rule that swaps the main dispatcher, lives in src/testFixtures: a file of
    // src/test is a test of one source file, and the naming check holds it to that.
    testFixtures {
        enable = true
    }
    // The screenshot tests render with the resources of the app, under Robolectric's native graphics.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Gradle gives a test process 512 MB unless told: the suite, its screenshots included, fills it.
                it.maxHeapSize = "1536m"
                // Draws shadows and clipped shapes as a device does, rather than the software approximation.
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                // Robolectric downloads the Android it runs by itself: through the mirror of settings.gradle.kts too.
                it.systemProperties["robolectric.dependency.repo.url"] =
                    "https://maven-central.storage-download.googleapis.com/maven2"
            }
        }
    }
}

// The local database of a profile, Mihon's: the tables and queries of src/main/sqldelight become the Kotlin of
// com.novelrealm.mobile.core.database, generated under build/generated at every build. The 3.38 dialect gives the
// queries RETURNING and the ON CONFLICT upserts, and the asynchronous API lets the driver run them off the main thread.
sqldelight {
    databases {
        create("Database") {
            packageName = "com.novelrealm.mobile.core.database"
            dialect(libs.sqldelight.sqlite.dialect338)
            srcDirs("src/main/sqldelight")
            generateAsync = true
        }
    }
}

// The screenshots of the kit and of the main screens, committed so that a change of the toolchain or of the design
// system shows as a reviewed image diff: `./gradlew :app:recordRoborazziDebug` writes them, and
// `./gradlew :app:verifyRoborazziDebug` fails on any pixel that moved. A plain testDebugUnitTest renders them only.
roborazzi {
    outputDir = layout.projectDirectory.dir("src/test/screenshots")
}

// The limits of the project's Kotlin code, on top of detekt's defaults: config/detekt/detekt.yml.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    baseline = rootProject.file("config/detekt/baseline.xml")
}

// The plain detekt task runs without type resolution, which skips the rules that need it, LongParameterList among
// them: `detekt` also runs the type-resolved analysis of the app, its unit tests and their fixtures.
tasks.named("detekt") {
    dependsOn("detektDebug", "detektDebugUnitTest", "detektDebugTestFixtures")
}

// The client of the API, generated at every build from the contract the API commits, apps/api/openapi.json: Retrofit
// interfaces in com.novelrealm.client.api, kotlinx.serialization models in com.novelrealm.client.model. It lands under
// build/generated, is never committed, and is registered as generated sources, which Android Lint leaves out; the
// detekt tasks leave it out below. The app owns its Retrofit, OkHttp and Json, so of the generator's supporting files
// only CollectionFormats.kt, which the interfaces import, is kept.
val apiContract = layout.projectDirectory.file("../../api/openapi.json")

val generateApiClient = tasks.register<GenerateTask>("generateApiClient") {
    group = "openapi tools"
    description = "Generates the Kotlin client of the API from apps/api/openapi.json."
    generatorName = "kotlin"
    library = "jvm-retrofit2"
    inputSpec = apiContract
    packageName = "com.novelrealm.client"
    apiPackage = "com.novelrealm.client.api"
    modelPackage = "com.novelrealm.client.model"
    removeOperationIdPrefix = true
    cleanupOutput = true
    generateApiTests = false
    generateModelTests = false
    generateApiDocumentation = false
    generateModelDocumentation = false
    globalProperties = mapOf("apis" to "", "models" to "", "supportingFiles" to "CollectionFormats.kt")
    configOptions = mapOf(
        "serializationLibrary" to "kotlinx_serialization",
        "useCoroutines" to "true",
        // `suspend fun list(): List<LibraryEntryResponse>`: a failure throws HttpException, which safeApiCall catches.
        "useResponseAsReturnType" to "false",
        // Instants stay ISO strings, as in the hand-written DTOs, and need no contextual serializer.
        "dateLibrary" to "string",
        "enumPropertyNaming" to "UPPERCASE",
        // A value a newer API adds to an enum decodes as UNKNOWN_DEFAULT_OPEN_API instead of failing the whole response:
        // an installed app keeps working when the server ships a new notification type, say.
        "enumUnknownDefaultCase" to "true",
        // The files sit at the root of the directory that AGP registers as a source folder.
        "sourceFolder" to "",
    )
    // A free-form JSON object, such as the preferences of a user, is a JsonObject rather than an `Any` that
    // kotlinx.serialization cannot decode.
    typeMappings = mapOf("object" to "JsonObject")
    importMappings = mapOf("JsonObject" to "kotlinx.serialization.json.JsonObject")
}

// Of the submodule extensions/, the pinned copy of novel-realm/extensions, the app reads the index, themes/, sites/ and the logos of icons/, at the
// root of its assets: the files it falls back on offline, or before its first download. Its scripts, schemas and README
// stay out of the APK.
val extensionAssets = tasks.register<Sync>("extensionAssets") {
    from(rootProject.file("../../extensions")) {
        include("index.json", "themes/*.json", "sites/**/*.json", "icons/*.png", "icons/*.webp")
    }
}

// AGP sets the output directories, build/generated/kotlin/generateApiClient and build/generated/assets/extensionAssets,
// the same for every variant.
androidComponents {
    onVariants { variant ->
        variant.sources.kotlin?.addGeneratedSourceDirectory(generateApiClient, GenerateTask::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(extensionAssets) { it.destinationDirectory }
    }
}

tasks.withType<Detekt>().configureEach {
    exclude("com/novelrealm/client/**")
    exclude { it.file.path.contains("/build/generated/sqldelight/") }
}

// Left out of what detekt reports on, the client must still resolve in its type-resolved analysis: without it, every
// call into the client is unresolved, and the rules that need types report false findings on the code that uses it, a
// redundant `suspend` among them. The tasks read it from the compiled classes of the app, as a friend module, since the
// compiler builds the client and the app as one module: a property of the client smart casts as it does there.
// BuildConfig is Java, compiled apart by javac. The plugin sets their libraries once the project is evaluated, so this
// adds to them afterwards; the plain detekt task has none.
afterEvaluate {
    val kotlinClasses = tasks.named<KotlinJvmCompile>("compileDebugKotlin").flatMap { it.destinationDirectory }
    val javaClasses = tasks.named<JavaCompile>("compileDebugJavaWithJavac").flatMap { it.destinationDirectory }
    tasks.withType<Detekt>().matching { it.name != "detekt" }.configureEach {
        libraries.from(kotlinClasses, javaClasses)
        friendPaths.from(kotlinClasses)
    }
}

// Every configuration resolves to the versions that app/gradle.lockfile records, so that a transitive move, a library
// pulling a newer Compose say, shows as a reviewed diff of that file: after a change of the catalog or of the
// dependencies below, `./gradlew :app:dependencies :baselineprofile:dependencies --write-locks` writes it again.
dependencyLocking {
    lockAllConfigurations()
}

// AGP gives the test fixtures to the device tests too, and Robolectric with them: Compose's test rule then takes the
// device for a Robolectric run and fails every test on a Looper cast. The screenshot tooling stays on the JVM.
configurations.named("androidTestImplementation") {
    exclude(group = "org.robolectric")
    exclude(group = "io.github.takahirom.roborazzi")
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.okhttp.brotli)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.androidx.webkit)
    implementation(libs.jsoup)
    implementation(libs.quickjs)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.string.similarity)
    implementation(libs.kotlinx.serialization.json)

    // The local database: the driver over the bundled SQLite, and the flows and suspending calls of the queries.
    implementation(libs.sqldelight.androidx.driver)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.sqldelight.coroutines)
    implementation(libs.sqldelight.async)
    // The local backup, Mihon's .tachibk: protobuf messages in a gzip file.
    implementation(libs.kotlinx.serialization.protobuf)
    implementation(libs.okio)

    // Push notifications: Firebase Cloud Messaging without the google-services plugin, and WorkManager for the catch-up
    // of missed notifications and the polling of a phone without Google Play services.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.work.runtime.ktx)

    // Installs the baseline profile of the APK on the phones whose store or installer does not, and lets the
    // :baselineprofile module install and measure it (BaselineProfileMode.Require).
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    // The trace sections from the tap that opens a screen to its first frame with content (core/ui/opening).
    implementation(libs.androidx.tracing)

    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // Without this decoder Coil shows a GIF frozen on its first frame; GifImage.kt builds the requests that use it.
    implementation(libs.coil.gif)
    // The member's notes of a novel, written in Markdown and rendered as Mihon renders its Markdown.
    implementation(libs.markdown.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // The Compose compiler plugin applies to every source set, test fixtures included, and needs the runtime there.
    testFixturesImplementation(platform(libs.androidx.compose.bom))
    testFixturesImplementation(libs.androidx.compose.ui)
    testFixturesImplementation(libs.junit)
    testFixturesImplementation(libs.kotlinx.coroutines.test)
    // The API fakes of src/testFixtures implement the Retrofit interfaces, whose signatures use these types.
    testFixturesImplementation(libs.retrofit)
    testFixturesImplementation(libs.okhttp)
    testFixturesImplementation(libs.kotlinx.serialization.json)
    // The in-memory database of the unit tests, on the JVM's SQLite rather than the phone's.
    testFixturesImplementation(libs.sqldelight.sqlite.driver)
    // The screenshot rule and application of src/testFixtures render under Robolectric and draw images with Coil.
    testFixturesImplementation(libs.androidx.compose.ui.test.junit4)
    testFixturesImplementation(libs.robolectric)
    testFixturesImplementation(libs.roborazzi)
    testFixturesImplementation(libs.coil.compose)
    testFixturesImplementation(libs.androidx.core)
    testImplementation(libs.turbine)
    testImplementation(libs.sqldelight.sqlite.driver)
    // The screenshot tests: their runner and device come from Robolectric, the capture from ScreenshotRule.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // The architecture gate tests (ArchitectureGateTest, ScreenAnatomyGateTest) read the sources with Konsist.
    testImplementation(libs.konsist)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.leakcanary.android)
}
