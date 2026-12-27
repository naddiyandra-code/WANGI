package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AccountItem
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.TransferItem
import com.example.data.WangiStrings
import com.example.ui.components.AmountInputDialog
import com.example.ui.components.BadgeChip
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.ExpandableWangiCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.RupiahTextField
import com.example.ui.components.StatusTag
import com.example.ui.components.TimePickerField
import com.example.ui.components.WangiCard
import com.example.ui.components.WangiDropdown
import com.example.ui.components.wangiFieldColors
import com.example.ui.theme.WangiTheme

@Composable
fun WalletsScreen(
    data: FinanceData,
    from: String,
    to: String,
    hideBalance: Boolean,
    s: WangiStrings,
    onSaveAccount: (String?, String, Long) -> Unit,
    onDeleteAccount: (AccountItem) -> Unit,
    onAdjustAccount: (String, String, String, Long) -> Unit,
    onDeleteAdjustment: (String) -> Unit,
    onClearLegacyAdj: (String) -> Unit,
    onMarkChecked: (String) -> Unit,
    onSaveTransfer: (String?, String, String, String, String, Long, Long) -> Unit,
    onDeleteTransfer: (TransferItem) -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    val colors = WangiTheme.colors
    val fmt: (Long) -> String = { FinanceCalculator.formatRupiah(it, hideBalance) }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    LaunchedEffect(isScrolling) { onScrollChanged(isScrolling) }

    val totalBalance = remember(data) { data.accounts.sumOf { FinanceCalculator.accountBalance(data, it.id) } }
    val totalSavings = remember(data) { data.savings.sumOf { FinanceCalculator.savingsSaved(data, it) } }

    // Account form state
    var editingAccId by remember { mutableStateOf<String?>(null) }
    var accName by remember { mutableStateOf("") }
    var accOpening by remember { mutableStateOf("") }

    // Transfer form state
    var editingTrId by remember { mutableStateOf<String?>(null) }
    var trFrom by remember(data.accounts) { mutableStateOf(data.accounts.firstOrNull()?.id.orEmpty()) }
    var trTo by remember(data.accounts) { mutableStateOf(data.accounts.getOrNull(1)?.id.orEmpty()) }
    var trAmount by remember { mutableStateOf("") }
    var trFee by remember { mutableStateOf("") }
    var trDate by remember { mutableStateOf(FinanceCalculator.todayStr()) }
    var trTime by remember { mutableStateOf(FinanceCalculator.nowTimeStr()) }

    // Balance check state
    var checkAccId by remember(data.accounts) { mutableStateOf(data.accounts.firstOrNull()?.id.orEmpty()) }
    var checkActual by remember { mutableStateOf("") }

    // Dialog states
    var adjustingAcc by remember { mutableStateOf<AccountItem?>(null) }
    var deletingAcc by remember { mutableStateOf<AccountItem?>(null) }
    var deletingTr by remember { mutableStateOf<TransferItem?>(null) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().testTag("wallets_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Summary card
        item(key = "wallets_summary") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = colors.accent)
                    Text(s.t("Total duit di semua dompet", "Total across all wallets"), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
                Text(fmt(totalBalance), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.text)
                KeyValueRow(s.t("Saldo bebas dipakai", "Ready to spend"), fmt(totalBalance))
                KeyValueRow(s.t("Diparkir di tabungan", "In savings goals"), fmt(totalSavings), valueColor = colors.income)
            }
        }

        // Add / Edit Account form
        item(key = "account_form") {
            ExpandableWangiCard(
                title = if (editingAccId != null) s.t("Edit dompet", "Edit wallet") else s.t("Tambah dompet baru", "Add new wallet"),
                subtitle = s.t("Rekening bank, e-wallet, atau uang cash", "Bank, e-wallet, or cash"),
                initiallyExpanded = data.accounts.isEmpty() || editingAccId != null,
            ) {
                OutlinedTextField(
                    value = accName,
                    onValueChange = { accName = it },
                    label = { Text(s.t("Nama dompet (contoh: BCA, GoPay, Cash)", "Wallet name (e.g. BCA, Cash)")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input"),
                )
                RupiahTextField(
                    value = accOpening,
                    onValueChange = { accOpening = it },
                    label = s.t("Saldo awal", "Starting balance"),
                    allowNegative = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (accName.isNotBlank()) {
                                onSaveAccount(editingAccId, accName.trim(), FinanceCalculator.parseRupiah(accOpening))
                                editingAccId = null
                                accName = ""
                                accOpening = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.weight(1f).testTag("save_account_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingAccId != null) s.t("Simpan update", "Save update") else s.t("Gas tambah", "Add wallet"))
                    }
                    if (editingAccId != null) {
                        OutlinedButton(onClick = { editingAccId = null; accName = ""; accOpening = "" }) {
                            Text(s.t("Batal", "Cancel"))
                        }
                    }
                }
            }
        }

        // Account Ledger Cards
        items(data.accounts, key = { "acc_${it.id}" }) { acc ->
            val flow = remember(data, acc.id, from, to) { FinanceCalculator.accountFlow(data, acc.id, from, to) }
            val bal = remember(data, acc.id) { FinanceCalculator.accountBalance(data, acc.id) }
            val savedInAcc = remember(data, acc.id) {
                data.savings.filter { it.ac == acc.id }.sumOf { FinanceCalculator.savingsSaved(data, it) }
            }
            val adjs = remember(data.adjustments, acc.id) {
                data.adjustmentsFor(acc.id).sortedByDescending { it.d }
            }
            WangiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.text)
                        Text(fmt(bal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (bal < 0) colors.expense else colors.accent)
                    }
                    Row {
                        IconButton(onClick = { adjustingAcc = acc }) {
                            Icon(Icons.Rounded.Tune, contentDescription = s.t("Sesuaikan saldo", "Adjust balance"), tint = colors.accent)
                        }
                        IconButton(onClick = {
                            editingAccId = acc.id
                            accName = acc.name
                            accOpening = if (acc.s0 < 0) "-" + FinanceCalculator.formatInputThousands(acc.s0.toString()) else FinanceCalculator.formatInputThousands(acc.s0.toString())
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah akun", "Edit account"), tint = colors.muted)
                        }
                        IconButton(onClick = { deletingAcc = acc }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus akun", "Delete account"), tint = colors.expense)
                        }
                    }
                }
                HorizontalDivider(color = colors.border)
                KeyValueRow(s.t("Saldo awal periode", "Opening balance"), fmt(flow.aw))
                KeyValueRow(s.t("Uang masuk", "Money in"), fmt(flow.mi), valueColor = colors.income)
                KeyValueRow(s.t("Uang keluar", "Money out"), fmt(flow.ko), valueColor = colors.expense)
                if (flow.pd != 0L) KeyValueRow(s.t("Pindah saldo", "Transfers"), fmt(flow.pd))
                if (flow.ad != 0L) KeyValueRow(s.t("Penyesuaian", "Adjustments"), fmt(flow.ad))
                if (flow.sd != 0L) KeyValueRow(s.t("Mutasi setelah periode", "After period"), fmt(flow.sd))
                if (savedInAcc > 0L) KeyValueRow(s.t("Di tabungan", "In savings"), fmt(savedInAcc), valueColor = colors.income)

                if (adjs.isNotEmpty() || acc.adj != 0L) {
                    ExpandableWangiCard(
                        title = s.t("Riwayat penyesuaian (${adjs.size})", "Adjustment history (${adjs.size})"),
                    ) {
                        if (acc.adj != 0L) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(s.t("Penyesuaian lama: ${fmt(acc.adj)}", "Legacy adj: ${fmt(acc.adj)}"), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                                TextButton(onClick = { onClearLegacyAdj(acc.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(s.t("Hapus", "Delete"), color = colors.expense)
                                }
                            }
                        }
                        adjs.forEach { adj ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(FinanceCalculator.formatDateShort(adj.d, s.lang), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                                    Text(fmt(adj.a), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = if (adj.a >= 0) colors.income else colors.expense)
                                }
                                IconButton(onClick = { onDeleteAdjustment(adj.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.muted)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Transfer card
        if (data.accounts.size >= 2) {
            item(key = "transfer_card") {
                val accOptions = data.accounts.map { it.id to it.name }
                WangiCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = colors.accent)
                        Text(
                            text = if (editingTrId != null) s.t("Edit transfer", "Edit transfer") else s.t("Transfer antar dompet", "Move money between wallets"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WangiDropdown(s.t("Dari", "From"), accOptions, trFrom, { trFrom = it }, Modifier.weight(1f))
                        WangiDropdown(s.t("Ke", "To"), accOptions, trTo, { trTo = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RupiahTextField(trAmount, { trAmount = it }, s.t("Jumlah", "Amount"), Modifier.weight(1f))
                        RupiahTextField(trFee, { trFee = it }, s.t("Biaya admin", "Admin fee"), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DatePickerField(s.t("Tanggal", "Date"), trDate, { trDate = it }, Modifier.weight(1f))
                        TimePickerField(s.t("Jam", "Time"), trTime, { trTime = it }, Modifier.weight(0.75f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val amt = FinanceCalculator.parseRupiah(trAmount)
                                val fee = FinanceCalculator.parseRupiah(trFee)
                                if (trFrom.isNotBlank() && trTo.isNotBlank() && trFrom != trTo && amt > 0L) {
                                    onSaveTransfer(editingTrId, trDate, trTime, trFrom, trTo, amt, fee.coerceAtLeast(0L))
                                    editingTrId = null
                                    trAmount = ""
                                    trFee = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                            modifier = Modifier.weight(1f).testTag("save_transfer_button"),
                        ) {
                            Text(if (editingTrId != null) s.t("Simpan", "Save") else s.t("Catat transfer", "Save transfer"))
                        }
                        if (editingTrId != null) {
                            OutlinedButton(onClick = { editingTrId = null; trAmount = ""; trFee = "" }) {
                                Text(s.t("Batal", "Cancel"))
                            }
                        }
                    }

                    if (data.transfers.isNotEmpty()) {
                        ExpandableWangiCard(
                            title = s.t("Riwayat pindah saldo (${data.transfers.size})", "Transfer history (${data.transfers.size})"),
                        ) {
                            data.transfers.sortedWith(compareByDescending<TransferItem> { it.d }.thenByDescending { it.h }).forEach { tr ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${data.accountName(tr.from)} → ${data.accountName(tr.to)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.text)
                                        Text(
                                            text = "${FinanceCalculator.formatDateShort(tr.d, s.lang)} · ${fmt(tr.a)}${if (tr.fee > 0) " (+${fmt(tr.fee)})" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted,
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingTrId = tr.id
                                            trFrom = tr.from
                                            trTo = tr.to
                                            trAmount = FinanceCalculator.formatInputThousands(tr.a.toString())
                                            trFee = if (tr.fee > 0) FinanceCalculator.formatInputThousands(tr.fee.toString()) else ""
                                            trDate = tr.d
                                            trTime = tr.h
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah", "Edit"), tint = colors.muted)
                                        }
                                        IconButton(onClick = { deletingTr = tr }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.expense)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Balance Check card
        if (data.accounts.isNotEmpty()) {
            item(key = "balance_check") {
                val targetAcc = data.accounts.firstOrNull { it.id == checkAccId } ?: data.accounts.first()
                val recorded = FinanceCalculator.accountBalance(data, targetAcc.id)
                val actualVal = if (checkActual.isNotBlank()) FinanceCalculator.parseRupiah(checkActual) else null
                val diff = actualVal?.let { it - recorded }
                val sinceCount = remember(data, targetAcc.id, targetAcc.cekAt) {
                    if (targetAcc.cekAt <= 0L) 0
                    else {
                        val txC = data.transactions.count { it.ac == targetAcc.id && (it.createdAt?.toDate()?.time ?: 0L) > targetAcc.cekAt }
                        val trC = data.transfers.count { (it.from == targetAcc.id || it.to == targetAcc.id) && (it.createdAt?.toDate()?.time ?: 0L) > targetAcc.cekAt }
                        txC + trC
                    }
                }
                WangiCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, tint = colors.income)
                        Text(s.t("Cocokin saldo (cek real)", "Balance check"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                    }
                    WangiDropdown(
                        label = s.t("Pilih dompet", "Pick wallet"),
                        options = data.accounts.map { it.id to it.name },
                        selected = targetAcc.id,
                        onSelected = { checkAccId = it },
                    )
                    KeyValueRow(s.t("Yang kecatat di app", "In app"), fmt(recorded), bold = true)
                    RupiahTextField(checkActual, { checkActual = it }, s.t("Saldo real di bank/e-wallet", "Actual balance"), allowNegative = true)
                    if (diff != null) {
                        StatusTag(
                            text = if (diff == 0L) {
                                s.t("Pas banget! Nggak ada selisih.", "Exact match! All good.")
                            } else {
                                s.t("Selisih nih: ${fmt(diff)}", "Off by: ${fmt(diff)}")
                            },
                            color = if (diff == 0L) colors.income else colors.warning,
                            containerColor = if (diff == 0L) colors.incomeContainer else colors.warningContainer,
                        )
                        if (diff != 0L) {
                            OutlinedButton(
                                onClick = {
                                    onAdjustAccount(targetAcc.id, FinanceCalculator.todayStr(), FinanceCalculator.nowTimeStr(), diff)
                                    checkActual = ""
                                },
                            ) {
                                Text(s.t("Samain otomatis", "Auto fix"))
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (targetAcc.cekAt > 0L) {
                                s.t("$sinceCount mutasi sejak terakhir dicek", "$sinceCount entries since last check")
                            } else {
                                s.t("Belum pernah dicek nih", "Not checked yet")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onMarkChecked(targetAcc.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(s.t("Udah pas!", "Looks good"), color = colors.income, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    adjustingAcc?.let { acc ->
        val currentBal = FinanceCalculator.accountBalance(data, acc.id)
        AmountInputDialog(
            title = s.t("Samain saldo: ${acc.name}", "Adjust balance: ${acc.name}"),
            label = s.t("Saldo real sekarang", "Actual balance now"),
            initialValue = currentBal,
            confirmText = s.t("Simpan", "Save"),
            cancelText = s.t("Batal", "Cancel"),
            onConfirm = { newBal ->
                val delta = newBal - currentBal
                if (delta != 0L) {
                    onAdjustAccount(acc.id, FinanceCalculator.todayStr(), FinanceCalculator.nowTimeStr(), delta)
                }
            },
            onDismiss = { adjustingAcc = null },
        )
    }

    deletingAcc?.let { acc ->
        ConfirmDialog(
            title = s.t("Hapus dompet ${acc.name}?", "Delete wallet ${acc.name}?"),
            message = s.t("Catatan di dompet ini nggak hilang kok, cuma jadi tanpa dompet.", "Transactions here stay safe, just unassigned."),
            confirmText = s.t("Hapus", "Delete"),
            cancelText = s.t("Batal", "Cancel"),
            onConfirm = { onDeleteAccount(acc) },
            onDismiss = { deletingAcc = null },
        )
    }

    deletingTr?.let { tr ->
        ConfirmDialog(
            title = s.t("Hapus riwayat transfer?", "Delete transfer?"),
            message = "${data.accountName(tr.from)} → ${data.accountName(tr.to)} (${fmt(tr.a)})",
            confirmText = s.t("Hapus", "Delete"),
            cancelText = s.t("Batal", "Cancel"),
            onConfirm = { onDeleteTransfer(tr) },
            onDismiss = { deletingTr = null },
        )
    }
}
