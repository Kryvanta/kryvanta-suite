package dev.kryvanta.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI
import java.net.URLDecoder

class CrashReporterTest {
    @get:Rule val tmp = TemporaryFolder()

    private val crashFile by lazy { File(tmp.root, "last-crash.txt") }
    private val nativeFile by lazy { File(tmp.root, "native_crash.txt") }
    private val reporter by lazy {
        CrashReporter("Lunixis", "Kryvanta/Lunixis", "0.2.3", 23, crashFile, nativeFile, "TestPhone")
    }

    private fun exit(timestamp: Long, reason: Int, summary: String? = null) =
        ExitSnapshot(timestamp, reason, status = 11, description = "signal 11", pss = 100, rss = 200, stateSummary = summary)

    private fun params(url: String): Map<String, String> =
        URI(url).rawQuery.split('&').associate {
            val (k, v) = it.split('=', limit = 2)
            k to URLDecoder.decode(v, "UTF-8")
        }

    @Test
    fun describeHasHeaderLines() {
        val text = reporter.describe("main", IllegalStateException("boom"), 0L)
        assertTrue(text.contains("Exception: java.lang.IllegalStateException: boom"))
        assertTrue(text.contains("Thread: main"))
        assertTrue(text.contains("Lunixis: 0.2.3 (23)"))
        assertTrue(text.contains("Device: TestPhone"))
    }

    @Test
    fun firstRunRecordsExitSeenAndReturnsNull() {
        assertEquals(null to 1000L, reporter.reportFromFiles(exit(1000, NATIVE), lastSeen = 0, now = 5000))
    }

    @Test
    fun firstRunWithoutExitHistoryRecordsNow() {
        assertEquals(null to 5000L, reporter.reportFromFiles(null, lastSeen = 0, now = 5000))
    }

    @Test
    fun newNativeExitBuildsReport() {
        nativeFile.writeText("pc 0x1234 libengine.so\n")
        val (report, seen) = reporter.reportFromFiles(exit(1000, NATIVE, "Mac boot; guest RAM 4096 MiB"), lastSeen = 500, now = 5000)
        assertTrue(report!!.startsWith("Exception: Native crash"))
        assertTrue(report.contains("Last state: Mac boot; guest RAM 4096 MiB"))
        assertTrue(report.contains("Memory sample: PSS 100 kB, RSS 200 kB"))
        assertTrue(report.endsWith("pc 0x1234 libengine.so"))
        assertEquals(1000L, seen)
        assertFalse(nativeFile.exists())
    }

    @Test
    fun kotlinCrashFileWinsAndIsDeleted() {
        crashFile.writeText("Exception: X")
        val (report, seen) = reporter.reportFromFiles(exit(1000, CRASH), lastSeen = 500, now = 5000)
        assertEquals("Exception: X", report)
        assertEquals(1000L, seen)
        assertFalse(crashFile.exists())
    }

    @Test
    fun nativeCrashAppendedWhenBothCrashFilesExist() {
        crashFile.writeText("Exception: JavaCrash")
        nativeFile.writeText("pc 0xdeadbeef")
        val (report, _) = reporter.reportFromFiles(exit(1000, CRASH), lastSeen = 500, now = 5000)
        assertTrue(report!!.contains("Exception: JavaCrash"))
        assertTrue(report.contains("pc 0xdeadbeef"))
        assertFalse(crashFile.exists())
        assertFalse(nativeFile.exists())
    }

    @Test
    fun encodedIssueUrlStaysWithinLimit() {
        val url = reporter.issueUrl("Exception: %&=?/\n" + "%&=?/\n".repeat(1200))
        assertTrue(url.length <= 7500)
    }

    @Test
    fun oldExitIgnored() {
        assertEquals(null to null, reporter.reportFromFiles(exit(400, NATIVE), lastSeen = 500, now = 5000))
    }

    @Test
    fun nativeFileAloneGivesNativeReport() {
        nativeFile.writeText("pc 0x1")
        val (report, _) = reporter.reportFromFiles(null, lastSeen = 500, now = 5000)
        assertEquals("Exception: Native crash\n\npc 0x1", report)
    }

    @Test
    fun longReportIsCapped() {
        crashFile.writeText("x".repeat(7000))
        val (report, _) = reporter.reportFromFiles(null, lastSeen = 500, now = 5000)
        assertEquals(6004, report!!.length)
        assertTrue(report.endsWith("\n..."))
    }

    @Test
    fun issueUrlHasTitleAndBilingualBody() {
        val url = reporter.issueUrl("Exception: X\nmore")
        assertTrue(url.startsWith("https://github.com/Kryvanta/Lunixis/issues/new?"))
        val p = params(url)
        assertEquals("[Crash] Lunixis 0.2.3 - X", p["title"])
        assertEquals("bug", p["labels"])
        assertTrue(p["body"]!!.contains("**Thiết bị / Device:** TestPhone"))
        assertTrue(p["body"]!!.contains("**Lúc đó đang làm gì? / What were you doing?**"))
    }

    @Test
    fun bugReportUrlTrimsDiagnostics() {
        val body = params(reporter.bugReportUrl("d".repeat(3000)))["body"]!!
        assertTrue(body.contains("d".repeat(2500) + "\n..."))
        assertFalse(body.contains("d".repeat(2501)))
        assertEquals("[Bug] Lunixis 0.2.3", params(reporter.bugReportUrl())["title"])
    }

    private companion object {
        const val CRASH = 4 // ApplicationExitInfo.REASON_CRASH
        const val NATIVE = 5 // ApplicationExitInfo.REASON_CRASH_NATIVE
    }
}
