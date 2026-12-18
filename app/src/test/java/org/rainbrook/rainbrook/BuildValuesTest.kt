package org.rainbrook.rainbrook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** musicindex ADR 0083 R-VERSION-9 item 1: the line form of R-VERSION-2 and R-VERSION-8 item 3. */
class BuildValuesTest {
    @Test
    fun allValuesAreInTheLine() {
        val values = BuildValues("Rainbrook", "0.1.0", "a1b2c3d", "2026-12-18T09:30:00Z")
        assertEquals("Rainbrook 0.1.0 (a1b2c3d, 2026-12-18)", values.versionLine)
    }

    @Test
    fun aDirtyRevisionKeepsItsSuffix() {
        val values = BuildValues("Rainbrook", "0.1.0", "a1b2c3d-dirty", "2026-12-18T09:30:00Z")
        assertEquals("Rainbrook 0.1.0 (a1b2c3d-dirty, 2026-12-18)", values.versionLine)
    }

    @Test
    fun theParenthesesHoldOnlyTheKnownValue() {
        assertEquals("Rainbrook 0.1.0 (a1b2c3d)", BuildValues("Rainbrook", "0.1.0", "a1b2c3d", null).versionLine)
        assertEquals("Rainbrook 0.1.0 (2026-12-18)",
            BuildValues("Rainbrook", "0.1.0", " ", "2026-12-18T09:30:00Z").versionLine)
    }

    @Test
    fun aLineWithNoKnownValueHasNoParentheses() {
        assertEquals("Rainbrook 0.1.0", BuildValues("Rainbrook", "0.1.0", null, "").versionLine)
        assertEquals("Rainbrook", BuildValues("Rainbrook", null, null, null).versionLine)
    }

    @Test
    fun thisBuildHasTheThreeValues() {
        val values = BuildValues.current
        assertNotNull("The build has no versionName.", values.version)
        assertNotNull("writeBuildValues gave no git revision.", values.gitRevision)
        assertNotNull("writeBuildValues gave no build time.", values.builtAt)
        assertTrue(values.builtAt!!, values.builtAt!!.matches(Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ""")))
    }
}
