package com.rozsazoltan.radminvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Mirrors the Rust `tests/localization.rs`: complete translations with identical placeholders. */
class LocalizationTest {
    private fun doc(dir: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
        listOf(File("src/main/res/$dir/strings.xml"), File("app/src/main/res/$dir/strings.xml")).first { it.exists() },
    )

    private fun loadStrings(dir: String): Map<String, String> {
        val nodes = doc(dir).getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val e = nodes.item(i)
            e.attributes.getNamedItem("name").nodeValue to e.textContent
        }
    }

    private fun loadPlurals(dir: String): Map<String, Map<String, String>> {
        val nodes = doc(dir).getElementsByTagName("plurals")
        return (0 until nodes.length).associate { i ->
            val e = nodes.item(i)
            val items = e.childNodes
            val values = (0 until items.length).mapNotNull { j ->
                val item = items.item(j)
                if (item.nodeName != "item") null
                else item.attributes.getNamedItem("quantity").nodeValue to item.textContent
            }.toMap()
            e.attributes.getNamedItem("name").nodeValue to values
        }
    }

    private fun placeholders(text: String) = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]").findAll(text).map { it.value }.sorted().toList()

    @Test
    fun everyLocaleHasEveryKeyAndTheSamePlaceholders() {
        val english = loadStrings("values")
        for (dir in listOf("values-pt", "values-ru", "values-vi", "values-zh-rCN", "values-hu", "values-ro", "values-pl", "values-de", "values-sr", "values-es", "values-fr", "values-it", "values-ja", "values-ko")) {
            val other = loadStrings(dir)
            assertEquals("keys differ in $dir", english.keys, other.keys)
            for ((key, value) in english) {
                assertEquals("placeholders of $key in $dir", placeholders(value), placeholders(other.getValue(key)))
                assertTrue("empty $key in $dir", other.getValue(key).isNotBlank())
            }
        }
    }

    @Test
    fun everyLocaleHasEveryPluralWithTheSamePlaceholders() {
        val english = loadPlurals("values")
        for (dir in listOf("values-pt", "values-ru", "values-vi", "values-zh-rCN", "values-hu", "values-ro", "values-pl", "values-de", "values-sr", "values-es", "values-fr", "values-it", "values-ja", "values-ko")) {
            val other = loadPlurals(dir)
            assertEquals("plural keys differ in $dir", english.keys, other.keys)
            for ((key, items) in english) {
                val translated = other.getValue(key)
                assertTrue("$key has no other item in $dir", translated.containsKey("other"))
                val expected = placeholders(items.getValue("other"))
                for ((quantity, value) in translated) {
                    assertEquals("placeholders of $key/$quantity in $dir", expected, placeholders(value))
                    assertTrue("empty $key/$quantity in $dir", value.isNotBlank())
                }
            }
        }
    }

    @Test
    fun multiplePlaceholdersArePositional() {
        for ((key, value) in loadStrings("values")) {
            val found = placeholders(value)
            if (found.size > 1) assertTrue("$key must use %1\$s style", found.all { it.contains('$') })
        }
        for ((key, items) in loadPlurals("values")) {
            for ((quantity, value) in items) {
                val found = placeholders(value)
                if (found.size > 1) assertTrue("$key/$quantity must use %1\$s style", found.all { it.contains('$') })
            }
        }
    }
}
