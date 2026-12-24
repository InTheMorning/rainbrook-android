package org.rainbrook.rainbrook.about

import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page

class AboutRowsTest {
    @Test fun rowsHaveTheirLabelsAndAddressesInSequence() {
        assertEquals(listOf(R.string.privacy_policy, R.string.support, null, R.string.source_code, R.string.licenses),
            AboutRows.rows.map { it.label })
        assertEquals(listOf(AboutLinks.PRIVACY_POLICY, AboutLinks.SUPPORT, null, AboutLinks.SOURCE_CODE, null),
            AboutRows.rows.map { it.address })
        assertEquals(listOf(null, null, null, null, Page.Licenses), AboutRows.rows.map { it.page })
        assertEquals(listOf(null, null, AboutLinks.REPORT_ADDRESS, null, null), AboutRows.rows.map { it.email })
        assertEquals("https://" + "musicindex.org/rainbrook/privacy", AboutLinks.PRIVACY_POLICY)
        assertEquals("https://" + "musicindex.org/rainbrook/support", AboutLinks.SUPPORT)
        assertEquals("https://" + "github.com/InTheMorning/rainbrook-android", AboutLinks.SOURCE_CODE)
    }
}
