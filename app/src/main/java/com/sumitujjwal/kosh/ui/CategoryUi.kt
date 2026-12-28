package com.sumitujjwal.kosh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.CategoryOption
import com.sumitujjwal.kosh.ui.theme.KoshType
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import kotlinx.coroutines.launch

/** Category chips (built-in + custom) with a "+ New" chip that opens the create dialog. */
@Composable
fun CategoryPicker(
    current: String?,
    options: List<CategoryOption>,
    onPick: (String) -> Unit,
    onCreateCategory: (suspend (String, Int) -> String?)?,
    allowDeselect: Boolean = false,
) {
    CategoryPills(current, options, onPick, onCreateCategory, allowDeselect)
}

@Composable
fun ColorSwatchRow(selected: Int, onSelect: (Int) -> Unit) {
    val palette = LocalKoshPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CategoryCatalog.palette.forEachIndexed { i, c ->
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color(c))
                    .then(if (i == selected) Modifier.border(2.dp, palette.ink, CircleShape) else Modifier)
                    .clickable { onSelect(i) },
            )
        }
    }
}

@Composable
fun NewCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: suspend (String, Int) -> String?,
    onCreated: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val palette = LocalKoshPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.paper,
        titleContentColor = palette.ink,
        textContentColor = palette.ink,
        title = { Text("New category", style = KoshType.section, color = palette.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                UnderlineField(name, { name = it; error = null }, "Category name")
                Text("COLOUR", style = KoshType.kicker, color = palette.faint)
                ColorSwatchRow(color) { color = it }
                error?.let { Text(it, color = palette.sienna, style = KoshType.sub) }
            }
        },
        confirmButton = {
            QuietLink("Add", color = palette.ink) {
                if (busy || name.isBlank()) return@QuietLink
                busy = true
                scope.launch {
                    val id = onCreate(name, color)
                    busy = false
                    if (id == null) error = "That name is empty, too long, or already used" else onCreated(id)
                }
            }
        },
        dismissButton = { QuietLink("Cancel", onClick = onDismiss) },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalKoshPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.paper,
        titleContentColor = palette.ink,
        textContentColor = palette.muted,
        title = { Text(title, style = KoshType.section, color = palette.ink) },
        text = { Text(message, style = KoshType.sub, color = palette.muted) },
        confirmButton = {
            QuietLink(confirmLabel, color = palette.sienna) {
                onConfirm()
                onDismiss()
            }
        },
        dismissButton = { QuietLink("Cancel", onClick = onDismiss) },
    )
}
