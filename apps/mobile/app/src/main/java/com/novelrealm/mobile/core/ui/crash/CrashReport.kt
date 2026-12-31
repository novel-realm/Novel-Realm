// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.ui.crash

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.R
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RETENTION_MILLIS = 24 * 60 * 60 * 1000L

internal fun debugInfo(): String = """
    App version: ${BuildConfig.VERSION_NAME}
    Android version: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
    Device model: ${Build.MANUFACTURER} ${Build.MODEL}
""".trimIndent()

internal suspend fun Context.crashReportChooser(
    io: CoroutineDispatcher = Dispatchers.IO,
): Intent = withContext(io) {
    val folder = File(cacheDir, "crashes").apply { mkdirs() }
    val cutoff = System.currentTimeMillis() - RETENTION_MILLIS

    folder.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }

    val report = File.createTempFile("NovelRealm-", ".txt", folder)

    report.writeText(debugInfo() + "\n\n" + crashTrace(packageName))

    val uri = FileProvider.getUriForFile(this@crashReportChooser, "$packageName.updates", report)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    Intent.createChooser(send, getString(R.string.common_share))
}

// The process that crashed has usually exited. Its AndroidRuntime record carries both its name and its old PID.
private fun crashTrace(packageName: String): String = runCatching {
    val process = ProcessBuilder("logcat", "-b", "crash", "-d", "-v", "brief", "AndroidRuntime:E", "*:S").start()

    try {
        process.inputStream.bufferedReader().useLines { safeTrace(packageName, it) }
    } finally {
        process.destroy()
    }
}.getOrDefault("")

private val runtime = Regex("""E/AndroidRuntime\(\s*(\d+)\): (.*)""")
private val exception = Regex("""(?:Caused by: )?([\w.$]+(?:Exception|Error))(?::.*)?""")
private val frame = Regex("""at [\w.$<>-]+\.[\w$<>-]+\((?:[\w.$-]+:\d+|Unknown Source|Native Method)\)""")

// Only structural lines survive. Exception messages, request logs and arbitrary continuations are private.
internal fun safeTrace(packageName: String, lines: Sequence<String>): String = buildString {
    var process: String? = null

    for (line in lines) {
        val (pid, text) = runtime.matchEntire(line)?.destructured ?: continue

        when {
            text.startsWith("FATAL EXCEPTION:") -> process = null
            text.startsWith("Process:") -> process = pid.takeIf { text == "Process: $packageName, PID: $pid" }
            pid == process -> {
                val part = text.trim()
                val type = exception.matchEntire(part)?.groupValues?.get(1)

                if (type != null) appendLine(type)
                else if (frame.matches(part)) appendLine(part)
            }
        }
    }
}
