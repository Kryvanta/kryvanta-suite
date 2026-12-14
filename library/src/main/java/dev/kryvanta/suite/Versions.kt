// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

object Versions {
    /**
     * "0.1.10" is newer than "0.1.9"; a leading "v"/"V" is ignored.
     * When numeric parts are equal, a stable release ("1.0.0") is newer than a prerelease ("1.0.0-beta").
     */
    @JvmStatic
    fun isNewer(a: String, than: String): Boolean {
        val cleanA = normalize(a)
        val cleanB = normalize(than)
        val x = parts(cleanA)
        val y = parts(cleanB)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        val preA = cleanA.contains('-')
        val preB = cleanB.contains('-')
        return !preA && preB
    }

    private fun normalize(v: String): String {
        val t = v.trim()
        return if (t.startsWith("v", ignoreCase = true)) t.substring(1) else t
    }

    private fun parts(v: String) = v.substringBefore('-').split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
}
