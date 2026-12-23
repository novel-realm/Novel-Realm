package com.novelrealm.mobile.core.ui.report

import androidx.compose.runtime.ReadOnlyComposable
import com.novelrealm.mobile.core.designsystem.report.NrReportReason
import com.novelrealm.client.model.ReportReason
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableSharedFlow
import com.novelrealm.client.model.Target as ReportKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class ReportTarget(val kind: ReportKind, val id: Long, val author: Long, val name: String,
    val blocked: Boolean = false, val deleted: Boolean = false) {
    /** A block already stands, or nobody is left behind the account: the server refuses a mute and a block. */
    val restrictable: Boolean get() = !blocked && !deleted

    fun encode() = Json.encodeToString(serializer(), this)

    companion object {
        fun decode(text: String) = Json.decodeFromString(serializer(), text)
    }
}

class Reporting internal constructor(private val current: () -> Long?) {
    val viewer get() = current()
    internal val requests = MutableSharedFlow<ReportTarget>(extraBufferCapacity = 1)

    internal fun open(target: ReportTarget) {
        requests.tryEmit(target)
    }

    fun member(id: Long, name: String) = open(ReportTarget(ReportKind.MEMBER, id, id, name))
}

internal interface ReportOwner {
    val reports: Reporting
}

private val unavailable = Reporting { null }

@Composable
@ReadOnlyComposable
internal fun reporting() = (LocalContext.current.applicationContext as? ReportOwner)?.reports ?: unavailable

internal fun NrReportReason.toApiReason() = ReportReason.valueOf(name)
