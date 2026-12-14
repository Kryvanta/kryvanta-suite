package dev.kryvanta.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuityProtocolTest {
    @Test
    fun sanitizeFileNameStripsTraversalAndControlChars() {
        assertEquals("report.pdf", ContinuityProtocol.sanitizeFileName("../../etc/report.pdf"))
        assertEquals("photo.png", ContinuityProtocol.sanitizeFileName("C:\\Users\\test\\photo.png"))
        assertEquals("secret", ContinuityProtocol.sanitizeFileName("...secret"))
        assertEquals("kryvanta-drop.bin", ContinuityProtocol.sanitizeFileName("   "))
        assertEquals("hello world.txt", ContinuityProtocol.sanitizeFileName("hello%20world.txt"))
    }

    @Test
    fun buildInfoJsonIncludesProtocolAndEscapesValues() {
        val json = ContinuityProtocol.buildInfoJson(
            app = "olyvexis",
            version = "1.0.0",
            device = "Galaxy \"Flip\"",
            port = 8443,
            https = true,
        )
        assertTrue(json.contains("\"protocol\":1"))
        assertTrue(json.contains("\"app\":\"olyvexis\""))
        assertTrue(json.contains("\"device\":\"Galaxy \\\"Flip\\\"\""))
        assertTrue(json.contains("\"https\":true"))
        assertTrue(json.contains("\"drop\""))
    }

    @Test
    fun constantTimeEqualsMatchesExactStringsOnly() {
        assertTrue(ContinuityProtocol.constantTimeEquals("123456", "123456"))
        assertFalse(ContinuityProtocol.constantTimeEquals("123456", "123457"))
        assertFalse(ContinuityProtocol.constantTimeEquals("123456", "12345"))
    }
}
