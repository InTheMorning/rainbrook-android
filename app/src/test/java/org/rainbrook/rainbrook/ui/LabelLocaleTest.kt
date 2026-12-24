package org.rainbrook.rainbrook.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelLocaleTest {
    @Test fun localeFollowsTheLabelLanguageAndKeepsCompatibleRegions() {
        assertEquals(Locale.ENGLISH, labelLocale("en", Locale.GERMANY))
        assertEquals(Locale.UK, labelLocale("en", Locale.UK))
        assertEquals(Locale.CANADA_FRENCH, labelLocale("fr-CA", Locale.CANADA_FRENCH))
        val belgianFrench = Locale.forLanguageTag("fr-BE")
        assertEquals(belgianFrench, labelLocale("fr", belgianFrench))
    }
}
