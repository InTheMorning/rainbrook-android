package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootBar(title: Int, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(title = { Text(stringResource(title)) }, actions = actions)
}

@Composable
fun EmptyRoot(title: Int) {
    Column(Modifier.fillMaxSize()) { RootBar(title) }
}
