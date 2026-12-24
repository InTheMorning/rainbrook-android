package org.rainbrook.rainbrook.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import java.util.Locale
import org.rainbrook.rainbrook.R

internal fun labelLocale(tag: String, system: Locale): Locale {
    val labels = Locale.forLanguageTag(tag)
    return if (system.language == labels.language) system else labels
}

@Composable
internal fun labelLocale(): Locale {
    val tag = stringResource(R.string.language_tag)
    val system = LocalConfiguration.current.locales[0] ?: return Locale.forLanguageTag(tag)
    return labelLocale(tag, system)
}
