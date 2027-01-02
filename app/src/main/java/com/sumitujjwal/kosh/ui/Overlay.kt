package com.sumitujjwal.kosh.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import kotlin.math.max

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
        this
            .graphicsLayer { clip = false }
            .blur(22.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        this
    }
}

val KoshSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

private const val SheetDismissPx = 140f
private const val SheetDismissVelocity = 1800f

@Composable
fun KoshModalSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    TrackOverlay(true)
    val palette = LocalKoshPalette.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        val view = LocalView.current
        val context = LocalContext.current
        val density = LocalDensity.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !palette.isDark
                isAppearanceLightNavigationBars = !palette.isDark
            }
        }
        val composeInsetPx = WindowInsets.navigationBars.union(WindowInsets.ime).getBottom(density)
        val viewInsetPx = ViewCompat.getRootWindowInsets(view)?.let { insets ->
            max(
                insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom,
                insets.getInsets(WindowInsetsCompat.Type.ime()).bottom,
            )
        } ?: 0
        val resourceNavPx = remember(context) {
            val id = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        }
        val fallbackBottom = with(density) {
            (max(viewInsetPx, resourceNavPx) - composeInsetPx).coerceAtLeast(0).toDp()
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val maxSheetHeight = maxHeight * 0.94f
            var dragOffset by remember { mutableFloatStateOf(0f) }
            var sheetHeightPx by remember { mutableFloatStateOf(0f) }
            var dismissing by remember { mutableStateOf(false) }
            val scrimProgress = if (sheetHeightPx > 1f) {
                (dragOffset / sheetHeightPx).coerceIn(0f, 1f)
            } else {
                0f
            }
            fun settleDrag(velocity: Float = 0f) {
                if (dismissing) return
                val offScreen = sheetHeightPx > 0f && dragOffset >= sheetHeightPx
                if (dragOffset > SheetDismissPx || velocity > SheetDismissVelocity || offScreen) {
                    dismissing = true
                    onDismissRequest()
                } else {
                    dragOffset = 0f
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - scrimProgress }
                    .background(palette.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
            )
            val nestedScrollConnection = object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val delta = available.y
                        if (delta < 0f && dragOffset > 0f) {
                            val next = (dragOffset + delta).coerceAtLeast(0f)
                            val consumed = next - dragOffset
                            dragOffset = next
                            return Offset(0f, consumed)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        val delta = available.y
                        if (delta > 0f) {
                            dragOffset += delta
                            if (sheetHeightPx > 0f && dragOffset >= sheetHeightPx) {
                                settleDrag()
                            }
                            return Offset(0f, delta)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (dragOffset > 0f) {
                            settleDrag(available.y)
                            return available
                        }
                        return Velocity.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        if (dragOffset > 0f) settleDrag(available.y)
                        return Velocity.Zero
                    }
            }
            val draggableState = rememberDraggableState { delta ->
                dragOffset = (dragOffset + delta).coerceAtLeast(0f)
                if (sheetHeightPx > 0f && dragOffset >= sheetHeightPx) settleDrag()
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                    .graphicsLayer { translationY = dragOffset.coerceAtLeast(0f) }
                    .clip(KoshSheetShape)
                    .background(palette.paper)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .nestedScroll(nestedScrollConnection)
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> settleDrag(velocity) },
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = fallbackBottom + 24.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { GrabHandle() }
                content()
            }
        }
    }
}
