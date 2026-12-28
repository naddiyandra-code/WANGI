package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ExportUtils
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.WangiStrings
import com.example.ui.BiometricStatus
import com.example.ui.checkBiometricStatus
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusTag
import com.example.ui.components.WangiCard
import com.example.ui.components.wangiFieldColors
import com.example.ui.findFragmentActivity
import com.example.ui.showBiometricPrompt
import com.example.ui.theme.WangiTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    data: FinanceData,
    userEmail: String,
    from: String,
    to: String,
    biometricEnabled: Boolean,
    autoLogoutMinutes: Int,
    s: WangiStrings,
    onBack: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoLogoutMinutes: (Int) -> Unit,
    onBackupExported: () -> Unit,
    onRestoreSnapshot: (FinanceData) -> Unit,
    onDeletePeriodHistory: () -> Unit,
    onDeleteBeforePeriod: () -> Unit,
    onDeletePeriodAdjustments: () -> Unit,
    onClearAllAdjustments: () -> Unit,
    onDeleteAllData: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onSignOut: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val colors = WangiTheme.colors

    var confirmAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    var showJsonExportDialog by remember { mutableStateOf(false) }
    var showJsonImportDialog by remember { mutableStateOf(false) }
    var jsonImportText by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<FinanceData?>(null) }

    // SAF launchers (zero-permission)
    val saveJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(ExportUtils.exportJson(data).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onBackupExported()
                onShowMessage(s.t("Backup JSON berhasil disimpan!", "JSON backup saved!"))
            }.onFailure {
                onShowMessage(s.t("Waduh, gagal nyimpan file JSON.", "Couldn't save JSON file."))
            }
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.onSuccess { raw ->
                val parsed = raw?.let { ExportUtils.parseBackupJson(it) }
                if (parsed != null) pendingRestore = parsed
                else onShowMessage(s.t("File JSON backup-nya gak valid nih.", "That backup JSON doesn't look valid."))
            }.onFailure {
                onShowMessage(s.t("Waduh, gagal baca file JSON.", "Couldn't read that JSON file."))
            }
        }
    }

    val saveXlsxAllLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(ExportUtils.exportAllXlsx(data, s)) }
            }.onSuccess {
                onShowMessage(s.t("File Excel berhasil di-export!", "Excel workbook exported!"))
            }.onFailure {
                onShowMessage(s.t("Gagal export Excel nih.", "Failed to export Excel."))
            }
        }
    }

    val saveStatementLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            if (data.accounts.isEmpty()) {
                onShowMessage(s.t("Tambah minimal 1 dompet dulu yuk.", "Add at least 1 wallet first."))
            } else {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(ExportUtils.exportStatementXlsx(data, from, to, s)) }
                }.onSuccess {
                    onShowMessage(s.t("Rekening koran berhasil di-export!", "Account statement exported!"))
                }.onFailure {
                    onShowMessage(s.t("Gagal export rekening koran nih.", "Failed to export statement."))
                }
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(ExportUtils.exportCsv(data, s).toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                onShowMessage(s.t("File CSV berhasil di-export!", "CSV exported!"))
            }.onFailure {
                onShowMessage(s.t("Gagal export CSV nih.", "Failed to export CSV."))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("settings_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "settings_header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.t("Kembali", "Back"), tint = colors.text)
                }
                Text(s.t("Pengaturan", "Settings"), style = MaterialTheme.typography.headlineSmall, color = colors.text)
            }
        }

        // Cloud Sync Status Card
        item(key = "cloud_sync") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = colors.income)
                    Text(s.t("Auto-sync aman", "Auto-sync active"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                }
                StatusTag(
                    text = s.t("Otomatis ke-sync ke cloud", "Auto-synced to cloud"),
                    color = colors.income,
                    containerColor = colors.incomeContainer,
                )
                KeyValueRow(s.t("Akun Google", "Google Account"), userEmail.ifBlank { s.t("Nyambung", "Connected") })
                if (data.settings.bk.isNotBlank()) {
                    KeyValueRow(s.t("Backup JSON terakhir", "Last JSON backup"), FinanceCalculator.formatDateShort(data.settings.bk, s.lang))
                }
            }
        }

        // Security / Biometric Lock Card
        item(key = "biometric_security") {
            WangiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = colors.accent)
                        Column {
                            Text(
                                text = s.t("Kunci Biometrik", "Biometric Lock"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text,
                            )
                            Text(
                                text = s.t(
                                    "Tetap login Google, buka app pakai sidik jari, wajah, atau PIN HP.",
                                    "Stay signed in and unlock with fingerprint, face, or device PIN.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                    }
                    Switch(
                        checked = biometricEnabled,
                        onCheckedChange = { wantEnable ->
                            val activity = context.findFragmentActivity()
                            if (activity == null) {
                                onShowMessage(s.t("Belum bisa aktifkan biometrik sekarang.", "Couldn't open biometric prompt."))
                                return@Switch
                            }
                            when (checkBiometricStatus(activity)) {
                                BiometricStatus.AVAILABLE -> {
                                    showBiometricPrompt(
                                        activity = activity,
                                        title = if (wantEnable) {
                                            s.t("Aktifkan Kunci Biometrik", "Enable Biometric Lock")
                                        } else {
                                            s.t("Matikan Kunci Biometrik", "Disable Biometric Lock")
                                        },
                                        subtitle = s.t(
                                            "Konfirmasi dulu pakai sidik jari, wajah, atau kunci layar HP",
                                            "Confirm with fingerprint, face unlock, or screen lock",
                                        ),
                                        cancelText = s.t("Batal", "Cancel"),
                                        onSuccess = {
                                            onSetBiometricEnabled(wantEnable)
                                            onShowMessage(
                                                if (wantEnable) {
                                                    s.t("Kunci biometrik aktif! Sesi Google tetap tersimpan.", "Biometric lock enabled!")
                                                } else {
                                                    s.t("Kunci biometrik dimatikan.", "Biometric lock turned off.")
                                                },
                                            )
                                        },
                                        onError = { msg -> onShowMessage(msg) },
                                    )
                                }
                                BiometricStatus.NONE_ENROLLED -> {
                                    onShowMessage(
                                        s.t(
                                            "Daftarkan sidik jari, wajah, atau PIN layar dulu di Pengaturan HP ya.",
                                            "Set up fingerprint, face unlock, or screen lock in phone Settings first.",
                                        ),
                                    )
                                }
                                BiometricStatus.UNAVAILABLE -> {
                                    onShowMessage(
                                        s.t(
                                            "HP ini belum mendukung buka kunci biometrik.",
                                            "Biometric unlock isn't available on this device.",
                                        ),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("biometric_lock_switch"),
                    )
                }

                HorizontalDivider(color = colors.border)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = colors.accent)
                    Column {
                        Text(
                            text = s.t("Auto Logout", "Auto Logout"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        val desc = when (autoLogoutMinutes) {
                            0 -> s.t(
                                "Dimatikan — akun tetap login sampai kamu logout manual.",
                                "Off — stay signed in until you sign out manually.",
                            )
                            30 -> s.t(
                                "Otomatis logout kalau tidak dibuka selama 30 menit.",
                                "Auto sign out after 30 minutes away.",
                            )
                            60 -> s.t(
                                "Otomatis logout kalau tidak dibuka selama 1 jam.",
                                "Auto sign out after 1 hour away.",
                            )
                            1440 -> s.t(
                                "Otomatis logout kalau tidak dibuka selama 24 jam.",
                                "Auto sign out after 24 hours away.",
                            )
                            else -> s.t(
                                "Otomatis logout kalau tidak dibuka selama 2 jam.",
                                "Auto sign out after 2 hours away.",
                            )
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }

                val logoutOptions = listOf(
                    30 to s.t("30 mnt", "30m"),
                    60 to s.t("1 jam", "1h"),
                    120 to s.t("2 jam", "2h"),
                    1440 to s.t("24 jam", "24h"),
                    0 to s.t("Mati", "Off"),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    logoutOptions.forEach { (minutes, label) ->
                        FilterChip(
                            selected = autoLogoutMinutes == minutes,
                            onClick = {
                                onSetAutoLogoutMinutes(minutes)
                                val msg = if (minutes == 0) {
                                    s.t("Auto logout dimatikan.", "Auto logout turned off.")
                                } else {
                                    s.t("Auto logout diatur ke $label.", "Auto logout set to $label.")
                                }
                                onShowMessage(msg)
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("auto_logout_chip_$minutes"),
                        )
                    }
                }
            }
        }

        // JSON Backup & Restore
        item(key = "backup_restore") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, tint = colors.accent)
                    Text(s.t("Backup & Restore (JSON)", "Backup & Restore (JSON)"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                }
                Text(
                    text = s.t("Cocok sama file backup WangI versi web.", "Compatible with WangI web JSON backup files."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { saveJsonLauncher.launch("wangi-backup-${FinanceCalculator.todayStr()}.json") },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_json_button"),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.t("Backup", "Backup"))
                    }
                    OutlinedButton(
                        onClick = { openJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_json_button"),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.t("Restore", "Restore"))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showJsonExportDialog = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.t("Intip JSON", "View JSON"))
                    }
                    TextButton(onClick = { jsonImportText = ""; showJsonImportDialog = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(s.t("Tempel JSON", "Paste JSON"))
                    }
                }
            }
        }

        // Export Reports
        item(key = "exports") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.accent)
                    Text(s.t("Export laporan", "Export reports"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                }
                OutlinedButton(
                    onClick = { saveXlsxAllLauncher.launch("wangi-laporan-${FinanceCalculator.todayStr()}.xlsx") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Export semua data (Excel .xlsx)", "Export all data (Excel .xlsx)")) }
                OutlinedButton(
                    onClick = { saveStatementLauncher.launch("wangi-rekening-koran-$from.xlsx") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Rekening koran periode ini (.xlsx)", "Period account statement (.xlsx)")) }
                OutlinedButton(
                    onClick = { saveCsvLauncher.launch("wangi-transaksi-${FinanceCalculator.todayStr()}.csv") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Export transaksi (CSV)", "Export transactions (CSV)")) }
            }
        }

        // Data Cleanup (4 actions)
        item(key = "cleanup") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = colors.warning)
                    Text(s.t("Bersihin data", "Data cleanup"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                }
                TextButton(
                    onClick = {
                        confirmAction = Triple(
                            s.t("Hapus riwayat periode ini?", "Delete period history?"),
                            s.t("Bakal hapus transaksi & transfer dari $from s/d $to.", "Deletes transactions and transfers from $from to $to."),
                            onDeletePeriodHistory,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Hapus riwayat transaksi periode ini", "Delete this period's history"), color = colors.warning) }
                TextButton(
                    onClick = {
                        confirmAction = Triple(
                            s.t("Bersihin data sebelum periode ini?", "Clear data before this period?"),
                            s.t("Riwayat lama sebelum $from bakal dihapus & dirangkum jadi saldo awal.", "Older entries before $from are rolled into opening balances."),
                            onDeleteBeforePeriod,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Bersihin data sebelum periode ini", "Clear data before this period"), color = colors.warning) }
                TextButton(
                    onClick = {
                        confirmAction = Triple(
                            s.t("Hapus koreksi saldo periode ini?", "Delete period adjustments?"),
                            s.t("Hapus catatan koreksi saldo antara $from s/d $to.", "Deletes balance adjustments from $from to $to."),
                            onDeletePeriodAdjustments,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Hapus koreksi saldo periode ini", "Delete this period's adjustments"), color = colors.warning) }
                TextButton(
                    onClick = {
                        confirmAction = Triple(
                            s.t("Reset semua koreksi & saldo awal?", "Reset all adjustments & opening?"),
                            s.t("Semua koreksi & saldo awal tiap dompet bakal balik ke Rp0.", "Resets all adjustments and opening balances to Rp0."),
                            onClearAllAdjustments,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(s.t("Reset semua koreksi & saldo awal", "Reset all adjustments & opening"), color = colors.expense) }
                HorizontalDivider(color = colors.border)
                OutlinedButton(
                    onClick = {
                        confirmAction = Triple(
                            s.t("Beneran hapus SEMUA data?", "Delete ALL data?"),
                            s.t("Ini permanen ya! Pastiin kamu udah backup JSON dulu.", "This action is permanent! Export a JSON backup first."),
                            onDeleteAllData,
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.expense),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.t("Hapus semua data aku", "Delete all my data"))
                }
            }
        }

        // Security, Legal & Sign Out
        item(key = "legal_account") {
            WangiCard {
                Text(s.t("Privasi & app", "Privacy & app"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                OutlinedButton(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.t("Kebijakan Privasi", "Privacy Policy"))
                }
                OutlinedButton(onClick = onOpenTerms, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.t("Ketentuan Layanan", "Terms of Service"))
                }
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.expense),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.t("Logout akun Google", "Sign out"))
                }
            }
        }
    }

    confirmAction?.let { (title, message, action) ->
        ConfirmDialog(
            title = title,
            message = message,
            confirmText = s.t("Ya, gas", "Confirm"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = action,
            onDismiss = { confirmAction = null },
        )
    }

    pendingRestore?.let { incoming ->
        ConfirmDialog(
            title = s.t("Restore backup ini?", "Restore this backup?"),
            message = s.t(
                "Data sekarang bakal diganti sama ${incoming.transactions.size} transaksi, ${incoming.liabilities.size} tagihan/cicilan, dan ${incoming.accounts.size} dompet.",
                "Current data will be replaced with ${incoming.transactions.size} transactions, ${incoming.liabilities.size} bills/debts, and ${incoming.accounts.size} wallets.",
            ),
            confirmText = s.t("Restore", "Restore"),
            cancelText = s.t("Gajadi", "Cancel"),
            isDestructive = true,
            onConfirm = { onRestoreSnapshot(incoming) },
            onDismiss = { pendingRestore = null },
        )
    }

    if (showJsonExportDialog) {
        val text = remember(data) { ExportUtils.exportJson(data) }
        AlertDialog(
            onDismissRequest = { showJsonExportDialog = false },
            containerColor = colors.card,
            title = { Text(s.t("Data JSON", "JSON Data"), color = colors.text) },
            text = {
                OutlinedTextField(
                    value = text.take(4000),
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 12,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { showJsonExportDialog = false }) { Text(s.t("Tutup", "Close"), color = colors.accent) }
            },
        )
    }

    if (showJsonImportDialog) {
        AlertDialog(
            onDismissRequest = { showJsonImportDialog = false },
            containerColor = colors.card,
            title = { Text(s.t("Tempel JSON backup", "Paste backup JSON"), color = colors.text) },
            text = {
                OutlinedTextField(
                    value = jsonImportText,
                    onValueChange = { jsonImportText = it },
                    placeholder = { Text("{\"tx\":[],\"ob\":[]...}") },
                    maxLines = 10,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = ExportUtils.parseBackupJson(jsonImportText)
                    if (parsed != null) {
                        showJsonImportDialog = false
                        pendingRestore = parsed
                    } else {
                        onShowMessage(s.t("Format JSON-nya gak valid nih.", "Invalid JSON format."))
                    }
                }) { Text(s.t("Restore", "Restore"), color = colors.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showJsonImportDialog = false }) { Text(s.t("Gajadi", "Cancel"), color = colors.muted) }
            },
        )
    }
}

@Composable
fun LegalDocScreen(
    isPrivacy: Boolean,
    s: WangiStrings,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = WangiTheme.colors
    val title = if (isPrivacy) s.t("Kebijakan Privasi", "Privacy Policy") else s.t("Ketentuan Layanan", "Terms of Service")
    val sections = if (isPrivacy) {
        listOf(
            s.t("Ringkasan", "Overview") to s.t(
                "WangI adalah aplikasi pengelola keuangan pribadi. Semua data kamu (dompet, transaksi, tagihan/cicilan, tabungan, piutang, dan pengaturan) disimpan aman di akun Google kamu lewat Firebase Cloud Firestore.",
                "WangI is a personal finance app. Your financial records are safely stored under your authenticated Google account using Firebase Cloud Firestore.",
            ),
            s.t("Data yang Kami Pakai", "Data We Use") to s.t(
                "Pas kamu login pakai Google, kami cuma pakai identitas akun (UID dan email) biar data pribadimu kepisah dan ke-sync rapi. Gak ada pengguna lain yang bisa ngintip data kamu.",
                "When you sign in with Google, only your user ID and email are used to isolate and sync your personal data. No other user can access your records.",
            ),
            s.t("Kontrol & Hapus Data", "Control & Deletion") to s.t(
                "Kendali penuh ada di kamu: export backup JSON, laporan Excel/CSV, atau hapus permanen semua data kapan aja lewat menu Pengaturan.",
                "You stay in full control: export JSON backups, Excel/CSV reports, or permanently delete all your data anytime from Settings.",
            ),
            s.t("Kontak", "Contact") to s.t(
                "Kalau ada pertanyaan soal privasi, langsung chat/email kami di dompetkuwangi@gmail.com.",
                "For privacy inquiries, reach out to us at dompetkuwangi@gmail.com.",
            ),
        )
    } else {
        listOf(
            s.t("Tentang Layanan", "About the Service") to s.t(
                "WangI bantu kamu nyatet dan mantau arus kas pribadi, tagihan, cicilan, utang, tabungan, sampai piutang sebagai alat bantu pencatatan harian.",
                "WangI helps track personal cash flow, bills, installments, debt, savings, and receivables as a personal bookkeeping tool.",
            ),
            s.t("Tanggung Jawab Pengguna", "User Responsibility") to s.t(
                "Semua angka dan simulasi (termasuk kalkulator cicilan & strategi pelunasan utang) sifatnya informatif ya. Pastikan tetap cek ulang ke pihak keuangan terkait sebelum ambil keputusan besar.",
                "All calculations, including loan and debt payoff simulations, are informational. Verify major financial decisions with the relevant institutions.",
            ),
            s.t("Backup Rutin", "Backups") to s.t(
                "Walaupun data udah otomatis ke-sync ke cloud, tetap disaranin sesekali export backup JSON lewat menu Pengaturan buat jaga-jaga.",
                "Even though data syncs to the cloud automatically, we recommend exporting a JSON backup from Settings every now and then.",
            ),
            s.t("Kontak", "Contact") to s.t(
                "Ada pertanyaan soal ketentuan layanan? Kirim aja ke dompetkuwangi@gmail.com.",
                "Questions about these terms can be sent to dompetkuwangi@gmail.com.",
            ),
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.t("Kembali", "Back"), tint = colors.text)
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.text)
            }
        }
        items(sections.size) { idx ->
            val (heading, body) = sections[idx]
            WangiCard {
                Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.text)
                Spacer(Modifier.height(2.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
        }
    }
}
