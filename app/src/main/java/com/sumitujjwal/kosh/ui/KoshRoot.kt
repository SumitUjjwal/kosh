package com.sumitujjwal.kosh.ui

import android.app.Activity
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumitujjwal.kosh.R
import com.sumitujjwal.kosh.data.db.MerchantRuleEntity
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.MerchantNames
import com.sumitujjwal.kosh.domain.parser.TransactionParser
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.domain.period.Periods
import com.sumitujjwal.kosh.export.Exporter
import com.sumitujjwal.kosh.export.JsonImporter
import com.sumitujjwal.kosh.ui.theme.KoshType
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: Int) {
    PULSE("Pulse", R.drawable.ic_pulse),
    INSIGHTS("Insights", R.drawable.ic_insights),
    REVIEW("Review", R.drawable.ic_review),
    VAULT("Vault", R.drawable.ic_vault),
}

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
    val themePreference by vm.themePreference.collectAsState()

    var showAdd by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var merchantSheet by remember { mutableStateOf<String?>(null) }
    var exportFormat by remember { mutableStateOf<String?>(null) }
    var importJson by remember { mutableStateOf<String?>(null) }
    var importPreview by remember { mutableStateOf<JsonImporter.Classification?>(null) }
    var importBusy by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var pulseSearchOpen by rememberSaveable { mutableStateOf(false) }
    var insightsSearchOpen by rememberSaveable { mutableStateOf(false) }
    var lastBackAt by remember { mutableLongStateOf(0L) }
    val currentMonth = remember { Periods.currentMonth() }
    var pulseMonth by remember { mutableStateOf<String?>(currentMonth.toString()) }
    var insightsMonth by remember { mutableStateOf<String?>(currentMonth.toString()) }
    val pulseSelection = MonthSelection(pulseMonth?.let { java.time.YearMonth.parse(it) })
    val insightsSelection = MonthSelection(insightsMonth?.let { java.time.YearMonth.parse(it) })

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalKoshPalette.current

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

    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val json = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (json == null) {
                Toast.makeText(context, "Could not read that file", Toast.LENGTH_SHORT).show()
                return@launch
            }
            importJson = json
            importPreview = vm.previewImport(json)
        }
    }

    val overlay = remember { OverlayController() }
    val searchOpen = when (tab) {
        Tab.PULSE -> pulseSearchOpen || query.isNotBlank()
        Tab.INSIGHTS -> insightsSearchOpen || query.isNotBlank()
        else -> false
    }
    BackHandler(enabled = !overlay.active) {
        when {
            searchOpen -> {
                pulseSearchOpen = false
                insightsSearchOpen = false
                query = ""
            }
            tab != Tab.PULSE -> tab = Tab.PULSE
            else -> {
                val now = SystemClock.elapsedRealtime()
                if (now - lastBackAt <= 2_000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackAt = now
                    Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    CompositionLocalProvider(
        LocalCategoryCatalog provides catalog,
        LocalOverlayController provides overlay,
    ) {
        Box(Modifier.fillMaxSize().background(palette.paper).overlayBlur()) {
        Scaffold(
            containerColor = palette.paper,
            bottomBar = {
                EditorialNav(
                    tab = tab,
                    pendingCount = pending.size,
                    onTab = { tab = it },
                )
            },
            floatingActionButton = {
                if (tab == Tab.PULSE) {
                    Box(
                        Modifier
                            .size(54.dp)
                            .shadow(10.dp, CircleShape)
                            .clip(CircleShape)
                            .background(palette.fill)
                            .editorialClickable(haptic = true) { showAdd = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_plus),
                            contentDescription = "Add expense",
                            tint = palette.onFill,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            },
        ) { padding ->
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                label = "tabSwitch",
            ) { shownTab ->
            when (shownTab) {
                Tab.PULSE -> PulseScreen(
                    transactions = transactions,
                    pendingCount = pending.size,
                    selection = pulseSelection,
                    onSelectionChange = { pulseMonth = it.month?.toString() },
                    query = query,
                    onQueryChange = { query = it },
                    searchOpen = pulseSearchOpen,
                    onSearchOpenChange = { pulseSearchOpen = it },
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
                    query = query,
                    onQueryChange = { query = it },
                    searchOpen = insightsSearchOpen,
                    onSearchOpenChange = { insightsSearchOpen = it },
                    onSelect = { selectedId = it.id },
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
                    onResetRange = vm::resetRange,
                    onImport = { openDoc.launch(arrayOf("application/json")) },
                    importPreview = importPreview,
                    importBusy = importBusy,
                    onConfirmImport = {
                        val json = importJson
                        if (json != null && !importBusy) {
                            importBusy = true
                            scope.launch {
                                val result = vm.commitImport(json)
                                importBusy = false
                                importPreview = null
                                importJson = null
                                Toast.makeText(context, result.describe(), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDismissImportPreview = {
                        if (!importBusy) {
                            importPreview = null
                            importJson = null
                        }
                    },
                    onRestore = vm::restore,
                    onRestoreAll = vm::restoreAll,
                    onDeleteForever = vm::deleteForever,
                    onEmptyBin = vm::emptyBin,
                    themePreference = themePreference,
                    onThemeChange = vm::setThemePreference,
                    padding = padding,
                )
            }
            }
        }

        if (showAdd) {
            KoshModalSheet(onDismissRequest = { showAdd = false }) {
                ManualEntrySheet(
                    onSave = { amount, merchant, cat, instrument, note, direction ->
                        vm.addManual(amount, merchant, cat, instrument, note, direction)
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
            KoshModalSheet(onDismissRequest = { merchantSheet = null }) {
                Column(Modifier.padding(bottom = 16.dp)) {
                    Text(name, style = KoshType.section, color = palette.ink, modifier = Modifier.padding(horizontal = 26.dp))
                    Text(
                        "${list.size} transaction${if (list.size == 1) "" else "s"} · ${Money.format(list.filter { it.direction == "DEBIT" }.sumOf { it.amountPaise })} spent · ${Periods.label(insightsSelection)}",
                        style = KoshType.sub,
                        color = palette.muted,
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 6.dp),
                    )
                    LazyColumn(Modifier.heightIn(max = 480.dp)) {
                        items(list, key = { it.id }) { txn ->
                            TransactionRow(txn, showDate = true) {
                                merchantSheet = null
                                selectedId = txn.id
                            }
                        }
                    }
                }
            }
        }

        val selected = selectedId?.let { id -> (transactions + pending).firstOrNull { it.id == id } }
        if (selectedId != null && selected == null) selectedId = null
        selected?.let { txn ->
            KoshModalSheet(onDismissRequest = { selectedId = null }) {
                TransactionDetailSheet(
                    txn = txn,
                    rules = rules,
                    onConfirm = { c, m, learn -> vm.confirm(txn.id, c, m, learn) },
                    onRename = { vm.renameMerchant(txn.id, it) },
                    onIgnore = { vm.ignore(txn.id); selectedId = null },
                    onMoveToBin = { vm.moveToBin(txn.id); selectedId = null },
                    onCreateCategory = vm::createCategory,
                )
            }
        }
        }
    }
}

@Composable
private fun EditorialNav(tab: Tab, pendingCount: Int, onTab: (Tab) -> Unit) {
    val palette = LocalKoshPalette.current
    Column(Modifier.fillMaxWidth().background(palette.paper).navigationBarsPadding()) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 6.dp, vertical = 8.dp)) {
            Tab.entries.forEach { t ->
                val on = tab == t
                val tint by animateColorAsState(
                    targetValue = if (on) palette.ink else palette.faint,
                    animationSpec = tween(180),
                    label = "tabTint-${t.label}",
                )
                Column(
                    Modifier.weight(1f).editorialClickable(haptic = true, pressedScale = 0.94f) { onTab(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        painterResource(t.icon),
                        contentDescription = t.label,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        if (t == Tab.REVIEW && pendingCount > 0) "${t.label} $pendingCount" else t.label,
                        style = KoshType.tab,
                        color = tint,
                    )
                }
            }
        }
    }
}

@Composable
fun TransactionDetailSheet(
    txn: TransactionEntity,
    rules: List<MerchantRuleEntity> = emptyList(),
    onConfirm: (String, String?, Boolean) -> Unit,
    onRename: (String) -> Unit = {},
    onIgnore: () -> Unit,
    onMoveToBin: () -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var category by remember(txn.id) { mutableStateOf(txn.categoryId) }
    var editingMerchant by remember(txn.id) { mutableStateOf(false) }
    val merchant = txn.merchantDisplay ?: "Unknown"
    val merchantKey = txn.merchantKey ?: TransactionParser.merchantKey(merchant)
    val ruleExists = merchantKey != null && rules.any { it.pattern.equals(merchantKey, ignoreCase = true) }
    var learn by remember(txn.id, merchantKey) { mutableStateOf(ruleExists) }
    val catalog = LocalCategoryCatalog.current
    val palette = LocalKoshPalette.current
    val credit = txn.direction == "CREDIT"
    val canLearn = MerchantNames.canLearnRule(merchant, merchantKey)
    Column(
        Modifier.padding(horizontal = 26.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (txn.status == "PENDING_REVIEW") {
            ReviewCard(txn, onConfirm = onConfirm, onIgnore = onIgnore, onCreateCategory = onCreateCategory)
        } else {
            HeroAmount(txn.amountPaise, style = KoshType.detailAmount, credit = credit)
            Spacer(Modifier.height(10.dp))
            MerchantTitleEditor(
                merchant = merchant,
                editing = editingMerchant,
                onEditingChange = { editingMerchant = it },
                onSave = { name ->
                    onRename(name)
                    editingMerchant = false
                },
            )
            Spacer(Modifier.height(6.dp))
            Text(Dates.detailWhen(txn.timestamp), style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
            Spacer(Modifier.height(22.dp))
            Hairline()
            MetaRow("Paid via", paidViaLabel(txn.bankName, txn.accountLast4, txn.viaUpi, txn.instrumentType))
            txn.referenceId?.let { MetaRow("UTR", it, mono = true) }
            MetaRow("Source", txn.source.lowercase().replaceFirstChar { it.uppercase() })
            txn.note?.let { MetaRow("Note", it) }
            if (txn.linkedRefundId != null) {
                MetaRow("Refund", if (txn.direction == "DEBIT") "Refunded" else "Linked to original spend")
            }
            Spacer(Modifier.height(18.dp))
            Text("CATEGORY", style = KoshType.kicker, color = palette.faint, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth()) {
                CategoryPills(
                    current = category,
                    options = catalog.spendOptions,
                    onPick = { id ->
                        category = id
                        onConfirm(id, null, learn && canLearn)
                    },
                    onCreateCategory = onCreateCategory,
                )
            }
            if (canLearn && category != null) {
                Spacer(Modifier.height(16.dp))
                Hairline()
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Always tag $merchant as ${shortCategoryLabel(catalog.plainLabel(category))}",
                            style = KoshType.name.copy(fontSize = 14.sp),
                            color = palette.ink,
                        )
                        Text("Applies to future spends from this merchant", style = KoshType.sub, color = palette.muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    KoshSwitch(learn) {
                        learn = it
                        category?.let { id -> onConfirm(id, null, it) }
                    }
                }
            }
        }
        QuietLink(
            "Move to Recycle Bin",
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp),
            onClick = { confirmDelete = true },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Move to Recycle Bin?",
            message = "This transaction will stay in the Recycle Bin for 30 days, where you can restore it. After that it is permanently deleted.",
            confirmLabel = "Move to Bin",
            onConfirm = onMoveToBin,
            onDismiss = { confirmDelete = false },
            stacked = true,
        )
    }
}

@Composable
private fun MerchantTitleEditor(
    merchant: String,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onSave: (String) -> Unit,
) {
    val palette = LocalKoshPalette.current
    val placeholder = MerchantNames.isGenericPlaceholder(merchant)
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var draft by remember(merchant, editing) { mutableStateOf(if (placeholder) "" else merchant) }
    fun save() {
        val name = draft.trim()
        if (name.isNotEmpty()) onSave(name) else onEditingChange(false)
        keyboard?.hide()
    }
    LaunchedEffect(editing) {
        if (editing) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    if (!editing) {
        Row(
            Modifier.clickable { onEditingChange(true) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(merchant, style = KoshType.name.copy(fontSize = 20.sp), color = palette.ink, textAlign = TextAlign.Center)
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(R.drawable.ic_edit),
                contentDescription = "Edit merchant",
                tint = palette.faint,
                modifier = Modifier.size(16.dp),
            )
        }
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        UnderlineField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = "Merchant / shop",
            modifier = Modifier.focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            QuietLink("Cancel", onClick = {
                onEditingChange(false)
                keyboard?.hide()
            })
            QuietLink("Save", color = palette.ink, onClick = { save() })
        }
    }
}

@Composable
fun ManualEntrySheet(
    onSave: (Long, String, String?, InstrumentType, String?, Direction) -> Unit,
    onCancel: () -> Unit,
    onCreateCategory: suspend (String, Int) -> String?,
) {
    var amount by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var instrument by remember { mutableStateOf(InstrumentType.CASH) }
    var income by remember { mutableStateOf(false) }
    val paise = amount.takeIf { it.isNotBlank() && it != "0" && it != "0." }?.let { Money.parseToPaise(it) }
    val catalog = LocalCategoryCatalog.current
    val palette = LocalKoshPalette.current
    val display = amount.ifBlank { "0" }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp).padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.width(220.dp)) {
            SegmentTab("Expense", !income, Modifier.weight(1f)) { income = false }
            SegmentTab("Income", income, Modifier.weight(1f)) {
                income = true
                if (category == null) category = Category.INCOME.id
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("₹", style = KoshType.keypadAmount.copy(fontSize = KoshType.keypadAmount.fontSize * 0.62f), color = palette.muted)
            Spacer(Modifier.width(4.dp))
            Text(display, style = KoshType.keypadAmount, color = palette.ink)
            Box(Modifier.padding(start = 3.dp).width(2.dp).height(42.dp).background(palette.forest))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            ModeWord("Cash", instrument == InstrumentType.CASH) { instrument = InstrumentType.CASH }
            ModeWord("UPI", instrument == InstrumentType.UPI) { instrument = InstrumentType.UPI }
            ModeWord("Card", instrument == InstrumentType.CREDIT_CARD) { instrument = InstrumentType.CREDIT_CARD }
            ModeWord("Bank", instrument == InstrumentType.BANK) { instrument = InstrumentType.BANK }
        }
        Spacer(Modifier.height(18.dp))
        UnderlineField(
            merchant,
            { merchant = it },
            if (income) "Where did it come from?" else "Where did you spend?",
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth()) {
            CategoryPills(
                current = category,
                options = if (income) catalog.all.filter { it.id == Category.INCOME.id || it.custom } else catalog.spendOptions.filter { it.id != Category.INCOME.id },
                onPick = { category = it.takeIf { id -> id.isNotEmpty() } },
                onCreateCategory = onCreateCategory,
                allowDeselect = true,
            )
        }
        Spacer(Modifier.height(8.dp))
        Keypad(amount) { amount = it }
        Spacer(Modifier.height(8.dp))
        val saveLabel = if (paise != null) "Save ${Money.format(paise)}" else "Save"
        FillButton(saveLabel, enabled = paise != null) {
            paise?.let {
                val cat = category ?: if (income) Category.INCOME.id else null
                val name = merchant.trim().ifBlank { if (income) "Income" else "Cash expense" }
                onSave(it, name, cat, instrument, null, if (income) Direction.CREDIT else Direction.DEBIT)
            }
        }
        QuietLink("Cancel", modifier = Modifier.fillMaxWidth(), onClick = onCancel)
    }
}

@Composable
private fun SegmentTab(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalKoshPalette.current
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            style = KoshType.name.copy(fontSize = 14.sp),
            color = if (on) palette.ink else palette.faint,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(if (on) palette.ink else palette.hairline))
    }
}

@Composable
private fun ModeWord(label: String, on: Boolean, onClick: () -> Unit) {
    val palette = LocalKoshPalette.current
    Text(
        label,
        style = KoshType.name.copy(fontSize = 13.5.sp),
        color = if (on) palette.ink else palette.faint,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun Keypad(value: String, onChange: (String) -> Unit) {
    val palette = LocalKoshPalette.current
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", "⌫")
    Column(Modifier.fillMaxWidth()) {
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    Box(
                        Modifier.weight(1f).height(52.dp).clickable {
                            onChange(applyKey(value, key))
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == "⌫") {
                            Icon(painterResource(R.drawable.ic_backspace), contentDescription = "Delete", tint = palette.muted, modifier = Modifier.size(22.dp))
                        } else {
                            Text(key, style = KoshType.keypad, color = palette.ink)
                        }
                    }
                }
            }
        }
    }
}

private fun applyKey(current: String, key: String): String {
    if (key == "⌫") return current.dropLast(1)
    if (key == ".") {
        if (current.contains('.')) return current
        return if (current.isEmpty()) "0." else "$current."
    }
    val next = if (current == "0") key else current + key
    val parts = next.split('.')
    if (parts.size == 2 && parts[1].length > 2) return current
    if (parts[0].length > 8) return current
    return next
}

private fun com.sumitujjwal.kosh.domain.model.CategoryCatalog.spendCategoriesSafe() =
    spendOptions.filter { it.id != Category.INCOME.id }
