package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootBar(title: Int, onSettings: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(title = { Text(stringResource(title)) }, actions = {
        actions()
        IconButton(onClick = onSettings) {
            Icon(painterResource(R.drawable.settings_default), stringResource(R.string.settings))
        }
    })
}

@Composable
fun EmptyRoot(title: Int, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize()) { RootBar(title, onSettings) }
}
