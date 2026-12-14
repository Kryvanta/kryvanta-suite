package dev.kryvanta.suite

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class SuiteColorsTest {
    private fun xmlColors(): Map<String, Int> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/suite_colors.xml"))
        val nodes = doc.getElementsByTagName("color")
        return (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            val name = node.attributes.getNamedItem("name").nodeValue
            val hex = node.textContent.trim().removePrefix("#")
            val argb = if (hex.length == 6) "FF$hex" else hex
            name to argb.toLong(16).toInt()
        }
    }

    private fun fieldName(resource: String): String =
        resource.removePrefix("suite_").split('_').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }

    @Test
    fun xmlAndConstantsMatch() {
        val xml = xmlColors()
        assertEquals(21, xml.size)
        for ((name, value) in xml) {
            val field = SuiteColors::class.java.getField(fieldName(name))
            assertEquals(name, value, field.getInt(null))
        }
        val constants = SuiteColors::class.java.fields.filter { it.type == Int::class.javaPrimitiveType }.map { it.name }.toSet()
        assertEquals(xml.keys.map(::fieldName).toSet(), constants)
    }
}
