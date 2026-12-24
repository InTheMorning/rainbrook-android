package org.rainbrook.rainbrook.ui

import android.content.res.AssetManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(title) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            })
            content()
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, onLicenses: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val contentConcern = LocalContentConcern.current
    val language = stringResource(R.string.language_tag)
    AboutPage(stringResource(R.string.about), onBack) {
        LazyColumn {
            items(AboutRows.rows) { row ->
                if (row.email != null) {
                    ListItem(supportingContent = { Text(row.email) },
                        modifier = Modifier.clickable(onClick = contentConcern)) {
                        Text(contentConcernLabel(language))
                    }
                } else ListItem(
                    trailingContent = { Icon(painterResource(R.drawable.chevron_right_default), null) },
                    modifier = Modifier.clickable { row.address?.let(uriHandler::openUri) ?: onLicenses() }) {
                    row.label?.let { Text(stringResource(it)) }
                }
            }
            item {
                Text(stringResource(R.string.about_footer), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
    AboutPage(stringResource(R.string.licenses), onBack) {
        LicenseContent { entries ->
            LazyColumn {
                items(entries.size) { index ->
                    val entry = entries[index]
                    ListItem(
                        supportingContent = { Text(entry.licenseExpression) },
                        trailingContent = { Icon(painterResource(R.drawable.chevron_right_default), null) },
                        modifier = Modifier.clickable { onEntry(index) }) {
                        Text(listOf(entry.name, entry.version).filter { it.isNotEmpty() }.joinToString(" "))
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
