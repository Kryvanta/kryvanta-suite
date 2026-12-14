// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executor
import java.util.concurrent.Executors

fun interface CheckCallback {
    /** [release] is null when GitHub could not be reached. */
    fun onResult(release: Release?)
}

interface DownloadListener {
    fun onProgress(percent: Int)
    fun onFinished(apk: File)
    fun onFailed(reason: String)
}

/**
 * Finds the latest GitHub release of [repo] and downloads its APK. Network and file work run on [background];
 * every callback is delivered through [callbacks] (the main thread by default).
 * [apiUrl] and [latestPageUrl] exist for tests; apps leave them at their defaults.
 */
class UpdateClient @JvmOverloads constructor(
    private val repo: String,
    private val userAgent: String,
    private val apkPrefix: String,
    private val background: Executor = Executors.newCachedThreadPool { r ->
        Thread(r, "$userAgent-update").apply { isDaemon = true }
    },
    private val callbacks: Executor = MainThreadExecutor,
    private val apiUrl: String = "https://api.github.com/repos/$repo/releases/latest",
    private val latestPageUrl: String = "https://github.com/$repo/releases/latest",
) {
    fun check(callback: CheckCallback) {
        background.execute {
            val release = fromApi() ?: fromRedirect()
            callbacks.execute { callback.onResult(release) }
        }
    }

    /**
     * Downloads [release]'s APK into [dir] as `<apkPrefix>-<version>.apk`, removing older APKs there first.
     * When [Release.sha256] is set, a file with a different digest is deleted and reported as failed.
     */
    fun download(release: Release, dir: File, listener: DownloadListener) {
        val apkUrl = release.apk?.takeIf { it.isNotBlank() }
        if (apkUrl == null) {
            callbacks.execute { listener.onFailed("Release ${release.version} has no APK") }
            return
        }
        background.execute {
            dir.mkdirs()
            dir.listFiles()?.forEach { if (it.name.endsWith(".apk") || it.name.endsWith(".part")) it.delete() }
            val part = File(dir, "$apkPrefix-${release.version}.apk.part")
            val apk = File(dir, "$apkPrefix-${release.version}.apk")
            try {
                val digest = fetch(apkUrl, part, listener)
                val expected = release.sha256
                if (expected != null && !digest.equals(expected, ignoreCase = true)) error("Checksum mismatch")
                if (!part.renameTo(apk)) {
                    part.copyTo(apk, overwrite = true)
                    part.delete()
                }
                callbacks.execute { listener.onFinished(apk) }
            } catch (t: Throwable) {
                part.delete()
                apk.delete()
                val reason = t.message ?: t.javaClass.simpleName
                callbacks.execute { listener.onFailed(reason) }
            }
        }
    }

    /** Returns the lowercase hex SHA-256 of the downloaded bytes. */
    private fun fetch(startUrl: String, out: File, listener: DownloadListener): String {
        var url = URL(startUrl)
        if (apiUrl.startsWith("https://", ignoreCase = true)) {
            require(url.protocol.equals("https", ignoreCase = true)) { "Refusing non-HTTPS APK URL" }
        }
        var hops = 0
        while (true) {
            val conn = open(url, readTimeout = 30_000).apply { instanceFollowRedirects = false }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    if (hops++ >= MAX_REDIRECTS) error("Too many redirects")
                    val location = conn.getHeaderField("Location") ?: error("Missing redirect Location")
                    val next = URL(url, location)
                    require(next.protocol.equals("https", ignoreCase = true)) { "Refusing non-HTTPS redirect" }
                    url = next
                    continue
                }
                if (code != 200) error("HTTP $code")
                return copy(conn, out, listener)
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun copy(conn: HttpURLConnection, out: File, listener: DownloadListener): String {
        val sha = MessageDigest.getInstance("SHA-256")
        val total = conn.contentLengthLong
        var done = 0L
        var lastPercent = -1
        if (total <= 0) {
            callbacks.execute { listener.onProgress(0) }
        }
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    sha.update(buf, 0, n)
                    done += n
                    if (total > 0) {
                        val percent = ((done * 100) / total).toInt().coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            callbacks.execute { listener.onProgress(percent) }
                        }
                    }
                }
            }
        }
        if (total <= 0) {
            callbacks.execute { listener.onProgress(100) }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fromApi(): Release? = runCatching {
        val conn = open(URL(apiUrl)).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            if (conn.responseCode != 200) return null
            ReleaseParsing.fromApiJson(conn.inputStream.bufferedReader().use { it.readText() }, apkPrefix)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /** The github.com redirect has no API rate limit (60 an hour per IP, often shared on mobile networks). */
    private fun fromRedirect(): Release? = runCatching {
        val conn = open(URL(latestPageUrl)).apply {
            requestMethod = "HEAD"
            instanceFollowRedirects = false
        }
        try {
            conn.getHeaderField("Location")?.let { ReleaseParsing.fromRedirectLocation(it, repo, apkPrefix) }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun open(url: URL, readTimeout: Int = 15_000) = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        this.readTimeout = readTimeout
        setRequestProperty("User-Agent", userAgent)
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}

private object MainThreadExecutor : Executor {
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    override fun execute(command: Runnable) {
        handler.post(command)
    }
}
