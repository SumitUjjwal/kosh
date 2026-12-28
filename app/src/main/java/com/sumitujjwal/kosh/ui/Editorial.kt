package com.sumitujjwal.kosh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumitujjwal.kosh.R
import com.sumitujjwal.kosh.domain.model.CategoryOption
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.domain.period.Periods
import com.sumitujjwal.kosh.ui.theme.KoshType
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import com.sumitujjwal.kosh.ui.theme.Newsreader
import com.sumitujjwal.kosh.ui.theme.PlusJakartaSans
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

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

@Composable
fun monogramTone(seed: String, uncategorized: Boolean = false): MonoTone {
    val p = LocalKoshPalette.current
    if (uncategorized) return MonoTone(p.monoOchBg, p.monoOchFg)
    return when (abs(seed.hashCode()) % 4) {
        0 -> MonoTone(p.monoSienBg, p.monoSienFg)
        1 -> MonoTone(p.monoForBg, p.monoForFg)
        2 -> MonoTone(p.monoOchBg, p.monoOchFg)
        else -> MonoTone(p.monoSlateBg, p.monoSlateFg)
    }
}

@Composable
fun MerchantMonogram(name: String?, uncategorized: Boolean = false, modifier: Modifier = Modifier) {
    val letter = when {
        uncategorized -> "?"
        name.isNullOrBlank() -> "?"
        else -> name.trim().first().uppercaseChar().toString()
    }
    val tone = monogramTone(name ?: "?", uncategorized || name.isNullOrBlank())
    Box(
        modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(tone.bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, style = KoshType.monogram, color = tone.fg)
    }
}

@Composable
fun MonthHeader(
    selection: MonthSelection,
    current: YearMonth,
    onChange: (MonthSelection) -> Unit,
    showSeal: Boolean,
    searchOpen: Boolean,
    onSearchToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKoshPalette.current
    var menu by remember { mutableStateOf(false) }
    val monthName = if (selection.isAllTime) "All time" else selection.month!!.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))
    val yearLabel = if (selection.isAllTime) "Every month" else selection.month!!.year.toString()

    Row(modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(monthName, style = KoshType.month, color = palette.ink)
            Box {
                Row(
                    Modifier
                        .padding(top = 6.dp)
                        .clickable { menu = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(yearLabel, style = KoshType.year, color = palette.muted)
                    Icon(
                        painterResource(R.drawable.ic_down),
                        contentDescription = "Change month",
                        tint = palette.muted,
                        modifier = Modifier.size(14.dp),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    val month = selection.month
                    DropdownMenuItem(
                        text = { Text("Previous month") },
                        enabled = month != null,
                        onClick = {
                            month?.let { onChange(MonthSelection(Periods.previous(it))) }
                            menu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Next month") },
                        enabled = month != null && Periods.canGoNext(month, current),
                        onClick = {
                            month?.let { onChange(MonthSelection(Periods.next(it, current))) }
                            menu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("This month") },
                        onClick = {
                            onChange(MonthSelection(current))
                            menu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (selection.isAllTime) "Show this month" else "All time") },
                        onClick = {
                            onChange(if (selection.isAllTime) MonthSelection(current) else MonthSelection(null))
                            menu = false
                        },
                    )
                }
            }
        }
        Row(
            Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (showSeal) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(palette.forest))
            }
            Icon(
                painterResource(R.drawable.ic_search),
                contentDescription = if (searchOpen) "Close search" else "Search",
                tint = palette.ink,
                modifier = Modifier.size(20.dp).clickable(onClick = onSearchToggle),
            )
        }
    }
}

@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalKoshPalette.current
    Column(modifier.padding(horizontal = 26.dp, vertical = 8.dp)) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = KoshType.name.copy(color = palette.ink, fontFamily = PlusJakartaSans),
            cursorBrush = SolidColor(palette.forest),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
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
) {
    val palette = LocalKoshPalette.current
    Column(modifier.fillMaxWidth()) {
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
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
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
            .clickable(enabled = enabled, onClick = onClick),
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
