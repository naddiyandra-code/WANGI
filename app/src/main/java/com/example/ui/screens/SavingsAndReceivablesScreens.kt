package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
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
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.ReceivableItem
import com.example.data.SavingsGoal
import com.example.data.WangiDefaults
import com.example.data.WangiStrings
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.ExpandableWangiCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.RupiahTextField
import com.example.ui.components.StatusTag
import com.example.ui.components.WangiCard
import com.example.ui.components.WangiDropdown
import com.example.ui.components.WangiProgressBar
import com.example.ui.components.wangiFieldColors
import com.example.ui.theme.WangiTheme
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun SavingsScreen(
    data: FinanceData,
    from: String,
    to: String,
    hideBalance: Boolean,
    s: WangiStrings,
    onSaveGoal: (String?, String, Long, Long, String, String) -> Unit,
    onDeleteGoal: (SavingsGoal) -> Unit,
    onDeleteAllSavings: () -> Unit,
    onMoveSavings: (SavingsGoal, Long, Boolean, String, String) -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    val colors = WangiTheme.colors
    val fmt: (Long) -> String = { FinanceCalculator.formatRupiah(it, hideBalance) }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    LaunchedEffect(isScrolling) { onScrollChanged(isScrolling) }

    val calc = remember(data, from, to) { FinanceCalculator.calculatePeriod(data, from, to) }
    val totalSaved = remember(data) { data.savings.sumOf { FinanceCalculator.savingsSaved(data, it) } }
    val todayYm = remember { FinanceCalculator.todayStr().take(7) }

    fun monthlyNeeded(g: SavingsGoal): Long {
        if (g.target <= 0L || g.dl.length != 7) return 0L
        val saved = FinanceCalculator.savingsSaved(data, g)
        val rem = max(g.target - saved, 0L)
        if (rem == 0L) return 0L
        val y1 = todayYm.substring(0, 4).toInt()
        val m1 = todayYm.substring(5, 7).toInt()
        val y2 = g.dl.substring(0, 4).toInt()
        val m2 = g.dl.substring(5, 7).toInt()
        val months = ((y2 - y1) * 12 + (m2 - m1) + 1).coerceAtLeast(1)
        return ceil(rem.toDouble() / months).toLong()
    }

    val totalMonthlyNeeded = remember(data) { data.savings.sumOf { monthlyNeeded(it) } }

    // Form state
    var editingId by remember { mutableStateOf<String?>(null) }
    var goalName by remember { mutableStateOf("") }
    var goalTarget by remember { mutableStateOf("") }
    var goalS0 by remember { mutableStateOf("") }
    var goalDl by remember { mutableStateOf("") }
    var goalAcc by remember(data.accounts) { mutableStateOf(data.accounts.firstOrNull()?.id.orEmpty()) }

    var moveDialog by remember { mutableStateOf<Pair<SavingsGoal, Boolean>?>(null) }
    var deletingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showDeleteAll by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().testTag("savings_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "savings_summary") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Savings, contentDescription = null, tint = colors.income)
                    Text(s.t("Total tabungan kamu", "Your total savings"), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
                Text(fmt(totalSaved), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.income)
                if (totalMonthlyNeeded > 0L) {
                    KeyValueRow(s.t("Target nabung bulan ini", "Save target this period"), fmt(totalMonthlyNeeded))
                    val sufficient = calc.sisa >= totalMonthlyNeeded
                    StatusTag(
                        text = if (sufficient) {
                            s.t("Aman! Sisa duit cukup buat target bulan ini", "Nice! Balance covers this month's goals")
                        } else {
                            s.t("Kurang ${fmt(totalMonthlyNeeded - calc.sisa)} lagi dari sisa duit aman", "Short by ${fmt(totalMonthlyNeeded - calc.sisa)}")
                        },
                        color = if (sufficient) colors.income else colors.warning,
                        containerColor = if (sufficient) colors.incomeContainer else colors.warningContainer,
                    )
                }
            }
        }

        item(key = "savings_form") {
            ExpandableWangiCard(
                title = if (editingId != null) s.t("Edit target tabungan", "Edit savings goal") else s.t("Tambah target tabungan", "Add savings goal"),
                initiallyExpanded = data.savings.isEmpty() || editingId != null,
            ) {
                OutlinedTextField(
                    value = goalName,
                    onValueChange = { goalName = it },
                    label = { Text(s.t("Nama target (contoh: Dana Darurat, Konser, Liburan)", "Goal name (e.g. Emergency Fund, Trip)")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("savings_name_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RupiahTextField(goalTarget, { goalTarget = it }, s.t("Target", "Target"), Modifier.weight(1f))
                    RupiahTextField(goalS0, { goalS0 = it }, s.t("Uang awal", "Starting"), Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = goalDl,
                    onValueChange = { goalDl = it.take(7) },
                    label = { Text(s.t("Target bulan (YYYY-MM, opsional)", "Target month (YYYY-MM)")) },
                    placeholder = { Text("2027-12") },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (data.accounts.isNotEmpty()) {
                    WangiDropdown(
                        label = s.t("Disimpan di dompet", "Stored in wallet"),
                        options = listOf("" to s.t("Belum dipilih", "None")) + data.accounts.map { it.id to it.name },
                        selected = goalAcc,
                        onSelected = { goalAcc = it },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (goalName.isNotBlank()) {
                                val dl = goalDl.trim().takeIf { Regex("^\\d{4}-\\d{2}$").matches(it) }.orEmpty()
                                onSaveGoal(editingId, goalName.trim(), FinanceCalculator.parseRupiah(goalTarget), FinanceCalculator.parseRupiah(goalS0), dl, goalAcc)
                                editingId = null
                                goalName = ""
                                goalTarget = ""
                                goalS0 = ""
                                goalDl = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.weight(1f).testTag("save_savings_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingId != null) s.t("Simpan update", "Save update") else s.t("Gas tambah target", "Add goal"))
                    }
                    if (editingId != null) {
                        OutlinedButton(onClick = { editingId = null; goalName = "" }) { Text(s.t("Gajadi", "Cancel")) }
                    }
                }
            }
        }

        items(data.savings, key = { "sv_${it.id}" }) { goal ->
            val saved = remember(data, goal) { FinanceCalculator.savingsSaved(data, goal) }
            val ratio = if (goal.target > 0L) saved.toFloat() / goal.target.toFloat() else 0f
            val need = monthlyNeeded(goal)
            val history = remember(data.transactions, goal.id) {
                data.transactions.filter { it.sv == goal.id }.sortedByDescending { it.d }
            }
            WangiCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(goal.n, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.text)
                        val accName = data.accountName(goal.ac)
                        if (accName.isNotBlank()) Text(accName, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                    Row {
                        IconButton(onClick = {
                            editingId = goal.id
                            goalName = goal.n
                            goalTarget = if (goal.target > 0) FinanceCalculator.formatInputThousands(goal.target.toString()) else ""
                            goalS0 = if (goal.s0 > 0) FinanceCalculator.formatInputThousands(goal.s0.toString()) else ""
                            goalDl = goal.dl
                            goalAcc = goal.ac
                        }) { Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah", "Edit"), tint = colors.muted) }
                        IconButton(onClick = { deletingGoal = goal }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.expense)
                        }
                    }
                }
                Text(fmt(saved), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = colors.income)
                if (goal.target > 0L) {
                    WangiProgressBar(progress = ratio, color = colors.income)
                    KeyValueRow(
                        label = "${(ratio.coerceIn(0f, 1f) * 100).toInt()}% ${s.t("dari target", "of")} ${fmt(goal.target)}",
                        value = if (goal.dl.isNotBlank()) FinanceCalculator.formatMonthYear(goal.dl, s.lang) else "",
                    )
                }
                if (need > 0L) {
                    Text(s.t("Enaknya nabung: ${fmt(need)}/bulan", "Sweet spot: ${fmt(need)}/month"), style = MaterialTheme.typography.bodySmall, color = colors.accent)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { moveDialog = goal to true },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.income),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(s.t("Nabung", "Save in")) }
                    OutlinedButton(
                        onClick = { moveDialog = goal to false },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(s.t("Tarik", "Withdraw")) }
                }
                if (history.isNotEmpty()) {
                    ExpandableWangiCard(title = s.t("Riwayat (${history.size})", "History (${history.size})")) {
                        history.forEach { tx ->
                            val isDep = tx.t == "out"
                            KeyValueRow(
                                label = "${FinanceCalculator.formatDateShort(tx.d, s.lang)} · ${if (isDep) s.t("Nabung", "Save in") else s.t("Tarik", "Withdraw")}",
                                value = (if (isDep) "+" else "−") + fmt(tx.a),
                                valueColor = if (isDep) colors.income else colors.expense,
                            )
                        }
                    }
                }
            }
        }

        if (data.savings.isNotEmpty()) {
            item(key = "sv_delete_all") {
                TextButton(onClick = { showDeleteAll = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(s.t("Hapus semua tabungan", "Delete all savings"), color = colors.expense)
                }
            }
        }
    }

    moveDialog?.let { (goal, isDeposit) ->
        MoveMoneyDialog(
            title = if (isDeposit) s.t("Nabung ke ${goal.n}", "Add to ${goal.n}") else s.t("Tarik dari ${goal.n}", "Withdraw from ${goal.n}"),
            confirmText = if (isDeposit) s.t("Nabung", "Save in") else s.t("Tarik", "Withdraw"),
            data = data,
            defaultAccountId = goal.ac.ifBlank { data.accounts.firstOrNull()?.id.orEmpty() },
            s = s,
            onConfirm = { amt, accId, via -> onMoveSavings(goal, amt, isDeposit, accId, via) },
            onDismiss = { moveDialog = null },
        )
    }

    deletingGoal?.let { g ->
        ConfirmDialog(
            title = s.t("Hapus ${g.n}?", "Delete ${g.n}?"),
            message = s.t("Target tabungan sama link riwayatnya bakal kehapus ya.", "This goal and its linked history will be removed."),
            confirmText = s.t("Hapus", "Delete"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = { onDeleteGoal(g) },
            onDismiss = { deletingGoal = null },
        )
    }

    if (showDeleteAll) {
        ConfirmDialog(
            title = s.t("Hapus semua tabungan?", "Delete all savings?"),
            message = s.t("Semua target tabungan kamu bakal dihapus.", "All your savings goals will be removed."),
            confirmText = s.t("Gas hapus", "Delete all"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = onDeleteAllSavings,
            onDismiss = { showDeleteAll = false },
        )
    }
}

@Composable
fun ReceivablesScreen(
    data: FinanceData,
    hideBalance: Boolean,
    s: WangiStrings,
    onSaveReceivable: (String?, String, Long, String, String, Long, String) -> Unit,
    onCollect: (ReceivableItem, Long, String, String) -> Unit,
    onUndoLast: (ReceivableItem) -> Unit,
    onDeleteReceivable: (ReceivableItem) -> Unit,
    onDeleteAllReceivables: () -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    val colors = WangiTheme.colors
    val fmt: (Long) -> String = { FinanceCalculator.formatRupiah(it, hideBalance) }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    LaunchedEffect(isScrolling) { onScrollChanged(isScrolling) }

    val totalRem = remember(data) { data.receivables.sumOf { FinanceCalculator.receivableRemaining(data, it) } }
    val totalGot = remember(data) { data.receivables.sumOf { FinanceCalculator.receivableReceived(data, it) } }

    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(FinanceCalculator.todayStr()) }
    var due by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    var collectingItem by remember { mutableStateOf<ReceivableItem?>(null) }
    var deletingItem by remember { mutableStateOf<ReceivableItem?>(null) }
    var showDeleteAll by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().testTag("receivables_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "pi_summary") {
            WangiCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Handshake, contentDescription = null, tint = colors.accent)
                    Text(s.t("Piutang yang masih jalan", "Still owed to you"), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
                Text(fmt(totalRem), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.text)
                KeyValueRow(s.t("Udah balik", "Already back"), fmt(totalGot), valueColor = colors.income)
            }
        }

        item(key = "pi_form") {
            ExpandableWangiCard(
                title = if (editingId != null) s.t("Edit piutang", "Edit receivable") else s.t("Catat piutang baru", "Add receivable"),
                initiallyExpanded = data.receivables.isEmpty() || editingId != null,
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.t("Nama yang minjem", "Who borrowed")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("receivable_name_input"),
                )
                RupiahTextField(total, { total = it }, s.t("Nominal dipinjemin", "Amount lent"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePickerField(s.t("Tgl pinjam", "Date lent"), date, { date = it }, Modifier.weight(1f))
                    DatePickerField(s.t("Jatuh tempo", "Due date"), due, { due = it }, Modifier.weight(1f), allowClear = true)
                }
                RupiahTextField(plan, { plan = it }, s.t("Rencana nyicil / bulan (opsional)", "Planned monthly payback"))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(s.t("Catatan (opsional)", "Note (optional)")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val totVal = FinanceCalculator.parseRupiah(total)
                            if (name.isNotBlank() && totVal > 0L) {
                                onSaveReceivable(editingId, name.trim(), totVal, date, due, FinanceCalculator.parseRupiah(plan), note.trim())
                                editingId = null
                                name = ""
                                total = ""
                                due = ""
                                plan = ""
                                note = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.weight(1f).testTag("save_receivable_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingId != null) s.t("Simpan update", "Save update") else s.t("Catat piutang", "Add receivable"))
                    }
                    if (editingId != null) {
                        OutlinedButton(onClick = { editingId = null; name = "" }) { Text(s.t("Gajadi", "Cancel")) }
                    }
                }
            }
        }

        items(data.receivables, key = { "pi_${it.id}" }) { item ->
            val got = remember(data, item) { FinanceCalculator.receivableReceived(data, item) }
            val rem = max(item.total - got, 0L)
            val ratio = if (item.total > 0L) got.toFloat() / item.total.toFloat() else 0f
            val payments = remember(data.receivablePayments, item.id) { data.paymentsFor(item.id) }
            val isPaid = rem == 0L

            WangiCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.n, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.text)
                        Text(
                            text = "${s.t("Dipinjam", "Lent")}: ${FinanceCalculator.formatDateShort(item.d, s.lang)}" +
                                (if (item.due.isNotBlank()) " · ${s.t("Tempo", "Due")}: ${FinanceCalculator.formatDateShort(item.due, s.lang)}" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    StatusTag(
                        text = if (isPaid) s.t("Lunas!", "Paid!") else s.t("Masih jalan", "Open"),
                        color = if (isPaid) colors.income else colors.warning,
                        containerColor = if (isPaid) colors.incomeContainer else colors.warningContainer,
                    )
                }
                KeyValueRow(s.t("Sisa belum balik", "Remaining"), fmt(rem), valueColor = if (isPaid) colors.income else colors.text, bold = true)
                WangiProgressBar(progress = ratio, color = colors.income)
                Text("${fmt(got)} / ${fmt(item.total)} (${(ratio.coerceIn(0f, 1f) * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                if (item.plan > 0L && rem > 0L) {
                    val estMonths = ceil(rem.toDouble() / item.plan).toInt()
                    Text(
                        text = "${s.t("Estimasi lunas", "Est. payoff")}: ${FinanceCalculator.payoffMonthLabel(estMonths, s.lang)} ($estMonths ${s.t("bln", "mo")})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accent,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isPaid) {
                        Button(
                            onClick = { collectingItem = item },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.income),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(s.t("Terima cuan", "Got paid")) }
                    }
                    if (payments.isNotEmpty()) {
                        OutlinedButton(onClick = { onUndoLast(item) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.t("Batalin", "Undo"))
                        }
                    }
                    IconButton(onClick = {
                        editingId = item.id
                        name = item.n
                        total = FinanceCalculator.formatInputThousands(item.total.toString())
                        date = item.d
                        due = item.due
                        plan = if (item.plan > 0) FinanceCalculator.formatInputThousands(item.plan.toString()) else ""
                        note = item.note
                    }) { Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah", "Edit"), tint = colors.muted) }
                    IconButton(onClick = { deletingItem = item }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.expense)
                    }
                }
                if (payments.isNotEmpty()) {
                    ExpandableWangiCard(title = s.t("Riwayat duit balik (${payments.size})", "Payment history (${payments.size})")) {
                        payments.forEach { p ->
                            KeyValueRow(FinanceCalculator.formatDateShort(p.d, s.lang), "+${fmt(p.a)}", valueColor = colors.income)
                        }
                    }
                }
            }
        }

        if (data.receivables.isNotEmpty()) {
            item(key = "pi_delete_all") {
                TextButton(onClick = { showDeleteAll = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(s.t("Hapus semua piutang", "Delete all receivables"), color = colors.expense)
                }
            }
        }
    }

    collectingItem?.let { item ->
        val rem = FinanceCalculator.receivableRemaining(data, item)
        MoveMoneyDialog(
            title = s.t("Terima dari ${item.n}", "Collect from ${item.n}"),
            confirmText = s.t("Catat masuk", "Record"),
            data = data,
            defaultAccountId = data.accounts.firstOrNull()?.id.orEmpty(),
            initialAmount = rem,
            s = s,
            onConfirm = { amt, accId, via -> onCollect(item, amt, accId, via) },
            onDismiss = { collectingItem = null },
        )
    }

    deletingItem?.let { item ->
        ConfirmDialog(
            title = s.t("Hapus piutang ${item.n}?", "Delete receivable ${item.n}?"),
            message = s.t("Data piutang sama riwayat duit baliknya bakal dihapus ya.", "This receivable and its payment history will be deleted."),
            confirmText = s.t("Hapus", "Delete"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = { onDeleteReceivable(item) },
            onDismiss = { deletingItem = null },
        )
    }

    if (showDeleteAll) {
        ConfirmDialog(
            title = s.t("Hapus semua piutang?", "Delete all receivables?"),
            message = s.t("Semua catatan piutang kamu bakal dihapus.", "All your receivables will be removed."),
            confirmText = s.t("Gas hapus", "Delete all"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = onDeleteAllReceivables,
            onDismiss = { showDeleteAll = false },
        )
    }
}

@Composable
private fun MoveMoneyDialog(
    title: String,
    confirmText: String,
    data: FinanceData,
    defaultAccountId: String,
    initialAmount: Long = 0L,
    s: WangiStrings,
    onConfirm: (Long, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WangiTheme.colors
    var amount by remember { mutableStateOf(if (initialAmount > 0) FinanceCalculator.formatInputThousands(initialAmount.toString()) else "") }
    var accId by remember { mutableStateOf(defaultAccountId) }
    var via by remember { mutableStateOf("Transfer Bank") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text(title, color = colors.text, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RupiahTextField(amount, { amount = it }, s.t("Nominal", "Amount"))
                if (data.accounts.isNotEmpty()) {
                    WangiDropdown(
                        label = s.t("Dompet", "Wallet"),
                        options = listOf("" to s.t("Tanpa dompet", "None")) + data.accounts.map { it.id to it.name },
                        selected = accId,
                        onSelected = { accId = it },
                    )
                }
                WangiDropdown(
                    label = s.t("Metode", "Method"),
                    options = listOf("" to s.t("Belum dipilih", "None")) + WangiDefaults.PAYMENT_METHODS.map { it to s.viaLabel(it) },
                    selected = via,
                    onSelected = { via = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amt = FinanceCalculator.parseRupiah(amount)
                if (amt > 0L) {
                    onConfirm(amt, accId, via)
                    onDismiss()
                }
            }) {
                Text(confirmText, color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.t("Gajadi", "Cancel"), color = colors.muted) }
        },
    )
}
