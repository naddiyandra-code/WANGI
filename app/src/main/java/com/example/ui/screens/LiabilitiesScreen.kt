package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ExportUtils
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.LiabilityItem
import com.example.data.LiabilityOccurrence
import com.example.data.StrategyComparison
import com.example.data.TransactionItem
import com.example.data.WangiDefaults
import com.example.data.WangiStrings
import com.example.ui.LiabilityFilter
import com.example.ui.components.BadgeChip
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.ExpandableWangiCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.RupiahTextField
import com.example.ui.components.StatusTag
import com.example.ui.components.WangiCard
import com.example.ui.components.WangiDropdown
import com.example.ui.components.wangiFieldColors
import com.example.ui.theme.WangiTheme
import java.util.Locale
import kotlin.math.max

@Composable
fun LiabilitiesScreen(
    data: FinanceData,
    from: String,
    to: String,
    filter: LiabilityFilter,
    prefillInstallment: Pair<Long, Int>?,
    hideBalance: Boolean,
    s: WangiStrings,
    onConsumePrefill: () -> Unit,
    onUseCalculatorResult: (Long, Int) -> Unit,
    onFilterChange: (LiabilityFilter) -> Unit,
    onSaveLiability: (String?, String, String, Long, Long, String, Long, Long, Long, Double, String, String, String) -> Unit,
    onDeleteLiability: (LiabilityItem) -> Unit,
    onDeleteAllLiabilities: () -> Unit,
    onPayLiability: (LiabilityOccurrence) -> Unit,
    onUnpayLiability: (LiabilityOccurrence) -> Unit,
    onUpdateRecordField: (String, String, String?, Long?, String?, String?, String?) -> Unit,
    onUpdatePaidTxDate: (String, String, TransactionItem) -> Unit,
    onDedupeLiabilities: () -> Unit,
    onShowMessage: (String) -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = WangiTheme.colors
    val fmt: (Long) -> String = { FinanceCalculator.formatRupiah(it, hideBalance) }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    LaunchedEffect(isScrolling) { onScrollChanged(isScrolling) }

    val icsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri != null) {
            val content = ExportUtils.exportIcs(data, s)
            if (content == null) {
                onShowMessage(s.t("Belum ada jadwal jatuh tempo buat diekspor nih.", "No upcoming due dates to export yet."))
            } else {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                }.onSuccess {
                    onShowMessage(s.t("Kalender .ics berhasil disimpan!", "Calendar .ics exported!"))
                }.onFailure {
                    onShowMessage(s.t("Waduh, gagal nulis file .ics.", "Couldn't write the .ics file."))
                }
            }
        }
    }

    val dupCount = remember(data.liabilities) { FinanceCalculator.duplicateLiabilityCount(data.liabilities) }
    val allOccs = remember(data, from, to) { FinanceCalculator.liabilityOccurrences(data, from, to) }
    val filteredOccs = remember(allOccs, filter) {
        val q = filter.query.trim().lowercase(Locale.ROOT)
        allOccs.filter { occ ->
            val okQ = q.isBlank() || occ.liability.n.lowercase(Locale.ROOT).contains(q)
            val okKind = filter.kind.isBlank() || occ.liability.k == filter.kind
            val okStatus = when (filter.status) {
                "paid" -> occ.isPaid
                "unpaid" -> !occ.isPaid
                else -> true
            }
            val okAcc = filter.accountId.isBlank() || occ.effectiveAc == filter.accountId
            okQ && okKind && okStatus && okAcc
        }
    }

    // Add / Edit form state
    var editingObId by remember { mutableStateOf<String?>(null) }
    var obKind by remember { mutableStateOf("tagihan") }
    var obName by remember { mutableStateOf("") }
    var obAmount by remember { mutableStateOf("") }
    var obDay by remember { mutableStateOf("1") }
    var obStart by remember { mutableStateOf(FinanceCalculator.todayStr().take(7)) }
    var obTenor by remember { mutableStateOf("12") }
    var obPaidN by remember { mutableStateOf("0") }
    var obSisa by remember { mutableStateOf("") }
    var obRate by remember { mutableStateOf("0") }
    var obAcc by remember(data.accounts) { mutableStateOf(data.accounts.firstOrNull()?.id.orEmpty()) }
    var obVia by remember { mutableStateOf("") }
    var obNote by remember { mutableStateOf("") }

    LaunchedEffect(prefillInstallment) {
        prefillInstallment?.let { (monthly, months) ->
            editingObId = null
            obKind = "cicilan"
            obAmount = FinanceCalculator.formatInputThousands(monthly.toString())
            obTenor = months.toString()
            obPaidN = "0"
            onConsumePrefill()
        }
    }

    // Installment calculator state
    var calcPrice by remember { mutableStateOf("") }
    var calcDp by remember { mutableStateOf("") }
    var calcRate by remember { mutableStateOf("12") }
    var calcTenor by remember { mutableStateOf("12") }
    var calcMethod by remember { mutableStateOf("anuitas") }

    // Debt payoff analyzer state
    var debtBudgetInput by remember { mutableStateOf("") }

    var deletingOb by remember { mutableStateOf<LiabilityItem?>(null) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var showDedupeConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().testTag("liabilities_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Export .ics button card
        item(key = "ics_header") {
            WangiCard {
                val paidSum = allOccs.filter { it.isPaid }.sumOf { it.amount }
                val unpaidSum = allOccs.filter { !it.isPaid }.sumOf { it.amount }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.t("Tagihan & cicilan periode ini", "Bills & debt this period"), style = MaterialTheme.typography.titleMedium, color = colors.text)
                        Text(
                            text = "${s.t("Belum lunas", "Unpaid")}: ${fmt(unpaidSum)} · ${s.t("Lunas", "Paid")}: ${fmt(paidSum)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    OutlinedButton(
                        onClick = { icsLauncher.launch("wangi-jatuh-tempo.ics") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("export_ics_button"),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".ics")
                    }
                }
            }
        }

        if (dupCount > 0) {
            item(key = "ob_dup_banner") {
                WangiCard(containerColor = colors.warningContainer, borderColor = colors.warning.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.warning)
                        Text(s.t("$dupCount catatan kembar terdeteksi nih", "$dupCount duplicate entries spotted"), style = MaterialTheme.typography.titleSmall, color = colors.text, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showDedupeConfirm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(s.t("Rapihin", "Merge"), color = colors.warning, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Add / Edit liability form
        item(key = "ob_form") {
            ExpandableWangiCard(
                title = if (editingObId != null) s.t("Edit tagihan / cicilan", "Edit bill / debt") else s.t("Tambah tagihan / cicilan", "Add bill / debt"),
                subtitle = s.t("Tagihan bulanan, cicilan, atau utang biar gak kelewat", "Monthly bills, installments, or debt so nothing slips"),
                initiallyExpanded = editingObId != null || prefillInstallment != null,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("tagihan", "cicilan", "hutang").forEach { k ->
                        FilterChip(
                            selected = obKind == k,
                            onClick = { obKind = k },
                            label = { Text(s.liabilityLabel(k)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accent.copy(alpha = 0.16f),
                                selectedLabelColor = colors.accent,
                            ),
                        )
                    }
                }
                OutlinedTextField(
                    value = obName,
                    onValueChange = { obName = it },
                    label = { Text(s.t("Nama (contoh: Listrik, WiFi, Cicilan HP)", "Name (e.g. WiFi, Phone loan, Card)")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("liability_name_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RupiahTextField(
                        value = obAmount,
                        onValueChange = { obAmount = it },
                        label = s.t("Nominal / bulan", "Amount / month"),
                        modifier = Modifier.weight(1.3f),
                    )
                    OutlinedTextField(
                        value = obDay,
                        onValueChange = { obDay = it.filter(Char::isDigit).take(2) },
                        label = { Text(s.t("Tgl (1–31)", "Day")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = wangiFieldColors(),
                        modifier = Modifier.weight(0.7f),
                    )
                }
                if (obKind == "cicilan") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = obTenor,
                            onValueChange = { obTenor = it.filter(Char::isDigit).take(3) },
                            label = { Text(s.t("Tenor (bln)", "Term (mo)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = wangiFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = obPaidN,
                            onValueChange = { obPaidN = it.filter(Char::isDigit).take(3) },
                            label = { Text(s.t("Udah dibayar (x)", "Paid count")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = wangiFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (obKind == "hutang") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RupiahTextField(obSisa, { obSisa = it }, s.t("Sisa pokok utang", "Remaining principal"), Modifier.weight(1.3f))
                        OutlinedTextField(
                            value = obRate,
                            onValueChange = { obRate = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                            label = { Text(s.t("Bunga %/thn", "APR %")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = wangiFieldColors(),
                            modifier = Modifier.weight(0.7f),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WangiDropdown(
                        label = s.t("Metode bayar", "Method"),
                        options = listOf("" to s.t("Belum dipilih", "None")) + WangiDefaults.PAYMENT_METHODS.map { it to s.viaLabel(it) },
                        selected = obVia,
                        onSelected = { obVia = it },
                        modifier = Modifier.weight(1f),
                    )
                    if (data.accounts.isNotEmpty()) {
                        WangiDropdown(
                            label = s.t("Dompet default", "Default wallet"),
                            options = listOf("" to s.t("Belum dipilih", "None")) + data.accounts.map { it.id to it.name },
                            selected = obAcc,
                            onSelected = { obAcc = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = obNote,
                    onValueChange = { obNote = it },
                    label = { Text(s.t("Catatan (opsional)", "Note (optional)")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val amt = FinanceCalculator.parseRupiah(obAmount)
                            val day = (obDay.toLongOrNull() ?: 1L).coerceIn(1L, 31L)
                            val tenor = (obTenor.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                            val paidN = (obPaidN.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                            val sisa = FinanceCalculator.parseRupiah(obSisa).coerceAtLeast(0L)
                            val rate = obRate.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 1000.0) ?: 0.0
                            if (obName.isNotBlank() && amt > 0L) {
                                onSaveLiability(editingObId, obKind, obName.trim(), amt, day, obStart, tenor, paidN, sisa, rate, obAcc, obVia, obNote.trim())
                                editingObId = null
                                obName = ""
                                obAmount = ""
                                obSisa = ""
                                obNote = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.weight(1f).testTag("save_liability_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingObId != null) s.t("Simpan update", "Save update") else s.t("Gas simpan", "Save it"))
                    }
                    if (editingObId != null) {
                        OutlinedButton(onClick = { editingObId = null; obName = ""; obAmount = "" }) {
                            Text(s.t("Gajadi", "Cancel"))
                        }
                    }
                }
            }
        }

        // Installment calculator
        item(key = "installment_calc") {
            val calcRes = remember(calcPrice, calcDp, calcRate, calcTenor, calcMethod, s.lang) {
                if (calcPrice.isBlank()) null
                else FinanceCalculator.calculateInstallment(calcPrice, calcDp, calcRate, calcTenor, calcMethod, s)
            }
            ExpandableWangiCard(
                title = s.t("Kalkulator cicilan", "Installment calculator"),
                subtitle = s.t("Cek dulu bunga flat atau anuitas sebelum checkout", "Check flat or annuity loans before you commit"),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = calcMethod == "anuitas", onClick = { calcMethod = "anuitas" }, label = { Text(s.t("Anuitas", "Annuity")) })
                    FilterChip(selected = calcMethod == "flat", onClick = { calcMethod = "flat" }, label = { Text("Flat") })
                }
                RupiahTextField(calcPrice, { calcPrice = it }, s.t("Harga / pinjaman", "Price / loan"))
                RupiahTextField(calcDp, { calcDp = it }, s.t("Uang muka (DP)", "Down payment"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = calcRate,
                        onValueChange = { calcRate = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text(s.t("Bunga %/thn", "APR %")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = wangiFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = calcTenor,
                        onValueChange = { calcTenor = it.filter(Char::isDigit).take(3) },
                        label = { Text(s.t("Tenor (bulan)", "Months")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = wangiFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                calcRes?.let { res ->
                    if (res.error != null) {
                        Text(res.error, color = colors.expense, style = MaterialTheme.typography.bodySmall)
                    } else {
                        HorizontalDivider(color = colors.border)
                        KeyValueRow(s.t("Pokok pinjaman", "Principal"), fmt(res.principal))
                        KeyValueRow(s.t("Cicilan per bulan", "Monthly payment"), fmt(res.monthly), valueColor = colors.accent, bold = true)
                        KeyValueRow(s.t("Total bunga", "Total interest"), fmt(res.totalInterest), valueColor = colors.warning)
                        KeyValueRow(s.t("Total dibayar", "Total payment"), fmt(res.totalPayment))
                        OutlinedButton(
                            onClick = { onUseCalculatorResult(res.monthly, res.months) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.t("Gas buat cicilan baru", "Use for new installment"))
                        }
                    }
                }
            }
        }

        // Filter bar
        item(key = "ob_filters") {
            WangiCard {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { onFilterChange(filter.copy(query = it)) },
                    placeholder = { Text(s.t("Cari tagihan, cicilan, utang...", "Search liabilities...")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to s.t("Semua", "All"), "unpaid" to s.t("Belum lunas", "Unpaid"), "paid" to s.t("Lunas", "Paid")).forEach { (k, label) ->
                        FilterChip(
                            selected = filter.status == k,
                            onClick = { onFilterChange(filter.copy(status = k)) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accent.copy(alpha = 0.16f),
                                selectedLabelColor = colors.accent,
                            ),
                        )
                    }
                }
            }
        }

        // Due this period occurrences
        if (filteredOccs.isEmpty()) {
            item(key = "ob_empty") {
                WangiCard {
                    Text(s.t("Aman! Gak ada tagihan jatuh tempo di filter ini.", "All clear! No bills due matching this filter."), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
            }
        } else {
            items(filteredOccs, key = { "occ_${it.liability.id}_${it.ym}" }) { occ ->
                LiabilityOccurrenceCard(
                    occ = occ,
                    data = data,
                    fmt = fmt,
                    s = s,
                    onPay = { onPayLiability(occ) },
                    onUnpay = { onUnpayLiability(occ) },
                    onUpdateField = onUpdateRecordField,
                    onUpdatePaidTxDate = onUpdatePaidTxDate,
                )
            }
        }

        // All registered liabilities
        if (data.liabilities.isNotEmpty()) {
            item(key = "all_obs_section") {
                ExpandableWangiCard(
                    title = s.t("Semua yang terdaftar (${data.liabilities.size})", "All saved bills & debt (${data.liabilities.size})"),
                ) {
                    data.liabilities.forEach { ob ->
                        val finished = FinanceCalculator.isLiabilityFinished(ob)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(ob.n, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.text)
                                    BadgeChip(s.liabilityLabel(ob.k), if (finished) colors.income else colors.warning, if (finished) colors.incomeContainer else colors.warningContainer)
                                }
                                Text(
                                    text = "${fmt(ob.a)}/${s.t("bln", "mo")} · ${s.t("Tgl", "Day")} ${ob.day} · ${FinanceCalculator.liabilityInfoText(ob, s, hideBalance)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                            Row {
                                IconButton(onClick = {
                                    editingObId = ob.id
                                    obKind = ob.k
                                    obName = ob.n
                                    obAmount = FinanceCalculator.formatInputThousands(ob.a.toString())
                                    obDay = ob.day.toString()
                                    obStart = ob.start
                                    obTenor = ob.tenor.toString()
                                    obPaidN = ob.paidN.toString()
                                    obSisa = if (ob.sisa > 0) FinanceCalculator.formatInputThousands(ob.sisa.toString()) else ""
                                    obRate = ob.rate.toString()
                                    obAcc = ob.ac
                                    obVia = ob.via
                                    obNote = ob.note
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah", "Edit"), tint = colors.muted)
                                }
                                IconButton(onClick = { deletingOb = ob }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.expense)
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = { showDeleteAllConfirm = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(s.t("Hapus semua tagihan & cicilan", "Delete all bills & debt"), color = colors.expense)
                    }
                }
            }
        }

        // Debt Payoff Analyzer (Snowball vs Avalanche vs Schedule)
        val activeDebts = data.liabilities.filter { (it.k == "hutang" || it.k == "cicilan") && !FinanceCalculator.isLiabilityFinished(it) }
        if (activeDebts.isNotEmpty()) {
            item(key = "debt_analyzer") {
                val minTotal = activeDebts.sumOf { it.a }
                val budgetVal = max(FinanceCalculator.parseRupiah(debtBudgetInput), minTotal)
                val strategies = remember(activeDebts, budgetVal) {
                    listOf(
                        StrategyComparison("jadwal", "Santai sesuai jadwal", "On schedule", "Bayar nominal minimum tiap bulan", "Minimum payments only", FinanceCalculator.simulateDebt(activeDebts, minTotal, "jadwal")),
                        StrategyComparison("sb", "Snowball (terkecil dulu)", "Snowball (smallest first)", "Beressin yang paling kecil dulu biar semangat", "Knock out smallest balance first for momentum", FinanceCalculator.simulateDebt(activeDebts, budgetVal, "sb")),
                        StrategyComparison("av", "Avalanche (bunga tertinggi)", "Avalanche (highest APR)", "Sikat bunga paling gede biar hemat maksimal", "Cut interest most by tackling highest APR", FinanceCalculator.simulateDebt(activeDebts, budgetVal, "av")),
                    )
                }
                val baseInterest = strategies.firstOrNull()?.result?.totalInterest ?: 0L
                ExpandableWangiCard(
                    title = s.t("Strategi bebas utang", "Debt payoff strategy"),
                    subtitle = s.t("Bandingin Jadwal vs Snowball vs Avalanche", "Compare Schedule vs Snowball vs Avalanche"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.TrendingDown, contentDescription = null, tint = colors.income, modifier = Modifier.size(18.dp))
                        Text(s.t("Minimal tiap bulan: ${fmt(minTotal)}", "Monthly minimum: ${fmt(minTotal)}"), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                    RupiahTextField(
                        value = debtBudgetInput,
                        onValueChange = { debtBudgetInput = it },
                        label = s.t("Budget bayar utang / bulan", "Monthly debt budget"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1.25 to "+25%", 1.5 to "+50%", 2.0 to "2×").forEach { (mult, lbl) ->
                            OutlinedButton(
                                onClick = {
                                    debtBudgetInput = FinanceCalculator.formatInputThousands((minTotal * mult).toLong().toString())
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) { Text(lbl) }
                        }
                    }
                    strategies.forEach { st ->
                        val res = st.result
                        WangiCard(containerColor = colors.surfaceAlt, borderColor = colors.border) {
                            Text(if (s.isEn) st.labelEn else st.labelId, style = MaterialTheme.typography.titleSmall, color = colors.text)
                            Text(if (s.isEn) st.descEn else st.descId, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            if (res == null) {
                                Text(s.t("Budget belum cukup buat nutup bunga nih (>50 tahun).", "Budget doesn't cover interest yet (>50 yrs)."), color = colors.expense, style = MaterialTheme.typography.bodySmall)
                            } else {
                                KeyValueRow(s.t("Durasi lunas", "Payoff time"), FinanceCalculator.formatDuration(res.months, s), bold = true)
                                KeyValueRow(s.t("Estimasi lunas", "Estimated payoff"), FinanceCalculator.payoffMonthLabel(res.months, s.lang))
                                KeyValueRow(s.t("Total bunga", "Total interest"), fmt(res.totalInterest), valueColor = colors.warning)
                                if (st.key != "jadwal" && baseInterest > res.totalInterest) {
                                    KeyValueRow(s.t("Hemat bunga", "Interest saved"), fmt(baseInterest - res.totalInterest), valueColor = colors.income, bold = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deletingOb?.let { ob ->
        ConfirmDialog(
            title = s.t("Hapus ${ob.n}?", "Delete ${ob.n}?"),
            message = s.t("Data ini sama catatan bulanannya bakal kehapus ya.", "This item and its monthly records will be removed."),
            confirmText = s.t("Hapus", "Delete"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = { onDeleteLiability(ob) },
            onDismiss = { deletingOb = null },
        )
    }

    if (showDeleteAllConfirm) {
        ConfirmDialog(
            title = s.t("Hapus semua tagihan & cicilan?", "Delete all bills & debt?"),
            message = s.t("Semua tagihan, cicilan, dan utang yang terdaftar bakal dihapus.", "All saved bills, installments, and debts will be deleted."),
            confirmText = s.t("Gas hapus", "Delete all"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = onDeleteAllLiabilities,
            onDismiss = { showDeleteAllConfirm = false },
        )
    }

    if (showDedupeConfirm) {
        ConfirmDialog(
            title = s.t("Rapihin yang kembar?", "Merge duplicate entries?"),
            message = s.t("$dupCount catatan kembar bakal digabungin tanpa ngilangin riwayat bayar.", "$dupCount duplicate entries will be merged without losing payment history."),
            confirmText = s.t("Rapihin", "Merge"),
            cancelText = s.t("Gajadi", "Cancel"),
            isDestructive = false,
            onConfirm = onDedupeLiabilities,
            onDismiss = { showDedupeConfirm = false },
        )
    }
}

@Composable
private fun LiabilityOccurrenceCard(
    occ: LiabilityOccurrence,
    data: FinanceData,
    fmt: (Long) -> String,
    s: WangiStrings,
    onPay: () -> Unit,
    onUnpay: () -> Unit,
    onUpdateField: (String, String, String?, Long?, String?, String?, String?) -> Unit,
    onUpdatePaidTxDate: (String, String, TransactionItem) -> Unit,
) {
    val colors = WangiTheme.colors
    val ob = occ.liability
    val paidTx = remember(data.transactions, occ.paidTxId) {
        if (occ.paidTxId.isNotBlank()) data.transactions.firstOrNull { it.id == occ.paidTxId } else null
    }
    var overrideAmt by remember(occ.amount, occ.ym, ob.id) { mutableStateOf(FinanceCalculator.formatInputThousands(occ.amount.toString())) }
    var monthNote by remember(occ.monthNote, occ.ym, ob.id) { mutableStateOf(occ.monthNote) }

    WangiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ob.n, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.text)
                    BadgeChip(s.liabilityLabel(ob.k), colors.accent, colors.surfaceAlt)
                }
                Text(
                    text = "${s.t("Jatuh tempo", "Due")}: ${FinanceCalculator.formatDateShort(occ.dueDate, s.lang)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(fmt(occ.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (occ.isPaid) colors.income else colors.expense)
                StatusTag(
                    text = if (occ.isPaid) s.t("Lunas!", "Paid!") else s.t("Belum lunas", "Unpaid"),
                    color = if (occ.isPaid) colors.income else colors.warning,
                    containerColor = if (occ.isPaid) colors.incomeContainer else colors.warningContainer,
                )
            }
        }
        ExpandableWangiCard(title = s.t("Atur bulan ini", "Month options")) {
            DatePickerField(
                label = if (occ.isPaid && paidTx != null) s.t("Tanggal bayar", "Paid date") else s.t("Ubah jatuh tempo", "Override due date"),
                value = if (occ.isPaid && paidTx != null) paidTx.d else occ.dueDate,
                onValueChange = { newDate ->
                    if (occ.isPaid && paidTx != null) onUpdatePaidTxDate(paidTx.id, newDate, paidTx)
                    else onUpdateField(ob.id, occ.ym, newDate, null, null, null, null)
                },
            )
            if (!occ.isPaid && ob.k == "tagihan") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RupiahTextField(overrideAmt, { overrideAmt = it }, s.t("Nominal bulan ini", "Amount this month"), Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            val v = FinanceCalculator.parseRupiah(overrideAmt)
                            if (v > 0L) onUpdateField(ob.id, occ.ym, null, v, null, null, null)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(s.t("Ubah", "Set")) }
                }
            }
            WangiDropdown(
                label = s.t("Metode bayar", "Payment method"),
                options = listOf("" to s.t("Belum dipilih", "None")) + WangiDefaults.PAYMENT_METHODS.map { it to s.viaLabel(it) },
                selected = occ.effectiveVia,
                onSelected = { onUpdateField(ob.id, occ.ym, null, null, it, null, null) },
            )
            if (data.accounts.isNotEmpty()) {
                WangiDropdown(
                    label = s.t("Dari dompet", "From wallet"),
                    options = listOf("" to s.t("Tanpa dompet", "No wallet")) + data.accounts.map { it.id to it.name },
                    selected = occ.effectiveAc,
                    onSelected = { onUpdateField(ob.id, occ.ym, null, null, null, it, null) },
                )
            }
            OutlinedTextField(
                value = monthNote,
                onValueChange = { monthNote = it },
                label = { Text(s.t("Catatan bulan ini", "Note for this month")) },
                trailingIcon = {
                    TextButton(onClick = { onUpdateField(ob.id, occ.ym, null, null, null, null, monthNote.trim()) }) {
                        Text(s.t("OK", "OK"), color = colors.accent)
                    }
                },
                singleLine = true,
                colors = wangiFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (occ.isPaid) {
            OutlinedButton(onClick = onUnpay, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.t("Batalin lunas", "Undo payment"), color = colors.muted)
            }
        } else {
            Button(
                onClick = onPay,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.t("Tandai lunas", "Mark as paid"))
            }
        }
    }
}
