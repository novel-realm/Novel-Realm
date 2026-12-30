package com.novelrealm.mobile.feature.settings.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.settings.PreferencePage
import java.io.IOException
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class License(val entry: String, val name: String)

private val fontNotice = Regex("""assets/[^/]+/fonts/([^/]+)/(?:OFL|Copyright)\.txt""")

private fun notice(entry: String): License? = licenseName(entry)?.let { name -> License(entry, name) }

internal fun licenseName(entry: String): String? = when {
    entry.startsWith("META-INF/androidx/") && entry.endsWith("/LICENSE.txt") ->
        "AndroidX · " + entry.substringBeforeLast('/').substringAfterLast('/')
    entry.startsWith("assets/cards/credits/") && entry.endsWith(".txt") ->
        entry.substringAfterLast('/').removeSuffix(".txt")
    entry == "assets/okhttp/NOTICE-public-suffix-list.txt" -> "OkHttp · Public Suffix List"
    else -> fontNotice.matchEntire(entry)?.groupValues?.get(1)?.replaceFirstChar(Char::titlecase)
}

@Composable
internal fun LicensesScreen(onBack: () -> Unit, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    LicensePage(NrTopBarSpec(stringResource(R.string.settings_licenses_title), onBack), modifier = modifier,
        read = { zip ->
            zip.entries().asSequence().mapNotNull { notice(it.name) }.sortedBy { it.name }.toList()
        }) { list, inset ->

        LazyColumn(Modifier.fillMaxSize().padding(inset)) {
            items(list, key = { it.entry }) { item ->
                TextPreferenceWidget(item.name, onPreferenceClick = { onOpen(item.entry) })
            }
        }
    }
}

@Composable
internal fun LicenseTextScreen(route: LicenseTextRoute, navigation: LicenseTextNavigation,
    modifier: Modifier = Modifier) {
    val license = notice(route.entry)
    LicensePage(NrTopBarSpec(license?.name ?: stringResource(R.string.settings_license_title), navigation.onBack),
        modifier = modifier, read = { zip ->
            val entry = license?.entry ?: throw IOException()
            val credit = zip.readTextEntry(entry)

            if (entry.endsWith("/Copyright.txt")) credit + "\n" + zip.readTextEntry("assets/cards/fonts/OFL.txt")
            else credit
        }) { text, inset ->

        Column(Modifier.padding(inset).verticalScroll(rememberScrollState()).padding(NrSpace.lg)) {
            SelectionContainer { NrText(NrTextRole.Secondary, text) }
        }
    }
}

@Composable
private fun <T> LicensePage(bar: NrTopBarSpec, read: (ZipFile) -> T, modifier: Modifier = Modifier,
    content: @Composable (T, androidx.compose.foundation.layout.PaddingValues) -> Unit) {
    val path = LocalContext.current.applicationInfo.sourceDir
    var attempt by remember { mutableIntStateOf(0) }
    val currentRead by rememberUpdatedState(read)
    val result by produceState<Result<T>?>(null, path, bar.title, attempt) {
        value = null
        value = readLicense(path, currentRead)
    }

    val phase = when {
        result == null -> NrPhase.Loading(NrSkeletonPattern.Text)
        result?.isFailure == true -> NrPhase.Error(NrMessage(
            stringResource(R.string.settings_licenses_unavailable_message), "",
            NrMessageActionSpec(stringResource(R.string.common_retry), { attempt++ })))
        else -> NrPhase.Content
    }

    PreferencePage(bar, modifier, NrScreenFeedback(phase)) { pad ->
        result?.getOrNull()?.let { content(it, pad) }
    }
}

private fun ZipFile.readTextEntry(path: String): String {
    val entry = getEntry(path) ?: throw IOException()

    return getInputStream(entry).bufferedReader().use { it.readText() }
}

private suspend fun <T> readLicense(path: String, read: (ZipFile) -> T,
    dispatcher: CoroutineDispatcher = Dispatchers.IO): Result<T> = withContext(dispatcher) {
    try {
        Result.success(ZipFile(path).use(read))
    } catch (error: IOException) {
        Result.failure(error)
    }
}
