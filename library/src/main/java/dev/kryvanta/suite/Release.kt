// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

import org.json.JSONObject

/** A GitHub release: [version] without a leading "v", its [page], and the APK download URL if the release has one. */
data class Release(val version: String, val page: String, val apk: String?)

internal object ReleaseParsing {
    fun fromApiJson(json: String): Release? = runCatching {
        val o = JSONObject(json)
        val assets = o.optJSONArray("assets")
        var apk: String? = null
        if (assets != null) for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").lowercase().endsWith(".apk")) {
                apk = a.optString("browser_download_url").ifBlank { null }
                break
            }
        }
        Release(o.getString("tag_name").removePrefix("v"), o.getString("html_url"), apk)
    }.getOrNull()

    fun fromRedirectLocation(location: String, repo: String, apkPrefix: String): Release? {
        if (!location.contains("/releases/tag/")) return null
        val tag = location.substringAfterLast('/')
        val version = tag.removePrefix("v")
        return Release(version, location, "https://github.com/$repo/releases/download/$tag/$apkPrefix-$version.apk")
    }
}
