package com.sumitujjwal.kosh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    TrackOverlay(true)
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
    stacked: Boolean = false,
) {
    val palette = LocalKoshPalette.current
    TrackOverlay(true)
    if (!stacked) {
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
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(palette.scrim)
                .editorialClickable(pressedScale = 1f, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .shadow(18.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.paper)
                    .border(1.dp, palette.sheetBorder, RoundedCornerShape(22.dp))
                    .editorialClickable(pressedScale = 1f) {}
                    .padding(horizontal = 22.dp, vertical = 22.dp),
            ) {
                Text(title, style = KoshType.section, color = palette.ink)
                Spacer(Modifier.height(10.dp))
                Text(message, style = KoshType.sub, color = palette.muted)
                Spacer(Modifier.height(22.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, palette.pillBorder, RoundedCornerShape(999.dp))
                        .editorialClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Cancel", style = KoshType.save, color = palette.ink)
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.sienna)
                        .editorialClickable {
                            onConfirm()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(confirmLabel, style = KoshType.save, color = palette.onFill)
                }
            }
        }
    }
}
