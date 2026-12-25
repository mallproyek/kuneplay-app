package com.kuneplay.app.core.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class TelemetrySanitizerTest {

    @Test
    fun `sanitize strips emails, bearer tokens, query secrets, and user data paths`() {
        val raw = "Failed for user@example.com with Bearer eyJ123.abc.xyz at https://api.test/v1?api_key=TOPSECRET&q=1 in /data/user/0/com.kuneplay.app/files/db"
        val cleaned = TelemetrySanitizer.sanitize(raw)
        assertFalse(cleaned.contains("user@example.com"))
        assertFalse(cleaned.contains("eyJ123"))
        assertFalse(cleaned.contains("TOPSECRET"))
        assertFalse(cleaned.contains("/data/user/0"))
        assertTrue(cleaned.contains("[email-redacted]"))
        assertTrue(cleaned.contains("Bearer [redacted]"))
        assertTrue(cleaned.contains("api_key=[redacted]"))
    }

    @Test
    fun `sanitizeRouteName removes media IDs and keeps clean screen labels`() {
        assertEquals("details", TelemetrySanitizer.sanitizeRouteName("details/movie/550?title=Fight+Club"))
        assertEquals("player", TelemetrySanitizer.sanitizeRouteName("player/12345/s1/e2"))
        assertEquals("settings/help_feedback", TelemetrySanitizer.sanitizeRouteName("settings/help_feedback"))
        assertEquals("home", TelemetrySanitizer.sanitizeRouteName("home"))
    }

    @Test
    fun `CrashBreadcrumbTracker deduplicates consecutive routes and caps at 10 items`() {
        CrashBreadcrumbTracker.clear()
        CrashBreadcrumbTracker.recordRoute("home")
        CrashBreadcrumbTracker.recordRoute("home")
        assertEquals(listOf("home"), CrashBreadcrumbTracker.snapshot())

        for (i in 1..15) {
            CrashBreadcrumbTracker.record("screen_$i")
        }
        val snap = CrashBreadcrumbTracker.snapshot()
        assertEquals(10, snap.size)
        assertEquals("screen_6", snap.first())
        assertEquals("screen_15", snap.last())
    }

    @Test
    fun `PendingCrashStore writes, reads, and prunes overflow cleanly`() {
        val tmpDir: File = createTempDirectory("euth_crash_test").toFile()
        try {
            val store = PendingCrashStore(tmpDir, maxQueuedFiles = 3)
            for (i in 1..5) {
                store.writeSync(
                    PendingCrashReport(
                        exceptionClass = "IllegalStateException",
                        exceptionMessage = "Boom #$i",
                        stackTrace = "at com.kuneplay.app.Test.run(Test.kt:$i)",
                        appVersion = "1.9.7",
                        capturedAtMs = 1000L + i,
                    )
                )
            }
            val files = store.listPendingFiles()
            assertEquals(3, files.size)
            val parsed = store.read(files.last())
            assertEquals("Boom #5", parsed?.exceptionMessage)
            store.delete(files.last())
            assertEquals(2, store.count())
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
