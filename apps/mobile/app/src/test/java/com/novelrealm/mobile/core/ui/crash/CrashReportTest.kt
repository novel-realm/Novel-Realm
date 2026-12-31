package com.novelrealm.mobile.core.ui.crash

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashReportTest {
    @Test
    fun onlyExceptionTypesAndFramesFromTheCrashedAppSurviveVerboseLogs() {
        val trace = """
            E/AndroidRuntime( 1234): Process: another.app, PID: 1234
            E/AndroidRuntime( 1234): java.lang.IllegalStateException: unrelated
            E/AndroidRuntime( 4321): Process: com.novelrealm.mobile, PID: 4321
            E/AndroidRuntime( 4321): java.io.IOException: https://site.example/a?signature=secret
            E/AndroidRuntime( 4321): Authorization: Bearer token
            E/AndroidRuntime( 4321): Cookie: session=secret
            E/AndroidRuntime( 4321): Set-Cookie: cf_clearance=secret
            E/AndroidRuntime( 4321): {"email":"mira@example.org","text":"private message"}
            E/AndroidRuntime( 4321): private continuation
            D/OkHttp( 4321): POST https://example.org?token=secret
            E/AndroidRuntime( 4321):     at com.novelrealm.mobile.Reader.open(Reader.kt:21)
            E/AndroidRuntime( 1234):     at another.app.Main.run(Main.kt:42)
            E/AndroidRuntime( 4321): Caused by: java.lang.SecurityException: secret
        """.trimIndent()

        assertEquals(listOf("java.io.IOException", "at com.novelrealm.mobile.Reader.open(Reader.kt:21)",
            "java.lang.SecurityException"), safeTrace("com.novelrealm.mobile", trace.lineSequence()).trim().lines())
    }
}
