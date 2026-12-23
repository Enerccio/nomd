package io.github.enerccio.nomd.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every language has every text, with the same placeholders. */
class StringsTest {
    private val res = File("src/main/res")
    private val placeholder = Regex("%\\d\\$[sd]")

    private fun texts(folder: String): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml")).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.filter { it.getAttribute("translatable") != "false" }.associate { it.getAttribute("name") to it.textContent }
    }

    @Test
    fun languagesMatchEnglish() {
        val english = texts("values")
        val languages = res.list()!!.filter { it.startsWith("values-") && File(res, "$it/strings.xml").exists() }
        assertEquals(8, languages.size)
        languages.forEach { folder ->
            val texts = texts(folder)
            assertEquals(folder, english.keys, texts.keys)
            texts.forEach { (name, text) ->
                assertEquals("$folder $name", placeholder.findAll(english.getValue(name)).map { it.value }.sorted().toList(), placeholder.findAll(text).map { it.value }.sorted().toList())
            }
        }
    }
}
