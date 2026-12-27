package org.rainbrook.rainbrook.ui

import android.content.res.AssetManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.about.*
import uniffi.musicindex_ffi.contentConcernLabel

class LicensesModel(assets: AssetManager) : ViewModel() {
    private val mutable = MutableStateFlow<Result<List<LicenseEntry>>?>(null)
    val state = mutable.asStateFlow()
    init {
        viewModelScope.launch {
            mutable.value = withContext(Dispatchers.IO) { runCatching { LicenseList(assets::open).read() } }
        }
    }
}

@Composable
private fun licensesModel(): LicensesModel {
    val assets = LocalContext.current.applicationContext.assets
    return viewModel(factory = viewModelFactory { initializer { LicensesModel(assets) } })
}

@Composable
private fun AboutPage(title: String, onBack: () -> Unit, cards: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val color = if (cards) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surface
    Surface(Modifier.fillMaxSize(), color = color) {
        Column(Modifier.fillMaxSize()) {
            PageBar(title, onBack)
            content()
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, onLicenses: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val contentConcern = LocalContentConcern.current
    val language = stringResource(R.string.language_tag)
    AboutPage(stringResource(R.string.about), onBack, cards = true) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(AboutRows.rows) { index, row ->
                CardRow(first = index == 0, last = index == AboutRows.rows.lastIndex) {
                    if (row.email != null) {
                        CardLinkRow(contentConcernLabel(language), contentConcern, supportingText = row.email, chevron = false)
                    } else row.label?.let {
                        CardLinkRow(stringResource(it), onClick = { row.address?.let(uriHandler::openUri) ?: onLicenses() })
                    }
                }
            }
            item { CardFooter(stringResource(R.string.about_footer)) }
        }
    }
}

@Composable
private fun LicenseContent(content: @Composable (List<LicenseEntry>) -> Unit) {
    val state by licensesModel().state.collectAsState()
    val result = state
    when {
        result == null -> CircularProgressIndicator(Modifier.padding(16.dp).loadingLabel())
        result.isFailure -> Text(stringResource(R.string.licenses_load_error), Modifier.padding(16.dp))
        else -> content(result.getOrThrow())
    }
}

@Composable
fun LicensesScreen(onBack: () -> Unit, onEntry: (Int) -> Unit) {
    AboutPage(stringResource(R.string.licenses), onBack, cards = true) {
        LicenseContent { entries ->
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                itemsIndexed(entries) { index, entry ->
                    CardRow(first = index == 0, last = index == entries.lastIndex) {
                        CardLinkRow(
                            listOf(entry.name, entry.version).filter { it.isNotEmpty() }.joinToString(" "),
                            onClick = { onEntry(index) }, supportingText = entry.licenseExpression,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LicenseDetailScreen(index: Int, onBack: () -> Unit) {
    val state by licensesModel().state.collectAsState()
    val title = state?.getOrNull()?.getOrNull(index)?.name ?: stringResource(R.string.licenses)
    AboutPage(title, onBack) {
        LicenseContent { entries ->
            val entry = entries.getOrNull(index)
            if (entry != null) SelectionContainer {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(entry.paragraphs) { paragraph ->
                        Text(paragraph, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
