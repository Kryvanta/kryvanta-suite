// Kryvanta Suite. SPDX-License-Identifier: AGPL-3.0-or-later
package dev.kryvanta.suite

object Versions {
    /** "0.1.10" is newer than "0.1.9"; a leading "v" and any non-digit suffix in a part are ignored. */
    @JvmStatic
    fun isNewer(a: String, than: String): Boolean {
        val x = parts(a)
        val y = parts(than)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    private fun parts(v: String) = v.removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
}
