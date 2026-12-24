package org.rainbrook.rainbrook

import java.io.File
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.xml.sax.InputSource

class LanguageTest {
    private val source = File("src/main")
    private val resources = source.resolve("res")
    private val androidNamespace = "http://schemas.android.com/apk/res/android"
    private val languageFolder = Regex("""values-([a-z]{2,3})(?:-r([A-Z]{2}))?""")
    private val bcp47Folder = Regex("""values-b\+[a-z]{2,3}(?:\+[A-Za-z0-9]{2,8})*""")

    @Test fun eachTranslationHasTheEnglishResourceNames() {
        val english = resourceNames(resources.resolve("values/strings.xml").readText())
        for ((folder, language) in translationFolders()) {
            checkTranslation(english, folder.resolve("strings.xml").readText(), language, folder.name)
        }
    }

    @Test fun missingTranslationNamesTheResourceAndTheFile() {
        val english = resourceNames("""
            <resources>
                <string name="retry">Retry</string>
                <string name="app_name" translatable="false">Rainbrook</string>
                <plurals name="count"><item quantity="other">%d items</item></plurals>
                <string-array name="actions"><item>Close</item></string-array>
            </resources>
        """.trimIndent())
        for (retry in listOf("", """<string name="retry"> </string>""")) {
            val sample = """
                <resources>
                    $retry
                    <plurals name="count"><item quantity="other">%d items</item></plurals>
                    <string-array name="actions"><item>Close</item></string-array>
                </resources>
            """.trimIndent()
            val failure = assertThrows(AssertionError::class.java) {
                checkTranslation(english, sample, "fr", "values-fr")
            }
            assertEquals(
                "ADR 0162 R-LANG-8: `fr` has no text for `retry`. Add the name to app/src/main/res/values-fr/strings.xml.",
                failure.message,
            )
        }
    }

    @Test fun localeConfigDeclaresEnglishAndEachTranslation() {
        val manifest = xmlRoot(source.resolve("AndroidManifest.xml").readText())
        val application = manifest.elements().single { it.tagName == "application" }
        assertEquals("@xml/locales_config", application.getAttributeNS(androidNamespace, "localeConfig"))

        val config = xmlRoot(resources.resolve("xml/locales_config.xml").readText())
        assertEquals("locale-config", config.tagName)
        val declared = config.elements().filter { it.tagName == "locale" }
            .map { it.getAttributeNS(androidNamespace, "name") }.toSet()
        val expected = setOf("en") + translationFolders().map { (_, language) -> language }
        val missing = expected - declared
        assertTrue("Add these language tags to app/src/main/res/xml/locales_config.xml: ${missing.joinToString()}.",
            missing.isEmpty())
    }

    private fun translationFolders(): List<Pair<File, String>> =
        requireNotNull(resources.listFiles()).sortedBy { it.name }.mapNotNull { folder ->
            val language = languageTag(folder.name)
            if (language != null && folder.resolve("strings.xml").isFile) folder to language else null
        }

    private fun languageTag(folder: String): String? {
        if (folder == "values-car") return null
        if (bcp47Folder.matches(folder)) return folder.removePrefix("values-b+").replace('+', '-')
        val match = languageFolder.matchEntire(folder) ?: return null
        val (language, region) = match.destructured
        return if (region.isEmpty()) language else "$language-$region"
    }

    private fun checkTranslation(english: Set<String>, xml: String, language: String, folder: String) {
        val missing = english - resourceNames(xml)
        val message = missing.sorted().joinToString("\n") { name ->
            "ADR 0162 R-LANG-8: `$language` has no text for `$name`. " +
                "Add the name to app/src/main/res/$folder/strings.xml."
        }
        assertTrue(message, missing.isEmpty())
    }

    private fun resourceNames(xml: String): Set<String> = xmlRoot(xml).elements()
        .filter { it.getAttribute("translatable") != "false" }
        .filter { element ->
            when (element.tagName) {
                "string" -> element.textContent.isNotBlank()
                "plurals", "string-array" -> {
                    val items = element.elements().filter { it.tagName == "item" }.toList()
                    items.isNotEmpty() && items.all { it.textContent.isNotBlank() }
                }
                else -> false
            }
        }
        .map { it.getAttribute("name") }
        .toSet()

    private fun xmlRoot(xml: String): Element = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement

    private fun Element.elements(): Sequence<Element> =
        generateSequence(firstChild) { it.nextSibling }.filterIsInstance<Element>()
}
