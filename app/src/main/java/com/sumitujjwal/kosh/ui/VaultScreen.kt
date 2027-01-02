package com.sumitujjwal.kosh.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sumitujjwal.kosh.data.db.MerchantRuleEntity
import com.sumitujjwal.kosh.data.db.ParserTemplateEntity
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.bin.BackfillDays
import com.sumitujjwal.kosh.domain.bin.RecycleBin
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.period.DayBounds
import com.sumitujjwal.kosh.domain.quiet.QuietHoursConfig
import com.sumitujjwal.kosh.export.JsonImporter
import com.sumitujjwal.kosh.ui.theme.KoshType
import com.sumitujjwal.kosh.ui.theme.LocalKoshPalette
import com.sumitujjwal.kosh.ui.theme.ThemePreference
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

fun hasSmsPermission(c: Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(c, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

fun hasNotificationAccess(c: Context) = NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

fun hasPostNotifications(c: Context) =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

fun isBatteryUnrestricted(c: Context) =
    c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    rules: List<MerchantRuleEntity>,
    templates: List<ParserTemplateEntity>,
    quiet: QuietHoursConfig,
    encrypted: Boolean,
    backfillStatus: String?,
    backfillRunning: Boolean,
    backfillProgress: Float,
    backfillDays: Int,
    onBackfillDaysChange: (Int) -> Unit,
    onRunBackfill: () -> Unit,
    onQuietChange: (QuietHoursConfig) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onExport: (String) -> Unit,
    transactions: List<TransactionEntity>,
    deleted: List<TransactionEntity>,
    catalog: CategoryCatalog,
    onCreateCategory: suspend (String, Int) -> String?,
    onDeleteCategory: (String) -> Unit,
    onResetAll: () -> Unit,
    onResetRange: (Long, Long) -> Unit,
    onImport: () -> Unit,
    importPreview: JsonImporter.Classification? = null,
    importBusy: Boolean = false,
    onConfirmImport: () -> Unit = {},
    onDismissImportPreview: () -> Unit = {},
    onRestore: (Long) -> Unit,
    onRestoreAll: () -> Unit,
    onDeleteForever: (Long) -> Unit,
    onEmptyBin: () -> Unit,
    themePreference: ThemePreference,
    onThemeChange: (ThemePreference) -> Unit,
    padding: PaddingValues,
) {
    var showBin by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var showRangeReset by remember { mutableStateOf(false) }
    var confirmRangeReset by remember { mutableStateOf(false) }
    var rangeFrom by remember { mutableStateOf<LocalDate?>(null) }
    var rangeTo by remember { mutableStateOf<LocalDate?>(null) }
    var deleteCategoryId by remember { mutableStateOf<String?>(null) }
    var showNewCategory by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val palette = LocalKoshPalette.current
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    val smsOk = remember(refresh) { hasSmsPermission(context) }
    val listenerOk = remember(refresh) { hasNotificationAccess(context) }
    val postOk = remember(refresh) { hasPostNotifications(context) }
    val batteryOk = remember(refresh) { isBatteryUnrestricted(context) }
    val granted = listOf(smsOk, listenerOk, postOk, batteryOk).count { it }
    val builtIn = catalog.all.count { !it.custom && it.id != Category.INCOME.id }
    val custom = catalog.custom.size

    LazyColumn(
        Modifier.fillMaxSize().padding(padding).background(palette.paper),
        contentPadding = PaddingValues(bottom = 36.dp),
    ) {
        item {
            Text("Vault", style = KoshType.vaultTitle, color = palette.ink, modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 10.dp))
            Text(
                if (encrypted) "100% on-device · SQLCipher AES-256 · Zero network"
                else "Encryption unavailable on this runtime · Zero network",
                style = KoshType.sub,
                color = palette.muted,
                modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 8.dp),
            )
        }
        item { VaultSection("Capture") }
        item {
            VaultRow("Permissions", onClick = { showPermissions = true }) {
                if (granted == 4) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(palette.forest))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (granted == 4) "All 4 granted" else "$granted of 4 granted", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                ChevronIcon()
            }
        }
        item {
            VaultRow("Quiet hours") {
                Text("${clockLabel(quiet.startMinute)} – ${clockLabel(quiet.endMinute)}", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                Spacer(Modifier.width(10.dp))
                KoshSwitch(quiet.enabled) { onQuietChange(quiet.copy(enabled = it)) }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 26.dp).padding(bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Text("SMS backfill", style = KoshType.name.copy(fontSize = 16.sp), color = palette.ink)
                    Text("Last $backfillDays days", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = backfillDays.toFloat(),
                        onValueChange = { onBackfillDaysChange(it.roundToInt()) },
                        valueRange = BackfillDays.MIN.toFloat()..BackfillDays.MAX.toFloat(),
                        steps = BackfillDays.MAX - BackfillDays.MIN - 1,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.ink,
                            activeTrackColor = palette.forest,
                            inactiveTrackColor = palette.sliderTrack,
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(1.dp, palette.pillBorder, RoundedCornerShape(999.dp))
                            .clickable(enabled = !backfillRunning && smsOk, onClick = onRunBackfill)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(if (backfillRunning) "…" else "Run", style = KoshType.name.copy(fontSize = 13.sp), color = palette.ink)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(end = 62.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("7 days", style = KoshType.sub.copy(fontSize = 11.sp), color = palette.faint)
                    Text("90 days", style = KoshType.sub.copy(fontSize = 11.sp), color = palette.faint)
                }
                if (backfillRunning) {
                    LinearProgressIndicator(
                        progress = { backfillProgress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = palette.forest,
                        trackColor = palette.barTrack,
                    )
                }
                backfillStatus?.let {
                    Text(it, style = KoshType.sub, color = palette.forest, modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(12.dp))
                Hairline(soft = true)
            }
        }
        item { VaultSection("Appearance") }
        item {
            Column(Modifier.padding(horizontal = 26.dp)) {
                Text("Theme", style = KoshType.name.copy(fontSize = 16.sp), color = palette.ink, modifier = Modifier.padding(top = 12.dp, bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { option ->
                        val on = themePreference == option
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (on) palette.fill else androidx.compose.ui.graphics.Color.Transparent)
                                .border(1.dp, if (on) palette.fill else palette.pillBorder, RoundedCornerShape(999.dp))
                                .editorialClickable { onThemeChange(option) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(option.label, style = KoshType.pill, color = if (on) palette.onFill else palette.ink)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Hairline(soft = true)
            }
        }
        item { VaultSection("History & rules") }
        item {
            VaultRow("Categories", onClick = { showCategories = true }) {
                Text("$builtIn built-in, $custom custom", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                ChevronIcon()
            }
        }
        item {
            VaultRow("Merchant rules & templates", onClick = { showRules = true }) {
                Text("${rules.size} active", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                ChevronIcon()
            }
        }
        item {
            VaultRow("Recycle Bin", onClick = { showBin = true }) {
                Text("${deleted.size} item${if (deleted.size == 1) "" else "s"} · auto-purges in 30d", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                ChevronIcon()
            }
        }
        item {
            VaultRow(
                "Reset a date range",
                destructive = true,
                onClick = { showRangeReset = true },
            ) {
                Text(
                    if (transactions.isEmpty()) "Nothing to reset" else "Pick from – to",
                    style = KoshType.sub.copy(fontSize = 13.5.sp),
                    color = palette.sienna,
                )
                ChevronIcon(tint = palette.sienna)
            }
        }
        item {
            VaultRow(
                "Reset all transactions",
                destructive = true,
                onClick = { if (transactions.isNotEmpty()) confirmReset = true },
            ) {
                Text(
                    if (transactions.isEmpty()) "Nothing to reset" else "${transactions.size} spend${if (transactions.size == 1) "" else "s"}",
                    style = KoshType.sub.copy(fontSize = 13.5.sp),
                    color = palette.sienna,
                )
                ChevronIcon(tint = palette.sienna)
            }
        }
        item { VaultSection("Data") }
        item {
            VaultRow("Export ledger", onClick = { showExport = true }) {
                Text("CSV · JSON", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                ChevronIcon()
            }
        }
        item {
            VaultRow("Import from JSON", onClick = onImport) {
                Text("Kosh export or custom", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted)
                ChevronIcon()
            }
        }
    }

    if (showPermissions) {
        KoshModalSheet(onDismissRequest = { showPermissions = false }) {
            Column(Modifier.padding(horizontal = 26.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
                Text("Permissions", style = KoshType.binTitle, color = palette.ink)
                Text("Kosh captures spends on this phone and never uses the network.", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
                PermissionLine("SMS access", "Read bank and UPI transaction SMS", smsOk) {
                    smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                }
                PermissionLine("Notification access", "Read transaction alerts from Gmail, Outlook, and other email apps", listenerOk) {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                PermissionLine("Show notifications", "Ask you to tag uncategorized spends", postOk) {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                PermissionLine("Battery unrestricted", "Keeps Android from pausing background capture", batteryOk) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }.onFailure {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    Spacer(Modifier.height(12.dp))
                    Text("Sideloaded on Android 13+?", style = KoshType.name, color = palette.ink)
                    Text(
                        "If SMS or Notification access toggles are greyed out: open App info → ⋮ → Allow restricted settings, then come back and grant access.",
                        style = KoshType.sub,
                        color = palette.muted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    QuietLink("Open App info", color = palette.forest) {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            }
        }
    }

    if (showCategories) {
        KoshModalSheet(onDismissRequest = { showCategories = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text("Categories", style = KoshType.binTitle, color = palette.ink, modifier = Modifier.padding(horizontal = 26.dp))
                Text("$builtIn built-in, $custom custom", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(horizontal = 26.dp, vertical = 6.dp))
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(catalog.all.filter { it.id != Category.INCOME.id }, key = { it.id }) { c ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(categorySwatch(c.color)))
                            Spacer(Modifier.width(12.dp))
                            Text(c.label, style = KoshType.name, color = palette.ink, modifier = Modifier.weight(1f))
                            if (c.custom) {
                                QuietLink("Delete", color = palette.muted) { deleteCategoryId = c.id }
                            } else {
                                Text("Built-in", style = KoshType.sub, color = palette.faint)
                            }
                        }
                        Hairline(Modifier.padding(horizontal = 26.dp), soft = true)
                    }
                }
                QuietLink("+ New category", modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = palette.ink) {
                    showNewCategory = true
                }
            }
        }
    }

    if (showRules) {
        KoshModalSheet(onDismissRequest = { showRules = false }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text("Merchant rules & templates", style = KoshType.section, color = palette.ink, modifier = Modifier.padding(horizontal = 26.dp))
                LazyColumn(Modifier.heightIn(max = 520.dp).padding(top = 8.dp)) {
                    item {
                        Text("RULES", style = KoshType.kicker, color = palette.faint, modifier = Modifier.padding(horizontal = 26.dp, vertical = 8.dp))
                        if (rules.isEmpty()) {
                            Text("Rules appear here when you tag a spend.", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(horizontal = 26.dp))
                        }
                    }
                    items(rules, key = { "rule" + it.id }) { r ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.displayName ?: r.pattern, style = KoshType.name, color = palette.ink, maxLines = 1)
                                Text("${r.pattern} → ${catalog.plainLabel(r.categoryId) ?: r.categoryId} · ×${r.matchCount}", style = KoshType.sub, color = palette.muted)
                            }
                            QuietLink("Delete", color = palette.muted) { onDeleteRule(r.id) }
                        }
                        Hairline(Modifier.padding(horizontal = 26.dp), soft = true)
                    }
                    item {
                        Text("TEMPLATES", style = KoshType.kicker, color = palette.faint, modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp))
                    }
                    items(templates, key = { "tpl" + it.id }) { t ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 8.dp)) {
                            Text("${t.templateKey} · ${t.status} · hits ${t.hitCount}", style = KoshType.name, color = palette.ink)
                            Text(t.skeletonRegex.take(160), style = KoshType.sub, color = palette.muted, maxLines = 2)
                        }
                    }
                }
            }
        }
    }

    if (showExport) {
        KoshModalSheet(onDismissRequest = { showExport = false }) {
            Column(Modifier.padding(horizontal = 26.dp).padding(bottom = 28.dp)) {
                Text("Export ledger", style = KoshType.binTitle, color = palette.ink)
                Text("Saved on this phone through the system file picker.", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
                VaultRow("CSV", onClick = {
                    showExport = false
                    onExport("csv")
                }) { ChevronIcon() }
                VaultRow("JSON", onClick = {
                    showExport = false
                    onExport("json")
                }) { ChevronIcon() }
            }
        }
    }

    if (showNewCategory) {
        NewCategoryDialog(onDismiss = { showNewCategory = false }, onCreate = onCreateCategory, onCreated = { showNewCategory = false })
    }
    deleteCategoryId?.let { id ->
        val name = catalog.plainLabel(id) ?: id
        ConfirmDialog(
            title = "Delete \"$name\"?",
            message = "Transactions and learned rules using this category will be moved to Other.",
            confirmLabel = "Delete",
            onConfirm = { onDeleteCategory(id) },
            onDismiss = { deleteCategoryId = null },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Reset all transactions?",
            message = "All ${transactions.size} transactions will move to the Recycle Bin for 30 days, where you can restore them. After 30 days they are permanently deleted. Learned rules and categories are kept.",
            confirmLabel = "Reset",
            onConfirm = onResetAll,
            onDismiss = { confirmReset = false },
            stacked = true,
        )
    }
    if (showRangeReset) {
        DateRangeResetSheet(
            transactions = transactions,
            onDismiss = { showRangeReset = false },
            onConfirm = { from, to ->
                rangeFrom = from
                rangeTo = to
                confirmRangeReset = true
            },
        )
    }
    val pendingFrom = rangeFrom
    val pendingTo = rangeTo
    if (confirmRangeReset && pendingFrom != null && pendingTo != null) {
        val zone = ZoneId.systemDefault()
        val fromMs = DayBounds.startOfDay(pendingFrom, zone)
        val toMs = DayBounds.endOfDay(pendingTo, zone)
        val matching = transactions.filter { it.timestamp in fromMs..toMs }
        val total = matching.sumOf { it.amountPaise }
        ConfirmDialog(
            title = "Reset this date range?",
            message = "${matching.size} transaction${if (matching.size == 1) "" else "s"} · ${Money.format(total)} from ${rangeDayLabel(pendingFrom)} to ${rangeDayLabel(pendingTo)} will move to the Recycle Bin for 30 days, where you can restore them. After 30 days they are permanently deleted. Learned rules and categories are kept.",
            confirmLabel = "Reset",
            onConfirm = {
                onResetRange(fromMs, toMs)
                confirmRangeReset = false
                showRangeReset = false
            },
            onDismiss = { confirmRangeReset = false },
            stacked = true,
        )
    }
    importPreview?.let { preview ->
        ImportPreviewSheet(
            preview = preview,
            busy = importBusy,
            onImport = onConfirmImport,
            onDismiss = onDismissImportPreview,
        )
    }
    if (showBin) {
        RecycleBinSheet(
            deleted = deleted,
            onRestore = onRestore,
            onRestoreAll = onRestoreAll,
            onDeleteForever = onDeleteForever,
            onEmptyBin = onEmptyBin,
            onDismiss = { showBin = false },
        )
    }
}

@Composable
private fun VaultSection(title: String) {
    val palette = LocalKoshPalette.current
    Text(
        title.uppercase(),
        style = KoshType.kicker,
        color = palette.faint,
        modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 26.dp, bottom = 6.dp),
    )
}

@Composable
private fun VaultRow(
    label: String,
    onClick: (() -> Unit)? = null,
    destructive: Boolean = false,
    trailing: @Composable () -> Unit,
) {
    val palette = LocalKoshPalette.current
    Column(Modifier.padding(horizontal = 26.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.editorialClickable(onClick = onClick) else Modifier)
                .padding(vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = KoshType.name.copy(fontSize = 16.sp),
                color = if (destructive) palette.sienna else palette.ink,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                trailing()
            }
        }
        Hairline(soft = true)
    }
}

@Composable
private fun PermissionLine(title: String, subtitle: String, ok: Boolean, onFix: () -> Unit) {
    val palette = LocalKoshPalette.current
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = KoshType.name, color = palette.ink)
                Text(subtitle, style = KoshType.sub, color = palette.muted)
            }
            if (ok) {
                Text("Granted", style = KoshType.year, color = palette.forest)
            } else {
                QuietLink("Grant", color = palette.forest, onClick = onFix)
            }
        }
        Hairline(soft = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinSheet(
    deleted: List<TransactionEntity>,
    onRestore: (Long) -> Unit,
    onRestoreAll: () -> Unit,
    onDeleteForever: (Long) -> Unit,
    onEmptyBin: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmForever by remember { mutableStateOf<Long?>(null) }
    val now = System.currentTimeMillis()
    val palette = LocalKoshPalette.current
    KoshModalSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 26.dp).padding(bottom = 20.dp)) {
            Text("Recycle Bin", style = KoshType.binTitle, color = palette.ink)
            Text("Kept for 30 days before permanent removal", style = KoshType.sub.copy(fontSize = 13.5.sp), color = palette.muted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text(
                    "Restore all",
                    style = KoshType.name.copy(fontSize = 14.sp),
                    color = if (deleted.isNotEmpty()) palette.ink else palette.faint,
                    modifier = Modifier.clickable(enabled = deleted.isNotEmpty(), onClick = onRestoreAll),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Empty bin",
                    style = KoshType.name.copy(fontSize = 14.sp),
                    color = palette.muted,
                    modifier = Modifier.clickable(enabled = deleted.isNotEmpty()) { confirmEmpty = true },
                )
            }
            Hairline()
            if (deleted.isEmpty()) {
                Text("The bin is empty.", style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(vertical = 20.dp))
            }
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                items(deleted, key = { it.id }) { txn ->
                    val days = txn.deletedAt?.let { RecycleBin.daysLeft(it, now) } ?: 0
                    Column(Modifier.padding(vertical = 14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(txn.merchantDisplay ?: "Unknown", style = KoshType.name.copy(fontSize = 16.sp), color = palette.ink, modifier = Modifier.weight(1f), maxLines = 1)
                            SansAmount(Money.format(txn.amountPaise, withDecimals = true))
                        }
                        val account = listOfNotNull(txn.bankName, txn.accountLast4?.let { "••$it" }).joinToString(" ")
                        Text(
                            Dates.binWhen(txn.timestamp) + if (account.isBlank()) "" else " · $account",
                            style = KoshType.sub,
                            color = palette.muted,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .border(1.dp, palette.expiryBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text("${days}d left", style = KoshType.sub.copy(fontSize = 11.5.sp), color = palette.expiry)
                            }
                            Spacer(Modifier.weight(1f))
                            Text("Restore", style = KoshType.name.copy(fontSize = 13.5.sp), color = palette.forest, modifier = Modifier.clickable { onRestore(txn.id) })
                            Spacer(Modifier.width(14.dp))
                            Text("Delete", style = KoshType.name.copy(fontSize = 13.5.sp), color = palette.muted, modifier = Modifier.clickable { confirmForever = txn.id })
                        }
                    }
                    Hairline(soft = true)
                }
            }
        }
    }
    if (confirmEmpty) {
        ConfirmDialog(
            title = "Empty the bin?",
            message = "All ${deleted.size} transactions in the bin will be permanently deleted. This cannot be undone.",
            confirmLabel = "Delete forever",
            onConfirm = onEmptyBin,
            onDismiss = { confirmEmpty = false },
            stacked = true,
        )
    }
    confirmForever?.let { id ->
        ConfirmDialog(
            title = "Delete forever?",
            message = "This transaction will be permanently deleted. This cannot be undone.",
            confirmLabel = "Delete forever",
            onConfirm = { onDeleteForever(id) },
            onDismiss = { confirmForever = null },
            stacked = true,
        )
    }
}

private val rangeDayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun rangeDayLabel(date: LocalDate): String = date.format(rangeDayFormat)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeResetSheet(
    transactions: List<TransactionEntity>,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val palette = LocalKoshPalette.current
    val pickerState = rememberDateRangePickerState()
    val from = pickerState.selectedStartDateMillis?.let(DayBounds::localDateFromPickerUtc)
    val to = pickerState.selectedEndDateMillis?.let(DayBounds::localDateFromPickerUtc)
    val zone = ZoneId.systemDefault()
    val rangeReady = from != null && to != null && !from.isAfter(to)
    val matching = if (rangeReady) {
        val fromMs = DayBounds.startOfDay(from!!, zone)
        val toMs = DayBounds.endOfDay(to!!, zone)
        transactions.filter { it.timestamp in fromMs..toMs }
    } else {
        emptyList()
    }
    val total = matching.sumOf { it.amountPaise }
    val canReset = rangeReady && matching.isNotEmpty()
    KoshModalSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(horizontal = 26.dp)
                .padding(bottom = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Reset a date range", style = KoshType.binTitle, color = palette.ink)
            Text(
                "Whole days in this phone's time zone, including the From and To dates.",
                style = KoshType.sub,
                color = palette.muted,
                modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
            )
            DateRangePicker(
                state = pickerState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                title = {
                    Text(
                        "Select dates",
                        style = KoshType.kicker,
                        color = palette.faint,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp),
                    )
                },
                headline = {
                    val headline = when {
                        from != null && to != null -> "${rangeDayLabel(from)} – ${rangeDayLabel(to)}"
                        from != null -> "${rangeDayLabel(from)} – …"
                        else -> "From – To"
                    }
                    Text(headline, style = KoshType.section, color = palette.ink, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                },
                showModeToggle = false,
                colors = DatePickerDefaults.colors(
                    containerColor = palette.paper,
                    titleContentColor = palette.ink,
                    headlineContentColor = palette.ink,
                    weekdayContentColor = palette.muted,
                    subheadContentColor = palette.muted,
                    navigationContentColor = palette.ink,
                    yearContentColor = palette.ink,
                    currentYearContentColor = palette.forest,
                    selectedYearContentColor = palette.onFill,
                    selectedYearContainerColor = palette.fill,
                    dayContentColor = palette.ink,
                    disabledDayContentColor = palette.faint,
                    selectedDayContentColor = palette.onFill,
                    selectedDayContainerColor = palette.fill,
                    todayContentColor = palette.forest,
                    todayDateBorderColor = palette.forest,
                    dayInSelectionRangeContentColor = palette.ink,
                    dayInSelectionRangeContainerColor = palette.barTrack,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    from == null || to == null -> "Pick a From date and a To date"
                    from.isAfter(to) -> "From must be on or before To"
                    matching.isEmpty() -> "0 transactions · ${Money.format(0)}"
                    else -> "${matching.size} transaction${if (matching.size == 1) "" else "s"} · ${Money.format(total)}"
                },
                style = KoshType.name.copy(fontSize = 15.sp),
                color = if (canReset) palette.ink else palette.muted,
            )
            Spacer(Modifier.height(16.dp))
            FillButton("Reset", enabled = canReset) {
                if (from != null && to != null) onConfirm(from, to)
            }
            QuietLink("Cancel", modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}

@Composable
private fun ImportPreviewSheet(
    preview: JsonImporter.Classification,
    busy: Boolean,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalKoshPalette.current
    val canImport = preview.parseError == null && preview.newCount > 0 && !busy
    KoshModalSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 26.dp).padding(bottom = 20.dp)) {
            Text("Import from JSON", style = KoshType.binTitle, color = palette.ink)
            Text(
                preview.parseError
                    ?: "${preview.newCount} new · ${preview.duplicateCount} duplicates skipped · ${preview.invalidCount} invalid",
                style = KoshType.name.copy(fontSize = 15.sp),
                color = palette.ink,
                modifier = Modifier.padding(top = 10.dp),
            )
            val span = when {
                preview.spanStart != null && preview.spanEnd != null && preview.spanStart == preview.spanEnd ->
                    Dates.dayLabel(preview.spanStart)
                preview.spanStart != null && preview.spanEnd != null ->
                    "${Dates.dayLabel(preview.spanStart)} – ${Dates.dayLabel(preview.spanEnd)}"
                else -> null
            }
            span?.let {
                Text(it, style = KoshType.sub, color = palette.muted, modifier = Modifier.padding(top = 6.dp))
            }
            Text(
                "Duplicates are skipped by export id, UTR, or the same amount, direction, merchant, and time within a minute.",
                style = KoshType.sub,
                color = palette.muted,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            FillButton(if (busy) "Importing…" else "Import", enabled = canImport, onClick = onImport)
            QuietLink("Cancel", modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}
