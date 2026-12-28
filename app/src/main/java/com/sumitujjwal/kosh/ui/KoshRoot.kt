package com.sumitujjwal.kosh.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.domain.period.Periods
import com.sumitujjwal.kosh.export.Exporter
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: String) {
    PULSE("Pulse", "◉"),
    INSIGHTS("Insights", "▤"),
    REVIEW("Review", "✓"),
    VAULT("Vault", "🔒"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KoshRoot(openReview: Boolean = false, vm: KoshViewModel = viewModel()) {
    var tab by remember { mutableStateOf(if (openReview) Tab.REVIEW else Tab.PULSE) }
    val transactions by vm.transactions.collectAsState()
    val pending by vm.pending.collectAsState()
    val deleted by vm.deleted.collectAsState()
    val catalog by vm.catalog.collectAsState()
    val rules by vm.rules.collectAsState()
    val templates by vm.templates.collectAsState()
    val quiet by vm.quietHours.collectAsState()
    val backfillDays by vm.backfillDays.collectAsState()
    val backfillStatus by vm.backfillStatus.collectAsState()
    val backfillRunning by vm.backfillRunning.collectAsState()
    val backfillProgress by vm.backfillProgress.collectAsState()

    var showAdd by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var merchantSheet by remember { mutableStateOf<String?>(null) }
    var exportFormat by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val currentMonth = remember { Periods.currentMonth() }
    var pulseMonth by remember { mutableStateOf<String?>(currentMonth.toString()) }
    var insightsMonth by remember { mutableStateOf<String?>(currentMonth.toString()) }
    val pulseSelection = MonthSelection(pulseMonth?.let { java.time.YearMonth.parse(it) })
    val insightsSelection = MonthSelection(insightsMonth?.let { java.time.YearMonth.parse(it) })

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val fmt = exportFormat
        exportFormat = null
        if (uri != null && fmt != null) {
            scope.launch {
                val rows = vm.exportRows()
                val content = if (fmt == "csv") Exporter.toCsv(rows) else Exporter.toJson(rows)
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            }
        }
    }

    CompositionLocalProvider(LocalCategoryCatalog provides catalog) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Text(if (t == Tab.REVIEW && pending.isNotEmpty()) "${t.icon}${pending.size}" else t.icon) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
            floatingActionButton = {
                if (tab == Tab.PULSE) {
                    FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "Add expense") }
                }
            },
        ) { padding ->
            when (tab) {
                Tab.PULSE -> PulseScreen(
                    transactions = transactions,
                    pendingCount = pending.size,
                    selection = pulseSelection,
                    onSelectionChange = { pulseMonth = it.month?.toString() },
                    query = query,
                    onQueryChange = { query = it },
                    onOpenReview = { tab = Tab.REVIEW },
                    onSelect = { selectedId = it.id },
                    padding = padding,
                )
                Tab.INSIGHTS -> InsightsScreen(
                    transactions = transactions,
                    selection = insightsSelection,
                    onSelectionChange = { insightsMonth = it.month?.toString() },
                    onMerchantClick = { merchantSheet = it },
                    padding = padding,
                )
                Tab.REVIEW -> ReviewScreen(
                    pending,
                    onConfirm = { txn, cat, merchant, learn -> vm.confirm(txn.id, cat, merchant, learn) },
                    onIgnore = { vm.ignore(it.id) },
                    onCreateCategory = vm::createCategory,
                    padding = padding,
                )
                Tab.VAULT -> VaultScreen(
                    rules = rules,
                    templates = templates,
                    quiet = quiet,
                    encrypted = vm.encrypted,
                    backfillStatus = backfillStatus,
                    backfillRunning = backfillRunning,
                    backfillProgress = backfillProgress,
                    backfillDays = backfillDays,
                    onBackfillDaysChange = vm::setBackfillDays,
                    onRunBackfill = { vm.runBackfill() },
                    onQuietChange = vm::setQuietHours,
                    onDeleteRule = vm::deleteRule,
                    onExport = { fmt ->
                        exportFormat = fmt
                        createDoc.launch(if (fmt == "csv") "kosh-export.csv" else "kosh-export.json")
                    },
                    transactions = transactions,
                    deleted = deleted,
                    catalog = catalog,
                    onCreateCategory = vm::createCategory,
                    onDeleteCategory = vm::deleteCategory,
                    onResetAll = vm::resetAll,
                    onRestore = vm::restore,
                    onRestoreAll = vm::restoreAll,
                    onDeleteForever = vm::deleteForever,
                    onEmptyBin = vm::emptyBin,
                    padding = padding,
                )
            }
        }

        if (showAdd) {
            ModalBottomSheet(onDismissRequest = { showAdd = false }) {
                ManualEntrySheet(
                    onSave = { amount, merchant, cat, instrument, note ->
                        vm.addManual(amount, merchant, cat, instrument, note)
                        showAdd = false
                    },
                    onCancel = { showAdd = false },
                    onCreateCategory = vm::createCategory,
                )
            }
        }

        merchantSheet?.let { name ->
            val list = Periods.filter(transactions, insightsSelection) { it.timestamp }
                .filter { (it.merchantDisplay ?: "Unknown") == name }
            ModalBottomSheet(onDismissRequest = { merchantSheet = null }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "${list.size} transaction${if (list.size == 1) "" else "s"} · ${Money.format(list.filter { it.direction == "DEBIT" }.sumOf { it.amountPaise })} spent · ${Periods.label(insightsSelection)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list, key = { it.id }) { txn ->
                            TransactionRow(txn, showDate = true) {
                                merchantSheet = null
                                selectedId = txn.id
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        val selected = selectedId?.let { id -> (transactions + pending).firstOrNull { it.id == id } }
        if (selectedId != null && selected == null) selectedId = null
        selected?.let { txn ->
            ModalBottomSheet(onDismissRequest = { selectedId = null }) {
                TransactionDetailSheet(
                    txn = txn,
                    onConfirm = { c, m, learn -> vm.confirm(txn.id, c, m, learn); selectedId = null },
                    onIgnore = { vm.ignore(txn.id); selectedId = null },
                    onMoveToBin = { vm.moveToBin(txn.id); selectedId = null },
                    onCreateCategory = vm::createCategory,
                )
            }
        }
    }
}

@Composable
fun TransactionDetailSheet(
    txn: TransactionEntity,
    onConfirm: (String, String?, Boolean) -> Unit,
    onIgnore: () -> Unit,
    onMoveToBin: () -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val catalog = LocalCategoryCatalog.current
    Column(
        Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (txn.status == "PENDING_REVIEW") {
            ReviewCard(txn, onConfirm = onConfirm, onIgnore = onIgnore, onCreateCategory = onCreateCategory)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    (if (txn.direction == "CREDIT") "+" else "−") + Money.format(txn.amountPaise),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(txn.merchantDisplay ?: "Unknown", style = MaterialTheme.typography.titleMedium)
            Text(Dates.fullLabel(txn.timestamp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            DetailLine("Category", categoryLabel(txn.categoryId))
            txn.bankName?.let { DetailLine("Bank", it) }
            txn.accountLast4?.let { DetailLine(if (txn.instrumentType == "CREDIT_CARD" || txn.instrumentType == "DEBIT_CARD") "Card" else "Account", "••$it") }
            DetailLine("Paid via", if (txn.viaUpi) "UPI" else txn.instrumentType.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() })
            txn.referenceId?.let { DetailLine("Reference / UTR", it) }
            DetailLine("Source", txn.source.lowercase().replaceFirstChar { it.uppercase() })
            txn.note?.let { DetailLine("Note", it) }
            if (txn.linkedRefundId != null) DetailLine("Refund", if (txn.direction == "DEBIT") "Refunded" else "Linked to original spend")
            Spacer(Modifier.height(4.dp))
            Text("Change category", style = MaterialTheme.typography.labelLarge)
            CategoryPicker(
                current = txn.categoryId,
                options = catalog.spendOptions,
                onPick = { onConfirm(it, null, true) },
                onCreateCategory = onCreateCategory,
            )
        }
        OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text("🗑 Move to Bin", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Move to Bin?",
            message = "This transaction will stay in the Recycle Bin for 30 days, where you can restore it. After that it is permanently deleted.",
            confirmLabel = "Move to Bin",
            onConfirm = onMoveToBin,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ManualEntrySheet(
    onSave: (Long, String, String?, InstrumentType, String?) -> Unit,
    onCancel: () -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
) {
    var amount by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var instrument by remember { mutableStateOf(InstrumentType.CASH) }
    val paise = Money.parseToPaise(amount)
    val catalog = LocalCategoryCatalog.current

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Add expense", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text("Amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(merchant, { merchant = it }, label = { Text("Shop / paid to") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(InstrumentType.CASH to "Cash", InstrumentType.UPI to "UPI", InstrumentType.CREDIT_CARD to "Card", InstrumentType.BANK to "Bank").forEach { (i, label) ->
                FilterChip(selected = instrument == i, onClick = { instrument = i }, label = { Text(label) })
            }
        }
        Text("Category")
        CategoryPicker(
            current = category,
            options = catalog.spendCategoriesSafe(),
            onPick = { category = it.ifEmpty { null } },
            onCreateCategory = onCreateCategory,
            allowDeselect = true,
        )
        OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { paise?.let { onSave(it, merchant.trim(), category, instrument, note.trim().ifEmpty { null }) } }, enabled = paise != null) {
                Text("Save")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun com.sumitujjwal.kosh.domain.model.CategoryCatalog.spendCategoriesSafe() =
    spendOptions.filter { it.id != Category.INCOME.id }
