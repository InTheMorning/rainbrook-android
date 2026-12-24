package org.rainbrook.rainbrook.about

import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page

object AboutLinks {
    const val REPORT_ADDRESS = "privacy@musicindex.org"
    const val PRIVACY_POLICY = "https://musicindex.org/rainbrook/privacy"
    const val SUPPORT = "https://musicindex.org/rainbrook/support"
    const val SOURCE_CODE = "https://github.com/InTheMorning/rainbrook-android"
}

/** A row with [email] shows this address as its value. The binding gives its label (musicindex ADR 0164 R-EXPLICIT-8). */
data class AboutRow(val label: Int? = null, val address: String? = null, val page: Page? = null, val email: String? = null)

object AboutRows {
    val rows = listOf(
        AboutRow(R.string.privacy_policy, AboutLinks.PRIVACY_POLICY),
        AboutRow(R.string.support, AboutLinks.SUPPORT),
        AboutRow(email = AboutLinks.REPORT_ADDRESS),
        AboutRow(R.string.source_code, AboutLinks.SOURCE_CODE),
        AboutRow(R.string.licenses, page = Page.Licenses),
    )
}
