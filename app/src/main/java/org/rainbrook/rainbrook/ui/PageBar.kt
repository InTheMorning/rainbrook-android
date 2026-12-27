package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R

/** The top bar of an opened page: a small centered title and the Up button (ADR 0012 R-LOOK-2 item 5). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageBar(title: String?, onBack: () -> Unit, modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified, actions: @Composable RowScope.() -> Unit = {}) {
    CenterAlignedTopAppBar(title = { title?.let { SmallBarTitle(it) } }, modifier = modifier, navigationIcon = {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
        }
    }, actions = actions, colors = TopAppBarDefaults.topAppBarColors(containerColor = containerColor))
}
