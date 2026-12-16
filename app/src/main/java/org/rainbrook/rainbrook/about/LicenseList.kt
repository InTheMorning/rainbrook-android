package org.rainbrook.rainbrook.about

import java.io.InputStream
import org.json.JSONArray

data class LicenseEntry(val name: String, val version: String, val licenseExpression: String, val detailText: String) {
    val paragraphs: List<String> = detailText.split(Regex("\n[ \\t]*\n"))
}

class LicenseList(private val open: (String) -> InputStream) {
    private fun text(name: String): String = open(name).bufferedReader().use { it.readText() }

    fun read(): List<LicenseEntry> {
        val ownLicense = "AGPL-3.0-only WITH LICENSE-EXCEPTION"
        val rust = parseRust(text("THIRD-PARTY-NOTICES.txt"))
        val gradle = JSONArray(text("notices/gradle-notices.json"))
        val libraries = (0 until gradle.length()).map { index ->
            val component = gradle.getJSONObject(index)
            val licenses = component.getJSONArray("licenses")
            val identifiers = (0 until licenses.length()).map(licenses::getString)
            val details = identifiers.map { text("notices/$it.txt") } +
                if (component.isNull("notice")) emptyList() else listOf(component.getString("notice"))
            LicenseEntry("${component.getString("group")}:${component.getString("name")}",
                component.getString("version"), identifiers.joinToString(" OR "), details.joinToString("\n\n"))
        }
        return listOf(
            LicenseEntry("Rainbrook", "", ownLicense, text("notices/LICENSE") + "\n\n" + text("notices/LICENSE-EXCEPTION")),
            LicenseEntry("musicindex-lib", "", ownLicense,
                text("musicindex-lib-LICENSE") + "\n\n" + text("musicindex-lib-LICENSE-EXCEPTION")),
        ) + (rust + libraries).sortedWith(compareBy({ it.name }, { it.version }))
    }

    companion object {
        fun parseRust(input: String): List<LicenseEntry> {
            val cratesHeading = Regex("(?m)^Crates\n-+\n").find(input)
                ?: throw IllegalArgumentException("The Rust notices file has no Crates section.")
            val textsHeading = Regex("(?m)^License texts\n-+\n").find(input)
                ?: throw IllegalArgumentException("The Rust notices file has no License texts section.")
            require(cratesHeading.range.last < textsHeading.range.first) { "The Rust notices sections have an incorrect sequence." }
            val sourceHeading = Regex("(?m)^Source of the MPL-2.0 crates\n-+\n").find(input)
            val cratesText = input.substring(cratesHeading.range.last + 1, sourceHeading?.range?.first ?: textsHeading.range.first)
            val standardHeading = Regex("(?m)^Rust standard library\n-+\n").find(input)
            require(standardHeading == null || textsHeading.range.last < standardHeading.range.first) {
                "The Rust standard library section must follow the License texts section."
            }
            val textsEnd = standardHeading?.range?.first ?: input.length
            val blocks = input.substring(textsHeading.range.last + 1, textsEnd).split("This text applies to:\n").drop(1).map { block ->
                val parts = block.trimEnd().removeSuffix(SEPARATOR).trimEnd().split("\n\n", limit = 2)
                require(parts.size == 2) { "A Rust license block has no license text." }
                parts[0].lines().map { it.trim().substringBefore(" (") }.toSet() to parts[1]
            }
            val sources = sourceHeading?.let { input.substring(it.range.last + 1, textsHeading.range.first) }.orEmpty()
            return Regex("(?m)^(\\S+) (\\S+)\n  License: ([^\n]+)").findAll(cratesText).map { match ->
                val (name, version, license) = match.destructured
                val identity = "$name $version"
                val details = blocks.filter { identity in it.first }.map { it.second }.toMutableList()
                if ("MPL-2.0" in license) {
                    val source = sources.lines().firstOrNull { it.startsWith("$identity: ") }
                    requireNotNull(source) { "The MPL-2.0 crate $identity has no source line." }
                    details.add(source)
                }
                require(details.isNotEmpty()) { "The crate $identity has no license text." }
                LicenseEntry(name, version, license, details.joinToString("\n\n"))
            }.toList().also { require(it.isNotEmpty()) { "The Rust notices Crates section is empty." } } +
                listOfNotNull(standardHeading?.let { heading ->
                    val text = input.substring(heading.range.last + 1).trim()
                    require(text.isNotEmpty()) { "The Rust standard library section is empty." }
                    val version = Regex("rustc (\\S+)").find(text)?.groupValues?.get(1).orEmpty()
                    LicenseEntry(STANDARD_LIBRARY, version, STANDARD_LIBRARY_LICENSE, text)
                })
        }

        const val STANDARD_LIBRARY = "Rust standard library"
        const val STANDARD_LIBRARY_LICENSE = "Apache-2.0 OR MIT"
        private val SEPARATOR = "-".repeat(72)
    }
}
