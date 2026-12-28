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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.sumitujjwal.kosh.domain.bin.BackfillDays
import com.sumitujjwal.kosh.domain.bin.RecycleBin
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sumitujjwal.kosh.data.db.MerchantRuleEntity
import com.sumitujjwal.kosh.data.db.ParserTemplateEntity
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.quiet.QuietHoursConfig

fun hasSmsPermission(c: Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(c, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

fun hasNotificationAccess(c: Context) = NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

fun hasPostNotifications(c: Context) =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

fun isBatteryUnrestricted(c: Context) =
    c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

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
    onRestore: (Long) -> Unit,
    onRestoreAll: () -> Unit,
    onDeleteForever: (Long) -> Unit,
    onEmptyBin: () -> Unit,
    padding: PaddingValues,
) {
    var showBin by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var deleteCategoryId by remember { mutableStateOf<String?>(null) }
    var showNewCategory by remember { mutableStateOf(false) }
    val context = LocalContext.current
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

    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Vault & Rules", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item {
            Text(
                if (encrypted) "🔒 Database encrypted with SQLCipher AES-256 (key in Android Keystore)"
                else "⚠️ Encryption unavailable on this runtime",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Kosh has no internet permission. Nothing ever leaves this phone.", style = MaterialTheme.typography.bodySmall)
        }

        item { Text("Permissions", style = MaterialTheme.typography.titleMedium) }
        item {
            StatusCard("SMS access", "Read bank & UPI transaction SMS", smsOk) {
                smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
            }
        }
        item {
            StatusCard("Notification access", "Read transaction alerts from Gmail, Outlook & Samsung Email", listenerOk) {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        item {
            StatusCard("Show notifications", "Ask you to tag uncategorized spends", postOk) {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        item {
            StatusCard("Battery unrestricted", "Stops Samsung from pausing background capture", batteryOk) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Sideloaded on Android 13+?", fontWeight = FontWeight.SemiBold)
                        Text(
                            "If SMS or Notification access toggles are greyed out: open App info → ⋮ (top right) → Allow restricted settings, then come back and grant access.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }) { Text("Open App info") }
                    }
                }
            }
        }

        item { Text("History", style = MaterialTheme.typography.titleMedium) }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SMS history backfill", fontWeight = FontWeight.SemiBold)
                    Text("Scans your SMS inbox for the last $backfillDays days. Safe to run again — duplicates are merged.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BackfillDays.presets.forEach { d ->
                            FilterChip(selected = backfillDays == d, onClick = { onBackfillDaysChange(d) }, label = { Text("$d") })
                        }
                    }
                    Slider(
                        value = backfillDays.toFloat(),
                        onValueChange = { onBackfillDaysChange(it.roundToInt()) },
                        valueRange = BackfillDays.MIN.toFloat()..BackfillDays.MAX.toFloat(),
                        steps = BackfillDays.MAX - BackfillDays.MIN - 1,
                    )
                    Text("$backfillDays days (7–90)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (backfillRunning) LinearProgressIndicator(progress = { backfillProgress }, modifier = Modifier.fillMaxWidth())
                    backfillStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                    Button(onClick = onRunBackfill, enabled = !backfillRunning && smsOk) {
                        Text(if (backfillRunning) "Scanning…" else "Backfill last $backfillDays days")
                    }
                }
            }
        }

        item { Text("Quiet Hours", style = MaterialTheme.typography.titleMedium) }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Quiet hours ${fmtMin(quiet.startMinute)}–${fmtMin(quiet.endMinute)}", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Transactions are still captured and saved overnight; only review notifications wait for one morning summary.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = quiet.enabled, onCheckedChange = { onQuietChange(quiet.copy(enabled = it)) })
                    }
                }
            }
        }

        item { Text("Export", style = MaterialTheme.typography.titleMedium) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onExport("csv") }, enabled = transactions.isNotEmpty()) { Text("Export CSV") }
                OutlinedButton(onClick = { onExport("json") }, enabled = transactions.isNotEmpty()) { Text("Export JSON") }
            }
        }

        item { Text("Categories", style = MaterialTheme.typography.titleMedium) }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    catalog.all.filter { it.id != Category.INCOME.id }.forEach { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(c.color)))
                            Spacer(Modifier.width(10.dp))
                            Text("${c.emoji} ${c.label}", modifier = Modifier.weight(1f))
                            if (c.custom) {
                                TextButton(onClick = { deleteCategoryId = c.id }) { Text("Delete") }
                            } else {
                                Text("Built-in", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    OutlinedButton(onClick = { showNewCategory = true }) { Text("+ Add category") }
                }
            }
        }

        item { Text("Recycle Bin", style = MaterialTheme.typography.titleMedium) }
        item {
            Card(
                Modifier.fillMaxWidth().clickable { showBin = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Recycle Bin (${deleted.size})", fontWeight = FontWeight.SemiBold)
                        Text("Deleted transactions are kept for 30 days, then permanently removed.", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Open ›", color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        item {
            OutlinedButton(onClick = { confirmReset = true }, enabled = transactions.isNotEmpty()) {
                Text("Reset all transactions", color = MaterialTheme.colorScheme.error)
            }
        }

        item { Text("Learned merchant rules (${rules.size})", style = MaterialTheme.typography.titleMedium) }
        if (rules.isEmpty()) item { Text("Rules appear here when you tag a spend.", style = MaterialTheme.typography.bodySmall) }
        items(rules, key = { "rule" + it.id }) { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.displayName ?: r.pattern, maxLines = 1)
                    Text("${r.pattern} → ${catalog.plainLabel(r.categoryId) ?: r.categoryId} · ×${r.matchCount}", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { onDeleteRule(r.id) }) { Text("Delete") }
            }
        }

        item { Text("Parser templates (${templates.size})", style = MaterialTheme.typography.titleMedium) }
        items(templates, key = { "tpl" + it.id }) { t ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${t.templateKey} · ${t.status} · hits ${t.hitCount}", fontWeight = FontWeight.Medium)
                Text(t.skeletonRegex.take(160), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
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

private fun fmtMin(m: Int) = "%02d:%02d".format(m / 60, m % 60)

@Composable
private fun StatusCard(title: String, subtitle: String, ok: Boolean, onFix: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            if (ok) Text("Granted", color = MaterialTheme.colorScheme.secondary) else Button(onClick = onFix) { Text("Grant") }
        }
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
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Recycle Bin (${deleted.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Items are permanently deleted 30 days after they were moved here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (deleted.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRestoreAll) { Text("Restore all") }
                    OutlinedButton(onClick = { confirmEmpty = true }) { Text("Empty bin", color = MaterialTheme.colorScheme.error) }
                }
            } else {
                Text("The bin is empty.")
            }
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(deleted, key = { it.id }) { txn ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(txn.merchantDisplay ?: "Unknown", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
                                Text((if (txn.direction == "CREDIT") "+" else "−") + Money.format(txn.amountPaise))
                            }
                            Text(
                                Dates.fullLabel(txn.timestamp) + " · " + (txn.deletedAt?.let { RecycleBin.expiryLabel(it, now) } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onRestore(txn.id) }) { Text("Restore") }
                                TextButton(onClick = { confirmForever = txn.id }) { Text("Delete forever", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmEmpty) {
        ConfirmDialog(
            title = "Empty the bin?",
            message = "All ${deleted.size} transactions in the bin will be permanently deleted. This cannot be undone.",
            confirmLabel = "Delete forever",
            onConfirm = onEmptyBin,
            onDismiss = { confirmEmpty = false },
        )
    }
    confirmForever?.let { id ->
        ConfirmDialog(
            title = "Delete forever?",
            message = "This transaction will be permanently deleted. This cannot be undone.",
            confirmLabel = "Delete forever",
            onConfirm = { onDeleteForever(id) },
            onDismiss = { confirmForever = null },
        )
    }
}
