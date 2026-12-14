// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

import org.json.JSONObject

/**
 * A GitHub release: [version] without a leading "v", its [page], the APK download URL if the release has one,
 * and the APK's lowercase hex SHA-256 when GitHub reported one (only the API gives it, not the redirect fallback).
 */
data class Release @JvmOverloads constructor(
    val version: String,
    val page: String,
    val apk: String?,
    val sha256: String? = null,
)

internal object ReleaseParsing {
    fun fromApiJson(json: String, apkPrefix: String? = null): Release? = runCatching {
        val o = JSONObject(json)
        val assets = o.optJSONArray("assets")
        var apk: String? = null
        var sha256: String? = null
        val prefixLower = apkPrefix?.lowercase()?.takeIf { it.isNotBlank() }
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val nameLower = a.optString("name").lowercase()
                if (!nameLower.endsWith(".apk")) continue
                val url = a.optString("browser_download_url").ifBlank { null }
                val digest = parseSha256Digest(a.optString("digest"))
                if (prefixLower != null && nameLower.startsWith(prefixLower)) {
                    apk = url
                    sha256 = digest
                    break
                }
                if (apk == null) {
                    apk = url
                    sha256 = digest
                }
            }
        }
        val tag = o.getString("tag_name").trim()
        Release(stripLeadingV(tag), o.getString("html_url"), apk, sha256)
    }.getOrNull()

    /** GitHub writes asset digests as `sha256:<64 hex>`; anything else is treated as absent. */
    fun parseSha256Digest(digest: String): String? {
        val hex = digest.removePrefix("sha256:").lowercase()
        return hex.takeIf { digest.startsWith("sha256:") && it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
    }

    fun fromRedirectLocation(location: String, repo: String, apkPrefix: String): Release? {
        if (!location.contains("/releases/tag/")) return null
        val tag = location.substringAfterLast('/')
        val version = stripLeadingV(tag)
        return Release(version, location, "https://github.com/$repo/releases/download/$tag/$apkPrefix-$version.apk")
    }

    private fun stripLeadingV(tag: String): String =
        if (tag.startsWith("v", ignoreCase = true)) tag.substring(1) else tag
}
