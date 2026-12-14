package dev.kryvanta.suite

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executor

class UpdateClientTest {
    @get:Rule val tmp = TemporaryFolder()

    private val server = TestHttpServer()
    private val base = server.base
    private val direct = Executor { it.run() }
    private val tagPage = "https://github.com/Kryvanta/Olyvexis/releases/tag/v0.3.19"

    @After fun stop() = server.close()

    private fun route(path: String, handler: (TestHttpServer.Request) -> TestHttpServer.Response) = server.route(path, handler)

    private fun reply(code: Int, body: ByteArray = ByteArray(0), headers: Map<String, String> = emptyMap()) =
        TestHttpServer.Response(code, body, headers)

    private fun client() = UpdateClient("Kryvanta/Olyvexis", "Olyvexis", "Olyvexis", direct, direct, "$base/api", "$base/latest")

    private fun check(): Release? {
        var result: Release? = Release("unset", "", null)
        client().check { result = it }
        return result
    }

    private class Recorder : DownloadListener {
        val progress = mutableListOf<Int>()
        var finished: File? = null
        var failed: String? = null
        override fun onProgress(percent: Int) { progress += percent }
        override fun onFinished(apk: File) { finished = apk }
        override fun onFailed(reason: String) { failed = reason }
    }

    private fun download(path: String, dir: File, sha256: String? = null): Recorder =
        Recorder().also { client().download(Release("0.3.19", tagPage, "$base$path", sha256), dir, it) }

    private fun sha256(bytes: ByteArray) =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun apiSuccessReturnsRelease() {
        route("/api") {
            reply(200, """{"tag_name":"v0.3.19","html_url":"$tagPage","assets":[]}""".toByteArray())
        }
        assertEquals("0.3.19", check()?.version)
    }

    @Test
    fun apiFailureFallsBackToRedirect() {
        route("/api") { reply(403) }
        route("/latest") {
            if (it.method == "HEAD") reply(302, headers = mapOf("Location" to tagPage)) else reply(405)
        }
        assertEquals("https://github.com/Kryvanta/Olyvexis/releases/download/v0.3.19/Olyvexis-0.3.19.apk", check()?.apk)
    }

    @Test
    fun bothFailReturnsNull() {
        route("/api") { reply(500) }
        route("/latest") { reply(500) }
        assertNull(check())
    }

    @Test
    fun downloadWritesApkAndReportsProgress() {
        val bytes = ByteArray(200 * 1024) { (it % 251).toByte() }
        route("/apk") { reply(200, bytes) }
        val dir = tmp.newFolder("updates")
        File(dir, "old.apk").writeText("old")

        val r = download("/apk", dir)

        assertNull(r.failed)
        assertEquals("Olyvexis-0.3.19.apk", r.finished?.name)
        assertArrayEquals(bytes, r.finished!!.readBytes())
        assertEquals(listOf("Olyvexis-0.3.19.apk"), dir.list()!!.toList())
        assertTrue(r.progress.zipWithNext().all { (a, b) -> b > a })
        assertEquals(100, r.progress.last())
    }

    @Test
    fun matchingChecksumIsAccepted() {
        val bytes = ByteArray(4096) { it.toByte() }
        route("/apk") { reply(200, bytes) }

        val r = download("/apk", tmp.newFolder("updates"), sha256(bytes))

        assertNull(r.failed)
        assertArrayEquals(bytes, r.finished!!.readBytes())
    }

    @Test
    fun checksumMismatchDeletesApk() {
        route("/apk") { reply(200, ByteArray(4096) { 1 }) }
        val dir = tmp.newFolder("updates")

        val r = download("/apk", dir, "00".repeat(32))

        assertEquals("Checksum mismatch", r.failed)
        assertNull(r.finished)
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun httpRedirectIsRefused() {
        route("/apk") { reply(302, headers = mapOf("Location" to "$base/plain")) }
        val dir = tmp.newFolder("updates")

        val r = download("/apk", dir)

        assertEquals("Refusing non-HTTPS redirect", r.failed)
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun serverErrorLeavesNoFiles() {
        route("/apk") { reply(500) }
        val dir = tmp.newFolder("updates")

        val r = download("/apk", dir)

        assertEquals("HTTP 500", r.failed)
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun missingApkUrlReportsFailureViaListener() {
        val r = Recorder()
        client().download(Release("0.3.19", tagPage, null), tmp.newFolder("updates"), r)
        assertEquals("Release 0.3.19 has no APK", r.failed)
        assertNull(r.finished)
    }

    @Test
    fun productionClientRefusesPlainHttpApkUrl() {
        val prodClient = UpdateClient("Kryvanta/Olyvexis", "Olyvexis", "Olyvexis", direct, direct)
        val r = Recorder()
        prodClient.download(Release("0.3.19", tagPage, "http://example.com/app.apk"), tmp.newFolder("updates"), r)
        assertEquals("Refusing non-HTTPS APK URL", r.failed)
        assertNull(r.finished)
    }
}
