package org.rainbrook.rainbrook

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.NwcConnection
import uniffi.musicindex_ffi.NwcException
import uniffi.musicindex_ffi.parseNwcUri

/**
 * Calls `parseNwcUri` of musicindex-ffi with URI cases of `nwc/cases/nwc-cases.json` (musicindex ADR 0123 point 5).
 * The test proves that the binding loads the NWC functions. The lib runners run all the cases. Do not change the
 * case file here (musicindex ADR 0117 R-CORE-5 item 1).
 */
class NwcUriCaseTest {
    private fun case(name: String): JSONObject {
        val path = System.getProperty("musicindex.nwcCases")
            ?: error("The system property musicindex.nwcCases is not set. Run the tests through Gradle.")
        val file = File(path)
        assertTrue("$path is missing. Run scripts/build-musicindex-ffi.sh first.", file.isFile)
        val uris = JSONObject(file.readText()).getJSONArray("uris")
        return (0 until uris.length()).map(uris::getJSONObject).single { it.getString("name") == name }
    }

    @Test fun aValidUriGivesTheConnectionOfTheCase() {
        val case = case("one relay, uppercase key and secret")
        val expected = case.getJSONObject("expected")
        val relays = expected.getJSONArray("relays")
        assertEquals(
            NwcConnection(
                expected.getString("wallet_public_key"),
                (0 until relays.length()).map(relays::getString),
                null,
                expected.getString("uri"),
            ),
            parseNwcUri(case.getString("uri")),
        )
    }

    @Test fun aWrongSchemeGivesTheSchemeError() {
        val case = case("https scheme")
        assertEquals("scheme", case.getJSONObject("expected").getString("error"))
        assertThrows(NwcException.Scheme::class.java) { parseNwcUri(case.getString("uri")) }
    }
}
