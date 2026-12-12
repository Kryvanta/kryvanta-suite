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
    fun noApkAssetGivesNullApk() {
        val r = ReleaseParsing.fromApiJson(json("source.zip" to "https://x/s.zip"))
        assertEquals(Release("0.3.19", page, null), r)
    }

    @Test
    fun malformedJsonGivesNull() = assertNull(ReleaseParsing.fromApiJson("{"))

    @Test
    fun redirectLocationBuildsApkUrl() {
        val location = "https://github.com/Kryvanta/Trilith/releases/tag/v0.3.1"
        assertEquals(
            Release("0.3.1", location, "https://github.com/Kryvanta/Trilith/releases/download/v0.3.1/Trilith-0.3.1.apk"),
            ReleaseParsing.fromRedirectLocation(location, "Kryvanta/Trilith", "Trilith"),
        )
    }

    @Test
    fun redirectWithoutTagGivesNull() =
        assertNull(ReleaseParsing.fromRedirectLocation("https://github.com/Kryvanta/Trilith/releases", "Kryvanta/Trilith", "Trilith"))
}
