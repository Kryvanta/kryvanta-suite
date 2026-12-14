// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

import java.net.URLDecoder

/**
 * Shared Kryvanta Continuity v1.0 protocol constants and helpers used across
 * Mirrovex, Olyvexis, Lunixis, and iDesk for LAN discovery (`_kryvanta._tcp.`),
 * PIN-authenticated Kryvanta Drop file transfer, and universal clipboard sync.
 */
object ContinuityProtocol {
    const val SERVICE_TYPE = "_kryvanta._tcp."
    const val PROTOCOL_VERSION = 1
    const val HEADER_PIN = "X-Kryvanta-Pin"
    const val HEADER_FILE_NAME = "X-File-Name"
    const val ENDPOINT_INFO = "/api/continuity/info"
    const val ENDPOINT_DROP = "/api/continuity/drop"
    const val ENDPOINT_CLIPBOARD = "/api/continuity/clipboard"
    const val MAX_DROP_BYTES = 256L * 1024L * 1024L
    const val MAX_CLIPBOARD_BYTES = 64 * 1024

    data class PeerInfo(
        val protocol: Int,
        val app: String,
        val version: String,
        val device: String,
        val port: Int,
        val https: Boolean,
        val capabilities: List<String>,
    )

    @JvmStatic
    fun sanitizeFileName(raw: String?): String {
        val decoded = runCatching {
            URLDecoder.decode(raw.orEmpty(), "UTF-8")
        }.getOrDefault(raw.orEmpty())
        val base = decoded
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*]"), "_")
            .trim()
            .trimStart('.')
        if (base.isEmpty() || base == "." || base == "..") return "kryvanta-drop.bin"
        return base.take(180)
    }

    @JvmStatic
    fun buildInfoJson(
        app: String,
        version: String,
        device: String,
        port: Int,
        https: Boolean,
        capabilities: List<String> = listOf("drop", "clipboard", "desktop"),
    ): String {
        val caps = capabilities.joinToString(",") { "\"${escapeJson(it)}\"" }
        return "{\"protocol\":$PROTOCOL_VERSION," +
            "\"app\":\"${escapeJson(app)}\"," +
            "\"version\":\"${escapeJson(version)}\"," +
            "\"device\":\"${escapeJson(device)}\"," +
            "\"port\":$port," +
            "\"https\":$https," +
            "\"capabilities\":[$caps]}"
    }

    @JvmStatic
    fun escapeJson(value: String): String = buildString(value.length) {
        for (c in value) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append(String.format("\\u%04x", c.code)) else append(c)
            }
        }
    }

    @JvmStatic
    fun constantTimeEquals(a: String, b: String): Boolean {
        val ab = a.toByteArray(Charsets.UTF_8)
        val bb = b.toByteArray(Charsets.UTF_8)
        if (ab.size != bb.size) return false
        var diff = 0
        for (i in ab.indices) {
            diff = diff or (ab[i].toInt() xor bb[i].toInt())
        }
        return diff == 0
    }
}
