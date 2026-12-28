package com.sumitujjwal.kosh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import java.time.YearMonth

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

// ------------------------------------------------------------------ month switcher

@Composable
fun MonthSwitcher(
    selection: MonthSelection,
    current: YearMonth,
    onChange: (MonthSelection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = selection.month
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(
            onClick = { month?.let { onChange(MonthSelection(Periods.previous(it))) } },
            enabled = month != null,
        ) { Text("‹", fontSize = 24.sp) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onChange(MonthSelection(current)) }) {
            Text(Periods.label(selection), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (month != null && month != current) {
                Text("Tap to jump to current month", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { month?.let { onChange(MonthSelection(Periods.next(it, current))) } },
                enabled = month != null && Periods.canGoNext(month, current),
            ) { Text("›", fontSize = 24.sp) }
            FilterChip(
                selected = selection.isAllTime,
                onClick = { onChange(if (selection.isAllTime) MonthSelection(current) else MonthSelection(null)) },
                label = { Text("All time") },
            )
        }
    }
}

// ------------------------------------------------------------------ Pulse

@OptIn(ExperimentalLayoutApi::class)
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
    val catalog = LocalCategoryCatalog.current
    val current = remember { Periods.currentMonth() }
    var filter by remember { mutableStateOf(ModeFilter.ALL) }
    val searching = query.isNotBlank()

    val periodTxns = Periods.filter(transactions, selection) { it.timestamp }
    val debits = periodTxns.filter { it.direction == "DEBIT" && it.categoryId != Category.TRANSFER.id }
    val spent = spendTotal(periodTxns)

    val searchResults = if (searching) TransactionSearch.filter(transactions, query, catalog) { it.toSearchable() } else emptyList()
    val base = if (searching) searchResults else periodTxns
    val visible = base.filter { filter == ModeFilter.ALL || it.modeBucket() == filter }
    val grouped = visible.groupBy { Dates.dayLabel(it.timestamp) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Kosh", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            MonthSwitcher(selection, current, onSelectionChange)
            Text(Money.format(spent), fontSize = 44.sp, fontWeight = FontWeight.Bold)
            Text(
                (if (selection.isAllTime) "spent all time" else if (selection.month == current) "spent this month" else "spent in ${Periods.label(selection)}") +
                    " · ${debits.size} spends",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search merchant, VPA, category, UTR, amount…") },
                leadingIcon = { Text("🔍") },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = { onQueryChange("") }) { Text("×", fontSize = 20.sp) }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (searching) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("${searchResults.size} result${if (searchResults.size == 1) "" else "s"}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Searching all months", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeFilter.entries.forEach { f ->
                    val amount = if (f == ModeFilter.ALL) spent else debits.filter { it.modeBucket() == f }.sumOf { it.amountPaise }
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = if (filter == f && f != ModeFilter.ALL) ModeFilter.ALL else f },
                        label = { Text("${f.label} · ${Money.format(amount)}") },
                    )
                }
            }
        }
        if (pendingCount > 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenReview),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Needs Review ($pendingCount)", fontWeight = FontWeight.SemiBold)
                            Text("Tap to tag spends Kosh couldn't categorize", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Review ›", color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    if (searching) "No transactions match \"$query\"."
                    else "No transactions in ${Periods.label(selection)}. Use ‹ to see earlier months, run SMS backfill in Vault, or tap + Add for a cash spend.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        grouped.forEach { (day, list) ->
            item { Text(day, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp)) }
            items(list, key = { it.id }) { txn -> TransactionRow(txn) { onSelect(txn) } }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
fun TransactionRow(txn: TransactionEntity, showDate: Boolean = false, onClick: () -> Unit) {
    val catalog = LocalCategoryCatalog.current
    val dot = catalog.byId(txn.categoryId)?.color
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot != null && txn.direction == "DEBIT") {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(dot)))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(txn.merchantDisplay ?: "Unknown", fontWeight = FontWeight.Medium, maxLines = 1)
                val meta = listOfNotNull(
                    categoryLabel(txn.categoryId).takeIf { txn.direction == "DEBIT" } ?: "Credit",
                    txn.bankName,
                    txn.accountLast4?.let { "••$it" },
                    if (txn.source == "MANUAL") "Manual" else null,
                    if (showDate) Dates.dayLabel(txn.timestamp) else null,
                    Dates.timeLabel(txn.timestamp),
                ).joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (txn.status == "PENDING_REVIEW") {
                    Text("Needs review", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
                if (txn.linkedRefundId != null && txn.direction == "DEBIT") {
                    Text("Refunded", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            val credit = txn.direction == "CREDIT"
            Text(
                (if (credit) "+" else "−") + Money.format(txn.amountPaise),
                fontWeight = FontWeight.SemiBold,
                color = if (credit) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// ------------------------------------------------------------------ Insights

@Composable
fun InsightsScreen(
    transactions: List<TransactionEntity>,
    selection: MonthSelection,
    onSelectionChange: (MonthSelection) -> Unit,
    onMerchantClick: (String) -> Unit,
    padding: PaddingValues,
) {
    val current = remember { Periods.currentMonth() }
    val periodTxns = Periods.filter(transactions, selection) { it.timestamp }
    val debits = periodTxns.filter { it.direction == "DEBIT" && it.categoryId != Category.TRANSFER.id }
    val total = debits.sumOf { it.amountPaise }.coerceAtLeast(1)
    val byCategory = debits.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amountPaise } }
        .entries.sortedByDescending { it.value }
    val byMode = ModeFilter.entries.filter { it != ModeFilter.ALL }
        .map { m -> m to debits.filter { it.modeBucket() == m }.sumOf { it.amountPaise } }
    val topMerchants = debits.groupBy { it.merchantDisplay ?: "Unknown" }
        .mapValues { e -> e.value.sumOf { it.amountPaise } }.entries.sortedByDescending { it.value }.take(10)

    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Insights", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item { MonthSwitcher(selection, current, onSelectionChange) }
        item {
            Text(
                "${Money.format(spendTotal(periodTxns))} spent · ${debits.size} spends",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { Text("By category", style = MaterialTheme.typography.titleMedium) }
        if (byCategory.isEmpty()) item { Text("No spends in ${Periods.label(selection)}.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(byCategory) { (cat, amount) -> BarRow(categoryLabel(cat), amount, amount.toFloat() / total) }
        item { Text("Payment modes", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
        items(byMode) { (m, amount) -> BarRow(m.label, amount, amount.toFloat() / total) }
        item { Text("Top merchants & shops", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
        items(topMerchants) { (name, amount) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onMerchantClick(name) }.padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, maxLines = 1, modifier = Modifier.weight(1f))
                Text(Money.format(amount))
                Spacer(Modifier.width(8.dp))
                Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 20.sp)
            }
        }
        item { Spacer(Modifier.height(48.dp)) }
    }
}

@Composable
private fun BarRow(label: String, amount: Long, fraction: Float) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(Money.format(amount))
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

// ------------------------------------------------------------------ Review

@Composable
fun ReviewScreen(
    pending: List<TransactionEntity>,
    onConfirm: (TransactionEntity, String, String?, Boolean) -> Unit,
    onIgnore: (TransactionEntity) -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
    padding: PaddingValues,
) {
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Review Queue", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        if (pending.isEmpty()) item { Text("All caught up — nothing to review.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewCard(
    txn: TransactionEntity,
    onConfirm: (String, String?, Boolean) -> Unit,
    onIgnore: () -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
) {
    var merchant by remember(txn.id) { mutableStateOf(txn.merchantDisplay.orEmpty()) }
    var learn by remember(txn.id) { mutableStateOf(true) }
    val catalog = LocalCategoryCatalog.current
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Money.format(txn.amountPaise), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(Dates.fullLabel(txn.timestamp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                listOfNotNull(txn.bankName, txn.accountLast4?.let { "••$it" }, txn.referenceId?.let { "Ref $it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Merchant / shop") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Switch(checked = learn, onCheckedChange = { learn = it })
                Spacer(Modifier.width(8.dp))
                Text("Always tag this VPA / merchant", style = MaterialTheme.typography.bodySmall)
            }
            CategoryPicker(
                current = txn.categoryId,
                options = catalog.spendOptions.filter { it.id != Category.TRANSFER.id },
                onPick = { onConfirm(it, merchant, learn) },
                onCreateCategory = onCreateCategory,
            )
            TextButton(onClick = onIgnore) { Text("Mark as Transfer / Ignore") }
        }
    }
}

