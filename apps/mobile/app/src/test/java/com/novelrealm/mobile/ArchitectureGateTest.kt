package com.novelrealm.mobile

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

internal const val ROOT = "com.novelrealm.mobile"
private const val CLIENT = "com.novelrealm.client"

private val LAYERS = listOf("app", "feature", "core", "di")
private val ENTRY_POINTS = setOf("MainActivity", "NovelRealmApp")

// What each layer may import of the others; a layer always sees itself, feature isolation aside.
private val ALLOWED = mapOf(
    "app" to setOf("feature", "core", "di"),
    "feature" to setOf("core", "di"),
    "di" to setOf("core"),
    "core" to emptySet(),
)

private val CORE_CONCERNS = setOf(
    "network", "sitenetwork", "data", "database", "designsystem", "ui", "preference", "carddraw",
)

private val APP_SEES_OF_A_FEATURE = listOf("Route", "Navigation", "Screen")
private val GENERATED_APIS = listOf("$CLIENT.api", "$CLIENT.infrastructure")
private val HTTP_LIBRARIES = listOf("retrofit2", "okhttp3")

internal fun inPackage(name: String, prefix: String): Boolean = name == prefix || name.startsWith("$prefix.")

private fun reachesAny(name: String, prefixes: List<String>): Boolean = prefixes.any { inPackage(name, it) }

internal val KoFileDeclaration.packageName: String get() = packagee?.name.orEmpty()

internal val KoFileDeclaration.importNames: List<String> get() = imports.map { it.name }

/** The layer a package or an import belongs to, `app`, `feature`, `core` or `di`; null for the entry points. */
internal fun layerOf(name: String): String? = LAYERS.firstOrNull { inPackage(name, "$ROOT.$it") }

/** The package right under a layer: the feature of a `feature` package, the concern of a `core` one. */
private fun subjectOf(name: String, layer: String): String? {
    val prefix = "$ROOT.$layer."

    return if (name.startsWith(prefix)) name.removePrefix(prefix).substringBefore('.') else null
}

/** The main sources of the app; the generated client, under build/generated, is not the app's code and is left out. */
internal val productionFiles: List<KoFileDeclaration> by lazy {
    Konsist.scopeFromProduction(moduleName = "app", sourceSetName = "main").files
        .filter { file -> file.path.contains("/app/src/main/") }
}

/** One line per import of a file under [place] (a layer or a core concern) that [refused] says it may not have. */
private fun importsRefused(place: String, refused: (KoFileDeclaration, String) -> Boolean): List<String> =
    productionFiles.filter { inPackage(it.packageName, "$ROOT.$place") }.flatMap { file ->
        file.importNames.filter { refused(file, it) }.map { "${file.packageName}.${file.name} imports $it" }
    }

private fun importsRefused(places: List<String>, refused: (String) -> Boolean): List<String> =
    places.flatMap { place -> importsRefused(place) { _, imported -> refused(imported) } }

class ArchitectureGateTest {

    @Test
    fun theProductionSourcesAreRead() {
        assertTrue(productionFiles.any { it.name == "MainActivity" })
        assertTrue(productionFiles.none { inPackage(it.packageName, CLIENT) })
    }

    @Test
    fun eachLayerImportsOnlyTheLayersItMayUse() {
        val refused = LAYERS.flatMap { layer ->
            importsRefused(layer) { _, imported ->
                val target = layerOf(imported)
                target != null && target != layer && target !in ALLOWED.getValue(layer)
            }
        }

        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun aFeatureNeverImportsAnotherFeature() {
        val refused = importsRefused("feature") { file, imported ->
            layerOf(imported) == "feature" && subjectOf(imported, "feature") != subjectOf(file.packageName, "feature")
        }

        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun theShellSeesOnlyTheRouteNavigationAndScreenOfAFeature() {
        val refused = importsRefused(listOf("app")) { imported ->
            val name = imported.substringAfterLast('.')
            layerOf(imported) == "feature" && APP_SEES_OF_A_FEATURE.none { name.endsWith(it) }
        }

        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun coreHoldsItsClosedListOfConcerns() {
        val misplaced = productionFiles.filter { layerOf(it.packageName) == "core" }
            .filter { subjectOf(it.packageName, "core") !in CORE_CONCERNS }
            .map { "${it.packageName}.${it.name}" }

        assertEquals(emptyList<String>(), misplaced)
    }

    @Test
    fun dataNetworkAndCardDrawingHoldNoCompose() {
        val refused = importsRefused(listOf("core.data", "core.network", "core.sitenetwork", "core.carddraw")) {
            inPackage(it, "androidx.compose")
        }

        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun networkNeverReadsTheRepositoriesOrStores() {
        val refused = importsRefused(listOf("core.network", "core.sitenetwork")) { inPackage(it, "$ROOT.core.data") }

        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun theDesignSystemKnowsNothingOfTheProduct() {
        val product = listOf(
            "$ROOT.core.data", "$ROOT.core.network", "$ROOT.core.sitenetwork",
            "$ROOT.core.ui", "$ROOT.core.carddraw", CLIENT,
        )

        assertEquals(emptyList<String>(), importsRefused(listOf("core.designsystem")) { reachesAny(it, product) })
    }

    @Test
    fun sharedComposablesTakeValuesNotRepositories() {
        val data = listOf("$ROOT.core.data") + GENERATED_APIS

        assertEquals(emptyList<String>(), importsRefused(listOf("core.ui")) { reachesAny(it, data) })
    }

    @Test
    fun eachFileSitsInALayerOrIsAnEntryPoint() {
        val outside = productionFiles.filter { layerOf(it.packageName) == null }
            .filterNot { it.packageName == ROOT && it.name in ENTRY_POINTS }
            .map { "${it.packageName}.${it.name}" }

        assertEquals(emptyList<String>(), outside)
    }

    @Test
    fun onlyTheDataLayerAndTheContainerUseTheGeneratedApis() {
        val places = listOf(
            "app", "feature", "core.network", "core.sitenetwork", "core.designsystem", "core.ui", "core.carddraw",
        )

        assertEquals(emptyList<String>(), importsRefused(places) { reachesAny(it, GENERATED_APIS) })
    }

    @Test
    fun onlyNetworkDataAndTheContainerUseRetrofitAndOkHttp() {
        val places = listOf("app", "feature", "core.designsystem", "core.ui", "core.carddraw")

        assertEquals(emptyList<String>(), importsRefused(places) { reachesAny(it, HTTP_LIBRARIES) })
    }

    @Test
    fun aFeatureReachesTheContainerOnlyFromAViewModelFactory() {
        val refused = importsRefused("feature") { file, imported ->
            val fromFactory = imported == "$ROOT.di.appContainer" && file.name.endsWith("ViewModel")
            inPackage(imported, "$ROOT.di") && !fromFactory
        }

        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun theShellReachesTheContainerOnlyFromAViewModelFactory() {
        val refused = importsRefused("app") { file, imported ->
            val fromFactory = imported == "$ROOT.di.appContainer" && file.name.endsWith("ViewModel")
            inPackage(imported, "$ROOT.di") && !fromFactory
        }

        assertEquals(emptyList<String>(), refused)
    }

    /**
     * A screen that borrows the ViewModels of the one under it loses them at a rotation, which composes it first: what
     * the member wrote is gone, and a removal still waiting for its « Annuler » leaves later, unseen.
     */
    @Test
    fun noScreenBorrowsTheViewModelsOfAnother() {
        val owner = "androidx.lifecycle.ViewModelStoreOwner"

        assertEquals(emptyList<String>(), importsRefused(listOf("app", "feature")) { it == owner })
    }
}
