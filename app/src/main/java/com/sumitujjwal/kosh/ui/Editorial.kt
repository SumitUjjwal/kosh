package com.sumitujjwal.kosh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumitujjwal.kosh.R
import com.sumitujjwal.kosh.domain.model.CategoryOption
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.ui.theme.KoshPalette
import com.sumitujjwal.kosh.ui.theme.KoshType
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import com.sumitujjwal.kosh.ui.theme.PlusJakartaSans
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun Hairline(modifier: Modifier = Modifier, soft: Boolean = false) {
    val palette = LocalKoshPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(Dp.Hairline)
            .background(if (soft) palette.hairlineSoft else palette.hairline),
    )
}

@Composable
fun GrabHandle() {
    val palette = LocalKoshPalette.current
    Box(
        Modifier
            .padding(top = 8.dp, bottom = 12.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(palette.grab),
    )
}

@Composable
fun KoshSwitch(checked: Boolean, modifier: Modifier = Modifier, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalKoshPalette.current
    Box(
        modifier
            .size(width = 42.dp, height = 26.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (checked) palette.forest else palette.barIdle)
            .clickable { onCheckedChange(!checked) },
    ) {
        Box(
            Modifier
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (palette.isDark) palette.paper else Color(0xFFF6F3EC)),
        )
    }
}

@Composable
fun HeroAmount(
    paise: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = KoshType.hero,
    showPaise: Boolean = true,
    credit: Boolean = false,
) {
    val palette = LocalKoshPalette.current
    val color = if (credit) palette.forest else palette.ink
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        if (credit) {
            Text("+", style = style.copy(fontSize = style.fontSize * 0.72f, color = color))
        }
        Text("₹", style = style.copy(fontSize = style.fontSize * 0.72f, color = color, letterSpacing = 0.sp))
        Text(Money.rupees(paise), style = style.copy(color = color))
        if (showPaise) {
            Text(
                Money.paisePart(paise),
                style = style.copy(fontSize = style.fontSize * 0.52f, color = palette.faint, letterSpacing = (-0.4).sp),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
    }
}

@Composable
fun SansAmount(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalKoshPalette.current.ink,
    style: TextStyle = KoshType.amount,
) {
    Text(text, modifier = modifier, style = style, color = color, maxLines = 1)
}

data class MonoTone(val bg: Color, val fg: Color)

data class CategoryTone(
    val swatch: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    val bar: Color,
)

fun categoryTone(color: Long, palette: KoshPalette): CategoryTone {
    val base = Color(color)
    return if (palette.isDark) {
        val lifted = lerp(base, Color(0xFFF6F3EC), 0.28f)
        CategoryTone(
            swatch = lifted,
            badgeBg = lerp(palette.paper, base, 0.46f),
            badgeFg = lifted,
            bar = lifted,
        )
    } else {
        CategoryTone(
            swatch = base,
            badgeBg = lerp(palette.paper, base, 0.30f),
            badgeFg = base,
            bar = base,
        )
    }
}

fun categoryBadgeTone(color: Long, palette: KoshPalette): MonoTone {
    val tone = categoryTone(color, palette)
    return MonoTone(tone.badgeBg, tone.badgeFg)
}

@Composable
fun monogramTone(categoryColor: Long?, uncategorized: Boolean = false): MonoTone {
    val p = LocalKoshPalette.current
    if (uncategorized || categoryColor == null) return MonoTone(p.monoOchBg, p.monoOchFg)
    return categoryBadgeTone(categoryColor, p)
}

@Composable
fun categorySwatch(color: Long): Color = categoryTone(color, LocalKoshPalette.current).swatch

@Composable
fun categoryBarColor(color: Long?): Color {
    val palette = LocalKoshPalette.current
    return color?.let { categoryTone(it, palette).bar } ?: palette.forest
}

@Composable
fun MerchantMonogram(
    name: String?,
    categoryId: String? = null,
    categoryColor: Long? = null,
    uncategorized: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val letter = MerchantGlyph.letter(name)
    val tone = monogramTone(categoryColor, uncategorized || categoryColor == null)
    Box(
        modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(tone.bg),
        contentAlignment = Alignment.Center,
    ) {
        if (letter != null) {
            Text(letter.toString(), style = KoshType.monogram, color = tone.fg)
        } else {
            Icon(
                painterResource(categoryIconRes(if (uncategorized) null else categoryId)),
                contentDescription = null,
                tint = tone.fg,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

fun monthChoices(current: YearMonth, monthsWithData: Iterable<YearMonth>): List<YearMonth> =
    (monthsWithData + current).filter { !it.isAfter(current) }.distinct().sorted()

fun boundMonthSelection(selection: MonthSelection, months: List<YearMonth>, current: YearMonth): MonthSelection {
    if (selection.isAllTime) return selection
    val month = selection.month ?: return MonthSelection(current)
    return if (month in months) selection else MonthSelection(if (current in months) current else months.lastOrNull() ?: current)
}

fun shiftMonth(
    selection: MonthSelection,
    current: YearMonth,
    delta: Int,
    months: List<YearMonth> = monthChoices(current, emptyList()),
): MonthSelection {
    if (delta == 0) return selection
    val allowed = months.ifEmpty { listOf(current) }
    if (selection.isAllTime) {
        return if (delta < 0) MonthSelection(allowed.last()) else selection
    }
    val month = selection.month ?: current
    val index = allowed.indexOf(month).takeIf { it >= 0 } ?: allowed.indexOf(current).takeIf { it >= 0 } ?: allowed.lastIndex
    return if (delta > 0) {
        if (index < allowed.lastIndex) MonthSelection(allowed[index + 1]) else MonthSelection(null)
    } else {
        if (index > 0) MonthSelection(allowed[index - 1]) else MonthSelection(allowed.first())
    }
}

fun Modifier.monthSwipe(
    selection: MonthSelection,
    current: YearMonth,
    months: List<YearMonth>,
    onChange: (MonthSelection) -> Unit,
): Modifier = pointerInput(selection, current, months) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onHorizontalDrag = { _, dragAmount -> total += dragAmount },
        onDragEnd = {
            val threshold = 72.dp.toPx()
            when {
                total <= -threshold -> onChange(shiftMonth(selection, current, 1, months))
                total >= threshold -> onChange(shiftMonth(selection, current, -1, months))
            }
        },
        onDragCancel = { total = 0f },
    )
}

@Composable
fun MonthHeader(
    selection: MonthSelection,
    current: YearMonth,
    onChange: (MonthSelection) -> Unit,
    searchOpen: Boolean,
    onSearchToggle: () -> Unit,
    modifier: Modifier = Modifier,
    months: List<YearMonth> = monthChoices(current, emptyList()),
) {
    val palette = LocalKoshPalette.current
    val monthName = if (selection.isAllTime) "All time" else selection.month!!.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))
    val yearLabel = if (selection.isAllTime) "Every month" else selection.month!!.year.toString()

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(monthName, style = KoshType.month, color = palette.ink)
                Text(yearLabel, style = KoshType.year, color = palette.muted, modifier = Modifier.padding(top = 6.dp))
            }
            Icon(
                painterResource(R.drawable.ic_search),
                contentDescription = if (searchOpen) "Close search" else "Search",
                tint = palette.ink,
                modifier = Modifier.padding(top = 12.dp).size(20.dp).editorialClickable(onClick = onSearchToggle),
            )
        }
        MonthStrip(selection = selection, current = current, onChange = onChange, months = months)
    }
}

@Composable
fun MonthStrip(
    selection: MonthSelection,
    current: YearMonth,
    onChange: (MonthSelection) -> Unit,
    months: List<YearMonth> = monthChoices(current, emptyList()),
) {
    val palette = LocalKoshPalette.current
    val chips = listOf<YearMonth?>(null) + months
    val selectedIndex = if (selection.isAllTime) 0 else (months.indexOf(selection.month).takeIf { it >= 0 }?.plus(1) ?: 0)
    val listState = rememberLazyListState()
    val fadeStart by remember {
        derivedStateOf { listState.canScrollBackward }
    }
    val fadeEnd by remember {
        derivedStateOf { listState.canScrollForward }
    }
    LaunchedEffect(selectedIndex, chips.size) {
        listState.animateScrollToItem(selectedIndex.coerceAtLeast(0))
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp)
            .horizontalEdgeFade(fadeStart = fadeStart, fadeEnd = fadeEnd),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(chips) { _, month ->
            val selected = if (month == null) selection.isAllTime else selection.month == month
            val label = month?.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)) ?: "All time"
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) palette.fill else Color.Transparent)
                    .border(1.dp, if (selected) palette.fill else palette.pillBorder, RoundedCornerShape(999.dp))
                    .editorialClickable { onChange(MonthSelection(month)) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(label, style = KoshType.pill, color = if (selected) palette.onFill else palette.muted)
            }
        }
    }
}

private fun Modifier.horizontalEdgeFade(
    fadeStart: Boolean,
    fadeEnd: Boolean,
    fadeWidth: Dp = 36.dp,
): Modifier {
    if (!fadeStart && !fadeEnd) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fadePx = fadeWidth.toPx()
            if (fadeStart && fadePx > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.Black),
                        startX = 0f,
                        endX = fadePx,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (fadeEnd && fadePx > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = size.width - fadePx,
                        endX = size.width,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalKoshPalette.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Column(modifier.padding(horizontal = 26.dp, vertical = 8.dp)) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = KoshType.name.copy(color = palette.ink, fontFamily = PlusJakartaSans),
            cursorBrush = SolidColor(palette.forest),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).focusRequester(focusRequester),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text("Search merchant, VPA, category, UTR, amount…", style = KoshType.sub, color = palette.faint)
                }
                inner()
            },
        )
        Hairline()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPills(
    current: String?,
    options: List<CategoryOption>,
    onPick: (String) -> Unit,
    onCreateCategory: (suspend (String, Int) -> String?)?,
    allowDeselect: Boolean = false,
) {
    val palette = LocalKoshPalette.current
    var showCreate by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { c ->
            val on = current == c.id
            val label = shortCategoryLabel(c.label)
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) palette.fill else Color.Transparent)
                    .border(1.dp, if (on) palette.fill else palette.pillBorder, RoundedCornerShape(999.dp))
                    .clickable { if (allowDeselect && on) onPick("") else onPick(c.id) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(label, style = KoshType.pill, color = if (on) palette.onFill else palette.ink)
            }
        }
        if (onCreateCategory != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, palette.pillBorder, RoundedCornerShape(999.dp))
                    .clickable { showCreate = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text("+ New", style = KoshType.pill, color = palette.muted)
            }
        }
    }
    if (showCreate && onCreateCategory != null) {
        NewCategoryDialog(
            onDismiss = { showCreate = false },
            onCreate = onCreateCategory,
            onCreated = { id ->
                showCreate = false
                onPick(id)
            },
        )
    }
}

@Composable
fun UnderlineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val palette = LocalKoshPalette.current
    Column(Modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = PlusJakartaSans,
                fontSize = 16.sp,
                color = palette.ink,
            ),
            cursorBrush = SolidColor(palette.forest),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = modifier.fillMaxWidth().padding(bottom = 10.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, color = palette.faint, fontSize = 16.sp, fontFamily = PlusJakartaSans)
                inner()
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.ink.copy(alpha = 0.18f)))
    }
}

@Composable
fun FillButton(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalKoshPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (enabled) palette.fill else palette.barIdle)
            .editorialClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = KoshType.save, color = if (enabled) palette.onFill else palette.muted)
    }
}

@Composable
fun QuietLink(label: String, modifier: Modifier = Modifier, color: Color = LocalKoshPalette.current.muted, onClick: () -> Unit) {
    Text(
        label,
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 8.dp),
        style = KoshType.name.copy(fontSize = 13.5.sp),
        color = color,
        textAlign = TextAlign.Center,
    )
}

@Composable
fun MetaRow(label: String, value: String, mono: Boolean = false) {
    val palette = LocalKoshPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted, modifier = Modifier.width(92.dp))
        Text(
            value,
            style = if (mono) KoshType.sub.copy(fontSize = 12.5.sp, letterSpacing = (-0.2).sp) else KoshType.name.copy(fontSize = 13.5.sp),
            color = palette.ink,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Hairline(soft = true)
}

@Composable
fun ChevronIcon(modifier: Modifier = Modifier, tint: Color = LocalKoshPalette.current.faint) {
    Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = tint, modifier = modifier.size(16.dp))
}

@Composable
fun SectionTitle(title: String, trailing: String? = null) {
    val palette = LocalKoshPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 26.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, style = KoshType.section, color = palette.ink)
        if (trailing != null) Text(trailing, style = KoshType.sub, color = palette.faint)
    }
}

fun paidViaLabel(bankName: String?, last4: String?, viaUpi: Boolean, instrumentType: String): String {
    val rail = when {
        viaUpi || instrumentType == "UPI" -> "UPI"
        instrumentType == "CASH" -> "Cash"
        instrumentType == "CREDIT_CARD" || instrumentType == "DEBIT_CARD" -> "Card"
        instrumentType == "BANK" -> "Bank"
        else -> instrumentType.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
    val account = listOfNotNull(bankName, last4?.let { "••$it" }).joinToString(" ")
    return if (account.isBlank()) rail else "$account · $rail"
}
