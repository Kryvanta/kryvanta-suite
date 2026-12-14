package dev.kryvanta.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseParsingTest {
    private val page = "https://github.com/Kryvanta/Olyvexis/releases/tag/v0.3.19"

    private fun json(vararg assets: Pair<String, String>) = """
        {"tag_name":"v0.3.19","html_url":"$page","assets":[${
            assets.joinToString(",") { (n, u) -> """{"name":"$n","browser_download_url":"$u"}""" }
        }]}
    """.trimIndent()

    @Test
    fun apiJsonPicksFirstApk() {
        val r = ReleaseParsing.fromApiJson(json("notes.txt" to "https://x/notes.txt", "Olyvexis-0.3.19.APK" to "https://x/y.apk"))
        assertEquals(Release("0.3.19", page, "https://x/y.apk"), r)
    }

    @Test
    fun apiJsonPrefersMatchingApkPrefix() {
        val r = ReleaseParsing.fromApiJson(
            json("other-debug.apk" to "https://x/other.apk", "Olyvexis-0.3.19.apk" to "https://x/olyvexis.apk"),
            apkPrefix = "Olyvexis",
        )
        assertEquals(Release("0.3.19", page, "https://x/olyvexis.apk"), r)
    }

    @Test
    fun noApkAssetGivesNullApk() {
        val r = ReleaseParsing.fromApiJson(json("source.zip" to "https://x/s.zip"))
        assertEquals(Release("0.3.19", page, null), r)
    }

    @Test
    fun apiJsonReadsApkSha256Digest() {
        val hex = "ab".repeat(32)
        val json = """{"tag_name":"v1.0","html_url":"$page","assets":[
            {"name":"a.apk","browser_download_url":"https://x/a.apk","digest":"sha256:${hex.uppercase()}"}]}"""
        assertEquals(hex, ReleaseParsing.fromApiJson(json)?.sha256)
    }

    @Test
    fun digestOtherThanSha256IsIgnored() {
        assertNull(ReleaseParsing.parseSha256Digest(""))
        assertNull(ReleaseParsing.parseSha256Digest("md5:abc"))
        assertNull(ReleaseParsing.parseSha256Digest("sha256:xyz"))
    }

    @Test
    fun malformedJsonGivesNull() = assertNull(ReleaseParsing.fromApiJson("{"))

    @Test
    fun redirectLocationBuildsApkUrl() {
        val location = "https://github.com/Kryvanta/Lunixis/releases/tag/v0.3.1"
        assertEquals(
            Release("0.3.1", location, "https://github.com/Kryvanta/Lunixis/releases/download/v0.3.1/Lunixis-0.3.1.apk"),
            ReleaseParsing.fromRedirectLocation(location, "Kryvanta/Lunixis", "Lunixis"),
        )
    }

    @Test
    fun redirectWithoutTagGivesNull() =
        assertNull(ReleaseParsing.fromRedirectLocation("https://github.com/Kryvanta/Lunixis/releases", "Kryvanta/Lunixis", "Lunixis"))
}
