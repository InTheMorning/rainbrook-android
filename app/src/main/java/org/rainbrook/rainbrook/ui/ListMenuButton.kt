package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.ListSelectionsStore
import uniffi.musicindex_ffi.ListMenu
import uniffi.musicindex_ffi.ListMenuChoice
import uniffi.musicindex_ffi.PhoneList

@Composable
internal fun ListMenuButton(menu: ListMenu?, onChoice: (ListMenuChoice) -> Unit) {
    if (menu == null) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        AccentIconButton(onClick = { expanded = true },
            modifier = Modifier.size(48.dp).semantics { contentDescription = menu.accessibleName }) {
            Box(Modifier.size(32.dp)) {
                Icon(painterResource(R.drawable.sort_default), null, Modifier.align(Alignment.Center))
                if (menu.filterActive) {
                    Spacer(Modifier.align(Alignment.TopEnd).size(8.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape).testTag("list-menu-filter-dot"))
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            // Only a group with a title has check marks. Its space then keeps the text of each entry at one position.
            val hasCheckMarks = menu.groups.any { it.title != null }
            menu.groups.forEachIndexed { index, group ->
                if (index > 0) HorizontalDivider()
                val title = group.title
                if (title != null) {
                    Text(title, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                group.entries.forEach { entry ->
                    DropdownMenuItem(
                        text = { Text(entry.label) },
                        onClick = {
                            expanded = false
                            if (!entry.checked) onChoice(entry.choice)
                        },
                        modifier = if (title == null) Modifier else Modifier.semantics { selected = entry.checked },
                        leadingIcon = if (!hasCheckMarks) null else {
                            {
                                if (entry.checked) Icon(painterResource(R.drawable.check_default), null)
                                else Spacer(Modifier.size(24.dp))
                            }
                        },
                    )
                }
            }
        }
    }
}

internal val LocalListSelections = staticCompositionLocalOf<ListSelectionsStore?> { null }

@Composable
internal fun PhoneListMenu(list: PhoneList, menu: ListMenu?, onChange: () -> Unit) {
    val store = LocalListSelections.current
    ListMenuButton(menu) { choice ->
        when (choice) {
            is ListMenuChoice.Sort -> store?.sort(list, choice.sort)
            is ListMenuChoice.View -> store?.layout(list, choice.layout)
            else -> return@ListMenuButton
        }
        onChange()
    }
}
