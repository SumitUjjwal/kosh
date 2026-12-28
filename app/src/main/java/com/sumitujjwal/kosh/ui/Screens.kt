package com.sumitujjwal.kosh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.domain.period.Periods
import com.sumitujjwal.kosh.domain.search.SearchableTxn
import com.sumitujjwal.kosh.domain.search.TransactionSearch
import com.sumitujjwal.kosh.ui.theme.KoshType
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.max

val LocalCategoryCatalog = staticCompositionLocalOf { CategoryCatalog() }

enum class ModeFilter(val label: String) { ALL("All"), UPI("UPI"), CARD("Card"), CASH("Cash") }

fun TransactionEntity.modeBucket(): ModeFilter = when {
    instrumentType == InstrumentType.CASH.name -> ModeFilter.CASH
    viaUpi || instrumentType == InstrumentType.UPI.name -> ModeFilter.UPI
    instrumentType == InstrumentType.CREDIT_CARD.name || instrumentType == InstrumentType.DEBIT_CARD.name -> ModeFilter.CARD
    else -> ModeFilter.UPI
}

@Composable
fun categoryLabel(id: String?): String = LocalCategoryCatalog.current.label(id)

@Composable
fun categoryPlain(id: String?): String = shortCategoryLabel(LocalCategoryCatalog.current.plainLabel(id))

fun TransactionEntity.toSearchable() = SearchableTxn(
    merchantDisplay = merchantDisplay,
    merchantKey = merchantKey,
    categoryId = categoryId,
    bankName = bankName,
    accountLast4 = accountLast4,
    referenceId = referenceId,
    note = note,
    amountPaise = amountPaise,
)

/** Spend total for a period: debits (excluding transfers) minus linked refunds. */
fun spendTotal(txns: List<TransactionEntity>): Long {
    val debits = txns.filter { it.direction == "DEBIT" && it.categoryId != Category.TRANSFER.id }.sumOf { it.amountPaise }
    val refunds = txns.filter { it.direction == "CREDIT" && it.linkedRefundId != null }.sumOf { it.amountPaise }
    return (debits - refunds).coerceAtLeast(0)
}

@Composable
fun MonthSwitcher(
    selection: MonthSelection,
    current: YearMonth,
    onChange: (MonthSelection) -> Unit,
    modifier: Modifier = Modifier,
) {
    MonthHeader(
        selection = selection,
        current = current,
        onChange = onChange,
        showSeal = false,
        searchOpen = false,
        onSearchToggle = {},
        modifier = modifier,
    )
}

@Composable
fun PulseScreen(
    transactions: List<TransactionEntity>,
    pendingCount: Int,
    selection: MonthSelection,
    onSelectionChange: (MonthSelection) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenReview: () -> Unit,
    onSelect: (TransactionEntity) -> Unit,
    padding: PaddingValues,
) {
    val palette = LocalKoshPalette.current
    val catalog = LocalCategoryCatalog.current
    val current = remember { Periods.currentMonth() }
    var filter by remember { mutableStateOf(ModeFilter.ALL) }
    var searchOpen by remember { mutableStateOf(query.isNotBlank()) }
    val searching = query.isNotBlank()

    val periodTxns = Periods.filter(transactions, selection) { it.timestamp }
    val debits = periodTxns.filter { it.direction == "DEBIT" && it.categoryId != Category.TRANSFER.id }
    val spent = spendTotal(periodTxns)
    val pendingTxns = transactions.filter { it.status == "PENDING_REVIEW" }
    val pendingAmount = pendingTxns.sumOf { it.amountPaise }

    val searchResults = if (searching) TransactionSearch.filter(transactions, query, catalog) { it.toSearchable() } else emptyList()
    val base = if (searching) searchResults else periodTxns
    val visible = base.filter { filter == ModeFilter.ALL || it.modeBucket() == filter }
    val grouped = visible.groupBy { Dates.localDate(it.timestamp) }.toList().sortedByDescending { it.first }

    val today = remember { LocalDate.now(ZoneId.systemDefault()) }
    val cadenceDays = cadenceDays(selection, current, today)
    val daySpend = cadenceDays.associateWith { day ->
        transactions.filter {
            it.direction == "DEBIT" && it.categoryId != Category.TRANSFER.id && Dates.localDate(it.timestamp) == day
        }.sumOf { it.amountPaise }
    }
    val maxDay = max(1L, daySpend.values.maxOrNull() ?: 1L)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).background(palette.paper),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item {
            MonthHeader(
                selection = selection,
                current = current,
                onChange = onSelectionChange,
                showSeal = true,
                searchOpen = searchOpen,
                onSearchToggle = {
                    searchOpen = !searchOpen
                    if (!searchOpen) onQueryChange("")
                },
            )
        }
        if (searchOpen || searching) {
            item { SearchField(query, onQueryChange) }
        }
        if (searching) {
            item {
                Text(
                    "${searchResults.size} result${if (searchResults.size == 1) "" else "s"} · searching all months",
                    style = KoshType.sub,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 8.dp),
                )
            }
        } else {
            item {
                Column(Modifier.padding(horizontal = 26.dp).padding(top = 18.dp)) {
                    Text(spentKicker(selection, current, today), style = KoshType.kicker, color = palette.muted)
                    Spacer(Modifier.height(8.dp))
                    HeroAmount(spent)
                    Spacer(Modifier.height(18.dp))
                    CadenceStrip(cadenceDays, daySpend, maxDay, today)
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(cadenceStartLabel(cadenceDays), style = KoshType.sub.copy(fontSize = 10.5.sp, letterSpacing = 0.4.sp), color = palette.faint)
                        Text(if (selection.month == current || selection.isAllTime) "Today" else cadenceEndLabel(cadenceDays), style = KoshType.sub.copy(fontSize = 10.5.sp, letterSpacing = 0.4.sp), color = palette.faint)
                    }
                    Spacer(Modifier.height(12.dp))
                    ModeSplit(
                        upi = debits.filter { it.modeBucket() == ModeFilter.UPI }.sumOf { it.amountPaise },
                        card = debits.filter { it.modeBucket() == ModeFilter.CARD }.sumOf { it.amountPaise },
                        cash = debits.filter { it.modeBucket() == ModeFilter.CASH }.sumOf { it.amountPaise },
                        filter = filter,
                        onFilter = { filter = if (filter == it && it != ModeFilter.ALL) ModeFilter.ALL else it },
                    )
                }
            }
            if (pendingCount > 0) {
                item {
                    Column(Modifier.padding(horizontal = 26.dp).padding(top = 18.dp)) {
                        Hairline()
                        Row(
                            Modifier.fillMaxWidth().clickable(onClick = onOpenReview).padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(7.dp).height(7.dp).clip(RoundedCornerShape(99.dp)).background(palette.sienna))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "$pendingCount uncategorized spend${if (pendingCount == 1) "" else "s"} · ${Money.format(pendingAmount)}",
                                style = KoshType.name.copy(fontSize = 13.5.sp),
                                color = palette.ink,
                                modifier = Modifier.weight(1f),
                            )
                            Text("Review", style = KoshType.year, color = palette.muted)
                            ChevronIcon(tint = palette.muted)
                        }
                        Hairline()
                    }
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    if (searching) "No transactions match \"$query\"."
                    else "No transactions in ${Periods.label(selection)}. Open the year menu to see earlier months, run SMS backfill in Vault, or tap + for a cash spend.",
                    style = KoshType.sub,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 28.dp),
                )
            }
        }
        grouped.forEach { (day, list) ->
            val dayTotal = list.filter { it.direction == "DEBIT" }.sumOf { it.amountPaise }
            item(key = "day-$day") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(Dates.pulseDayHeader(list.first().timestamp).uppercase(), style = KoshType.day, color = palette.faint)
                    SansAmount(Money.format(dayTotal, withDecimals = true), color = palette.faint, style = KoshType.day)
                }
            }
            items(list, key = { it.id }) { txn ->
                TransactionRow(txn) { onSelect(txn) }
            }
        }
    }
}

@Composable
private fun CadenceStrip(
    days: List<LocalDate>,
    daySpend: Map<LocalDate, Long>,
    maxDay: Long,
    today: LocalDate,
) {
    val palette = LocalKoshPalette.current
    Row(
        Modifier.fillMaxWidth().height(58.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { day ->
            val amount = daySpend[day] ?: 0L
            val fraction = if (amount == 0L) 0.08f else (amount.toFloat() / maxDay.toFloat()).coerceIn(0.12f, 1f)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp))
                    .background(if (day == today) palette.forest else palette.barIdle),
            )
        }
    }
}

@Composable
private fun ModeSplit(
    upi: Long,
    card: Long,
    cash: Long,
    filter: ModeFilter,
    onFilter: (ModeFilter) -> Unit,
) {
    val palette = LocalKoshPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        SplitBit("UPI ${Money.format(upi)}", filter == ModeFilter.UPI) { onFilter(ModeFilter.UPI) }
        Text(" · ", style = KoshType.split, color = palette.barIdle)
        SplitBit("Card ${Money.format(card)}", filter == ModeFilter.CARD) { onFilter(ModeFilter.CARD) }
        Text(" · ", style = KoshType.split, color = palette.barIdle)
        SplitBit("Cash ${Money.format(cash)}", filter == ModeFilter.CASH) { onFilter(ModeFilter.CASH) }
    }
}

@Composable
private fun SplitBit(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalKoshPalette.current
    Text(
        label,
        style = KoshType.split,
        color = if (selected) palette.ink else palette.muted,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun TransactionRow(txn: TransactionEntity, showDate: Boolean = false, onClick: () -> Unit) {
    val palette = LocalKoshPalette.current
    val catalog = LocalCategoryCatalog.current
    val uncategorized = txn.direction == "DEBIT" && (txn.categoryId == null || txn.status == "PENDING_REVIEW")
    val credit = txn.direction == "CREDIT"
    Column(Modifier.padding(horizontal = 26.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MerchantMonogram(txn.merchantDisplay, uncategorized = uncategorized)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    txn.merchantDisplay ?: "Unknown",
                    style = KoshType.name,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val category = when {
                    credit && txn.linkedRefundId != null -> "Refund"
                    credit -> "Credit"
                    txn.categoryId != null -> shortCategoryLabel(catalog.plainLabel(txn.categoryId))
                    else -> null
                }
                val account = listOfNotNull(txn.bankName, txn.accountLast4?.let { "••$it" }).joinToString(" ")
                val meta = listOfNotNull(
                    category,
                    account.takeIf { it.isNotBlank() },
                    if (txn.source == "MANUAL") "Manual" else null,
                    if (showDate) Dates.dayLabel(txn.timestamp) else null,
                    Dates.timeLabel(txn.timestamp),
                ).joinToString(" · ")
                Text(meta, style = KoshType.sub, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (txn.linkedRefundId != null && txn.direction == "DEBIT") {
                    Text("Refunded", style = KoshType.sub, color = palette.forest)
                }
            }
            SansAmount(
                (if (credit) "+" else "") + Money.format(txn.amountPaise, withDecimals = true),
                color = if (credit) palette.forest else palette.ink,
            )
        }
        Hairline(soft = true)
    }
}

@Composable
fun InsightsScreen(
    transactions: List<TransactionEntity>,
    selection: MonthSelection,
    onSelectionChange: (MonthSelection) -> Unit,
    onMerchantClick: (String) -> Unit,
    padding: PaddingValues,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    onSelect: (TransactionEntity) -> Unit = {},
) {
    val palette = LocalKoshPalette.current
    val catalog = LocalCategoryCatalog.current
    val current = remember { Periods.currentMonth() }
    var searchOpen by remember { mutableStateOf(query.isNotBlank()) }
    val searching = query.isNotBlank()
    val periodTxns = Periods.filter(transactions, selection) { it.timestamp }
    val debits = periodTxns.filter { it.direction == "DEBIT" && it.categoryId != Category.TRANSFER.id }
    val spent = spendTotal(periodTxns)
    val total = debits.sumOf { it.amountPaise }.coerceAtLeast(1)
    val byCategory = debits.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amountPaise } }
        .entries.sortedByDescending { it.value }
    val maxCat = byCategory.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1L
    val topMerchants = debits.groupBy { it.merchantDisplay ?: "Unknown" }
        .map { (name, list) ->
            val amount = list.sumOf { it.amountPaise }
            val visits = list.size
            val cat = list.groupingBy { it.categoryId }.eachCount().maxByOrNull { it.value }?.key
            Triple(name, amount, visits to cat)
        }
        .sortedByDescending { it.second }
        .take(10)

    val delta = selection.month?.let { month ->
        val prev = Periods.previous(month)
        val prevSpent = spendTotal(Periods.filter(transactions, MonthSelection(prev)) { it.timestamp })
        if (prevSpent <= 0L) null else {
            val pct = ((spent - prevSpent) * 100.0 / prevSpent).toInt()
            val sign = if (pct > 0) "+" else if (pct < 0) "−" else ""
            val label = prev.format(java.time.format.DateTimeFormatter.ofPattern("MMMM", java.util.Locale.ENGLISH))
            Triple(pct, "$sign${kotlin.math.abs(pct)}% vs $label", pct <= 0)
        }
    }

    val searchResults = if (searching) TransactionSearch.filter(transactions, query, catalog) { it.toSearchable() } else emptyList()

    LazyColumn(
        Modifier.fillMaxSize().padding(padding).background(palette.paper),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        item {
            MonthHeader(
                selection = selection,
                current = current,
                onChange = onSelectionChange,
                showSeal = false,
                searchOpen = searchOpen,
                onSearchToggle = {
                    searchOpen = !searchOpen
                    if (!searchOpen) onQueryChange("")
                },
            )
        }
        if (searchOpen || searching) {
            item { SearchField(query, onQueryChange) }
        }
        if (searching) {
            item {
                Text(
                    "${searchResults.size} result${if (searchResults.size == 1) "" else "s"} · searching all months",
                    style = KoshType.sub,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 8.dp),
                )
            }
            if (searchResults.isEmpty()) {
                item {
                    Text("No transactions match \"$query\".", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(26.dp))
                }
            }
            items(searchResults, key = { it.id }) { txn -> TransactionRow(txn, showDate = true) { onSelect(txn) } }
        } else {
            item {
                Column(Modifier.padding(horizontal = 26.dp).padding(top = 18.dp)) {
                    Text(spentKicker(selection, current, LocalDate.now()), style = KoshType.kicker, color = palette.muted)
                    Spacer(Modifier.height(8.dp))
                    HeroAmount(spent)
                    if (delta != null) {
                        Text(
                            delta.second,
                            style = KoshType.name.copy(fontSize = 13.sp),
                            color = if (delta.third) palette.forest else palette.sienna,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            item { SectionTitle("By category", "Share") }
            if (byCategory.isEmpty()) {
                item {
                    Text("No spends in ${Periods.label(selection)}.", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(horizontal = 26.dp))
                }
            }
            items(byCategory) { (cat, amount) ->
                val share = ((amount * 100) / total).toInt()
                Column(Modifier.padding(horizontal = 26.dp, vertical = 9.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text(catalog.plainLabel(cat) ?: "Uncategorized", style = KoshType.name.copy(fontSize = 14.5.sp), color = palette.ink, modifier = Modifier.weight(1f))
                        Text("$share%", style = KoshType.sub, color = palette.faint, modifier = Modifier.padding(end = 12.dp))
                        SansAmount(Money.format(amount), style = KoshType.amount.copy(fontSize = 14.5.sp))
                    }
                    Spacer(Modifier.height(7.dp))
                    Box(Modifier.fillMaxWidth().height(3.dp).background(palette.barTrack)) {
                        Box(
                            Modifier
                                .fillMaxWidth((amount.toFloat() / maxCat.toFloat()).coerceIn(0f, 1f))
                                .height(3.dp)
                                .background(palette.forest),
                        )
                    }
                }
            }
            item { SectionTitle("Top places & shops") }
            items(topMerchants) { (name, amount, meta) ->
                val (visits, cat) = meta
                Column(Modifier.padding(horizontal = 26.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onMerchantClick(name) }.padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MerchantMonogram(name, uncategorized = cat == null)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, style = KoshType.name, color = palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "$visits visit${if (visits == 1) "" else "s"} · ${shortCategoryLabel(catalog.plainLabel(cat))}",
                                style = KoshType.sub,
                                color = palette.muted,
                            )
                        }
                        SansAmount(Money.format(amount))
                        Spacer(Modifier.width(6.dp))
                        ChevronIcon()
                    }
                    Hairline(soft = true)
                }
            }
        }
    }
}

@Composable
fun ReviewScreen(
    pending: List<TransactionEntity>,
    onConfirm: (TransactionEntity, String, String?, Boolean) -> Unit,
    onIgnore: (TransactionEntity) -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
    padding: PaddingValues,
) {
    val palette = LocalKoshPalette.current
    LazyColumn(
        Modifier.fillMaxSize().padding(padding).background(palette.paper),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item {
            Text("Review", style = KoshType.month, color = palette.ink, modifier = Modifier.padding(horizontal = 26.dp, vertical = 10.dp))
            Text(
                if (pending.isEmpty()) "All caught up" else "${pending.size} spend${if (pending.size == 1) "" else "s"} waiting for a category",
                style = KoshType.sub,
                color = palette.muted,
                modifier = Modifier.padding(horizontal = 26.dp),
            )
        }
        if (pending.isEmpty()) {
            item {
                Text("Nothing to review.", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(26.dp))
            }
        }
        items(pending, key = { it.id }) { txn ->
            ReviewCard(
                txn,
                onConfirm = { c, m, learn -> onConfirm(txn, c, m, learn) },
                onIgnore = { onIgnore(txn) },
                onCreateCategory = onCreateCategory,
            )
        }
    }
}

@Composable
fun ReviewCard(
    txn: TransactionEntity,
    onConfirm: (String, String?, Boolean) -> Unit,
    onIgnore: () -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
) {
    val palette = LocalKoshPalette.current
    var merchant by remember(txn.id) { mutableStateOf(txn.merchantDisplay.orEmpty()) }
    var learn by remember(txn.id) { mutableStateOf(true) }
    val catalog = LocalCategoryCatalog.current
    Column(Modifier.padding(horizontal = 26.dp, vertical = 16.dp)) {
        HeroAmount(txn.amountPaise, style = KoshType.detailAmount)
        Spacer(Modifier.height(8.dp))
        Text(Dates.detailWhen(txn.timestamp), style = KoshType.sub, color = palette.muted)
        Text(
            listOfNotNull(txn.bankName, txn.accountLast4?.let { "••$it" }, txn.referenceId?.let { "UTR $it" }).joinToString(" · "),
            style = KoshType.sub,
            color = palette.muted,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(16.dp))
        UnderlineField(merchant, { merchant = it }, "Merchant / shop")
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Always tag this merchant", style = KoshType.name.copy(fontSize = 14.sp), color = palette.ink)
                Text("Applies to future spends from this shop", style = KoshType.sub, color = palette.muted)
            }
            KoshSwitch(learn) { learn = it }
        }
        Spacer(Modifier.height(16.dp))
        Text("CATEGORY", style = KoshType.kicker, color = palette.faint)
        Spacer(Modifier.height(10.dp))
        CategoryPills(
            current = txn.categoryId,
            options = catalog.spendOptions.filter { it.id != Category.TRANSFER.id },
            onPick = { onConfirm(it, merchant, learn) },
            onCreateCategory = onCreateCategory,
        )
        QuietLink("Mark as transfer / ignore", modifier = Modifier.fillMaxWidth().padding(top = 8.dp), onClick = onIgnore)
        Hairline(soft = true)
    }
}

private fun spentKicker(selection: MonthSelection, current: YearMonth, today: LocalDate): String = when {
    selection.isAllTime -> "TOTAL SPENT · ALL TIME"
    selection.month == current -> "TOTAL SPENT · ${today.dayOfMonth} DAYS"
    else -> "TOTAL SPENT · ${selection.month!!.lengthOfMonth()} DAYS"
}

private fun cadenceDays(selection: MonthSelection, current: YearMonth, today: LocalDate): List<LocalDate> {
    if (selection.isAllTime) {
        return (29 downTo 0).map { today.minusDays(it.toLong()) }
    }
    val month = selection.month ?: current
    val last = if (month == current) today.dayOfMonth else month.lengthOfMonth()
    return (1..last).map { month.atDay(it) }
}

private fun cadenceStartLabel(days: List<LocalDate>): String {
    val first = days.firstOrNull() ?: return ""
    return first.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH))
}

private fun cadenceEndLabel(days: List<LocalDate>): String {
    val last = days.lastOrNull() ?: return ""
    return last.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH))
}
