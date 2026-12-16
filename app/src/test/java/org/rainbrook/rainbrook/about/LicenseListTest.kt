package org.rainbrook.rainbrook.about

import java.io.File
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class LicenseListTest {
    @Test fun buildNoticesHaveExactlyTheRustCratesAndReleaseLibrariesWithFullDetails() {
        val gradleFile = File(requireNotNull(System.getProperty("rainbrook.gradleNotices")))
        val rustFile = File(requireNotNull(System.getProperty("rainbrook.rustNotices")))
        val dependencies = File(requireNotNull(System.getProperty("rainbrook.releaseDependencies"))).readLines()
        val list = LicenseList { name ->
            if (name.startsWith("notices/")) gradleFile.parentFile.resolve(name.removePrefix("notices/")).inputStream()
            else rustFile.parentFile.resolve(name).inputStream()
        }.read()
        assertEquals(listOf("Rainbrook", "musicindex-lib"), list.take(2).map { it.name })
        assertTrue(list.take(2).all { it.licenseExpression == "AGPL-3.0-only WITH LICENSE-EXCEPTION" })
        val crateSection = rustFile.readText().substringAfter("\nCrates\n").substringBefore("\nSource of the MPL-2.0 crates\n")
        val crates = Regex("(?m)^(\\S+) (\\S+)\n  License:").findAll(crateSection)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        val modules = dependencies.filter { it.isNotBlank() }.map {
            val parts = it.split(':')
            assertEquals(3, parts.size)
            "${parts[0]}:${parts[1]}" to parts[2]
        }
        val standard = LicenseList.STANDARD_LIBRARY to
            requireNotNull(Regex("The binary contains the Rust standard library of rustc (\\S+)").find(rustFile.readText())).groupValues[1]
        val expected = (crates + modules + standard).sortedWith(compareBy({ it.first }, { it.second }))
        assertEquals(expected, list.drop(2).map { it.name to it.version })
        assertTrue(list.all { it.licenseExpression.isNotBlank() && it.detailText.isNotBlank() })
        assertEquals(list.drop(2).map { it.name }.sorted(), list.drop(2).map { it.name })
        assertEquals(modules.size, JSONArray(gradleFile.readText()).length())
        val standardEntry = list.single { it.name == LicenseList.STANDARD_LIBRARY }
        assertTrue(standardEntry.detailText.contains("Copyright notices for The Rust Standard Library"))
        assertFalse(list.filter { it.name != LicenseList.STANDARD_LIBRARY }.any { it.detailText.contains("Copyright notices for The Rust Standard Library") })
        assertFalse(list.any { it.detailText.trimEnd().endsWith("-".repeat(72)) })
    }

    @Test fun mplCrateDetailContainsItsSourceLineAndApplicableLicenseOnly() {
        val source = "example 1.0: https://example.org/source"
        val rust = """
            Crates
            ------

            example 1.0
              License: MPL-2.0
              Source: https://example.org

            Source of the MPL-2.0 crates
            ----------------------------

            $source

            License texts
            -------------

            This text applies to:
              example 1.0 (LICENSE)

            Mozilla license text.

            This text applies to:
              other 2.0 (LICENSE)

            Other text.
        """.trimIndent()
        val entry = LicenseList.parseRust(rust).single()
        assertEquals("MPL-2.0", entry.licenseExpression)
        assertTrue(entry.detailText.contains(source))
        assertTrue(entry.detailText.contains("Mozilla license text."))
        assertFalse(entry.detailText.contains("Other text."))
    }

    @Test fun missingRequiredSectionsFailWithTheirNames() {
        listOf("Crates", "License texts").forEach { missing ->
            val input = if (missing == "Crates") "License texts\n-------------\n" else "Crates\n------\n"
            val error = runCatching { LicenseList.parseRust(input) }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException)
            assertTrue(requireNotNull(error).message.orEmpty().contains(missing))
        }
    }
}
