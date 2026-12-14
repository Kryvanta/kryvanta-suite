// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What Android recorded about the last process exit, copied out of [ApplicationExitInfo] so the logic is JVM-testable. */
internal data class ExitSnapshot(
    val timestamp: Long,
    val reason: Int,
    val status: Int,
    val description: String?,
    val pss: Long,
    val rss: Long,
    val stateSummary: String?,
)

/**
 * Records uncaught exceptions to [crashFile] and, at the next launch, turns that file, an optional [nativeCrashFile],
 * or Android's exit record into one report shown once. Builds GitHub issue links for [repo].
 */
class CrashReporter @JvmOverloads constructor(
    private val appName: String,
    private val repo: String,
    private val versionName: String,
    private val versionCode: Long,
    private val crashFile: File,
    private val nativeCrashFile: File? = null,
    private val device: String = deviceSummary(),
) {
    @Volatile private var installed = false

    /** Installs the uncaught-exception handler once, keeping the previous handler in the chain. */
    fun install() {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashFile.parentFile?.mkdirs()
                crashFile.writeText(describe(thread.name, error, System.currentTimeMillis()))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The last run's crash report, or null. Each crash is returned once; [prefs] keeps the last exit seen under [exitSeenKey]. */
    @JvmOverloads
    fun takeLastReport(context: Context, prefs: SharedPreferences, exitSeenKey: String = "exit_seen"): String? {
        val exitInfoAvailable = Build.VERSION.SDK_INT >= 30
        val exit = lastExit(context)
        val (report, seen) = reportFromFiles(exit, prefs.getLong(exitSeenKey, 0L), System.currentTimeMillis(), exitInfoAvailable)
        if (seen != null) prefs.edit().putLong(exitSeenKey, seen).apply()
        return report
    }

    private fun lastExit(context: Context): ExitSnapshot? = runCatching {
        if (Build.VERSION.SDK_INT < 30) return null
        val am = context.getSystemService(ActivityManager::class.java)
        val e = am?.getHistoricalProcessExitReasons(context.packageName, 0, 1)?.firstOrNull() ?: return null
        ExitSnapshot(e.timestamp, e.reason, e.status, e.description, e.pss, e.rss, e.processStateSummary?.decodeToString())
    }.getOrNull()

    /** Returns the report and the exit timestamp to store (null leaves the stored value alone). Deletes the crash files it read. */
    internal fun reportFromFiles(
        exit: ExitSnapshot?,
        lastSeen: Long,
        now: Long,
        exitInfoAvailable: Boolean = true,
    ): Pair<String?, Long?> {
        var report = takeText(crashFile)
        val native = nativeCrashFile?.let(::takeText)?.trim()
        var seen: Long? = null
        if (exitInfoAvailable) {
            if (lastSeen == 0L) {
                // First launch, even on a fresh install with no exit history: nothing earlier to report.
                seen = exit?.timestamp ?: now
            } else if (exit != null && exit.timestamp > lastSeen) {
                seen = exit.timestamp
                val kind = when (exit.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
                    ApplicationExitInfo.REASON_ANR -> "Not responding (ANR)"
                    ApplicationExitInfo.REASON_CRASH -> "Crash"
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "Closed by Android: low memory"
                    else -> null
                }
                if (kind != null && report == null) report = exitReport(kind, exit, native)
            }
        }
        if (report == null && !native.isNullOrBlank()) {
            report = "Exception: Native crash\n\n$native"
        } else if (report != null && !native.isNullOrBlank() && !report.contains(native)) {
            report = "$report\n\nNative crash:\n$native"
        }
        return report?.takeIf { it.isNotBlank() }?.let { clip(it, MAX_REPORT) } to seen
    }

    private fun exitReport(kind: String, exit: ExitSnapshot, native: String?) = buildString {
        appendLine("Exception: $kind")
        appendLine("Time: ${stamp(exit.timestamp)}")
        appendLine("$appName: $versionName ($versionCode)")
        appendLine("Device: $device")
        appendLine("Status: ${exit.status}")
        appendLine("Description: ${exit.description.orEmpty()}")
        appendLine("Memory sample: PSS ${exit.pss} kB, RSS ${exit.rss} kB")
        exit.stateSummary?.takeIf { it.isNotBlank() }?.let { appendLine("Last state: $it") }
        if (!native.isNullOrBlank()) {
            appendLine()
            append(native)
        }
    }.trimEnd()

    internal fun describe(threadName: String, error: Throwable, timeMillis: Long): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Exception: ${error.javaClass.name}: ${error.message.orEmpty()}")
            appendLine("Thread: $threadName")
            appendLine("Time: ${stamp(timeMillis)}")
            appendLine("$appName: $versionName ($versionCode)")
            appendLine("Device: $device")
            appendLine()
            append(trace)
        }
    }

    fun issueUrl(report: String): String {
        val first = report.lineSequence().firstOrNull { it.startsWith("Exception:") }
            ?.removePrefix("Exception:")?.trim()?.take(80)
        val body = "**$appName:** $versionName ($versionCode)\n" +
            "**Thiết bị / Device:** $device\n" +
            "**Lúc đó đang làm gì? / What were you doing?**\n\n\n" +
            "```\n${clip(report, MAX_IN_URL)}\n```"
        return newIssue("[Crash] $appName $versionName" + (first?.let { " - $it" } ?: ""), body)
    }

    @JvmOverloads
    fun bugReportUrl(diagnostics: String? = null): String {
        val diag = diagnostics?.takeIf { it.isNotBlank() }?.let { "\n\n```text\n${clip(it, MAX_DIAGNOSTICS)}\n```" }.orEmpty()
        val body = "**$appName:** $versionName ($versionCode)\n" +
            "**Thiết bị / Device:** $device\n" +
            "**Mô tả lỗi / Description:**\n\n$diag"
        return newIssue("[Bug] $appName $versionName", body)
    }

    private fun newIssue(title: String, body: String): String {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val prefix = "https://github.com/$repo/issues/new?title=${enc(title)}&labels=bug&body="
        val encodedBody = enc(body)
        if (prefix.length + encodedBody.length <= MAX_URL_LENGTH) return prefix + encodedBody
        var limit = body.length
        while (limit > 128) {
            limit = (limit * 3) / 4
            val candidate = enc(clip(body, limit))
            if (prefix.length + candidate.length <= MAX_URL_LENGTH) return prefix + candidate
        }
        return prefix + enc(clip(body, 128))
    }

    private fun takeText(file: File): String? {
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull().also { file.delete() }
    }

    companion object {
        private const val MAX_REPORT = 6000
        private const val MAX_IN_URL = 3000
        private const val MAX_DIAGNOSTICS = 2500
        private const val MAX_URL_LENGTH = 7500

        @JvmStatic
        fun deviceSummary(): String =
            "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) - Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        private fun clip(s: String, max: Int) = if (s.length > max) s.take(max) + "\n..." else s
        private fun stamp(millis: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(millis))
    }
}
