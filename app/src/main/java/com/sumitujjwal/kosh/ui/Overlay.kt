package com.sumitujjwal.kosh.ui

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette

class OverlayController {
    var count by mutableIntStateOf(0)
        private set
    val active: Boolean get() = count > 0

    fun push() {
        count++
    }

    fun pop() {
        count = (count - 1).coerceAtLeast(0)
    }
}

val LocalOverlayController = staticCompositionLocalOf { OverlayController() }

@Composable
fun TrackOverlay(open: Boolean = true) {
    val controller = LocalOverlayController.current
    DisposableEffect(open) {
        if (open) controller.push()
        onDispose { if (open) controller.pop() }
    }
}

@Composable
fun Modifier.overlayBlur(): Modifier {
    val open = LocalOverlayController.current.active
    return if (open && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(18.dp)
    } else {
        this
    }
}

val KoshSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KoshModalSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    TrackOverlay(true)
    val palette = LocalKoshPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier
            .shadow(20.dp, KoshSheetShape, clip = false)
            .border(1.dp, palette.sheetBorder, KoshSheetShape),
        sheetState = sheetState,
        shape = KoshSheetShape,
        containerColor = palette.paper,
        scrimColor = palette.scrim,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { GrabHandle() }
        },
        content = content,
    )
}
