package com.novelrealm.mobile.core.data.card.store.session

import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.network.ApiResult
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CardProblemsTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles.of(temp.root, temp.root, 1) }
    private val refusal = ApiResult.Error(HTTP_NOT_FOUND, "", reason = "QUOTE_NOT_FOUND")

    private fun TestScope.phone() = CardDisk(files, 1, StandardTestDispatcher(testScheduler), { "Style $it" }) { true }

    @Test
    fun dismissingAnOfflineRefusalAfterRestartLeavesTheNextOneVisible() = runTest {
        val opened = phone()
        val issues = CardProblems(opened)

        issues.report(refusal)
        opened.close()

        assertNull(issues.pending.first())

        val back = CardProblems(phone())
        val first = requireNotNull(back.pending.first())

        assertEquals(refusal.reason, first.reason)
        back.report(refusal)
        back.dismiss(first.id)

        assertEquals(HTTP_NOT_FOUND, back.pending.first()?.code)
    }

    @Test
    fun aLateRefusalCannotRecreateAnErasedAccount() = runTest {
        val opened = phone()
        val issues = CardProblems(opened)
        issues.report(refusal)
        opened.close()

        CardDisk.erase(files, 1)
        issues.report(refusal)

        assertFalse(files.root.exists())
    }
}
