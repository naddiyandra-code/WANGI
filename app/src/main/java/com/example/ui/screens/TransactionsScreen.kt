package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.ReceiptScanner
import com.example.data.RecurringRule
import com.example.data.TransactionItem
import kotlinx.coroutines.launch
import com.example.data.WangiDefaults
import com.example.data.WangiStrings
import com.example.ui.TxFilter
import com.example.ui.components.BadgeChip
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.DatePickerField
import com.example.ui.components.ExpandableWangiCard
import com.example.ui.components.RupiahTextField
import com.example.ui.components.TimePickerField
import com.example.ui.components.WangiCard
import com.example.ui.components.WangiDropdown
import com.example.ui.components.wangiFieldColors
import com.example.ui.theme.WangiTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionsScreen(
    data: FinanceData,
    from: String,
    to: String,
    filter: TxFilter,
    hideBalance: Boolean,
    s: WangiStrings,
    onFilterChange: (TxFilter) -> Unit,
    onQuickAdd: (TransactionItem) -> Unit,
    onEditTx: (TransactionItem) -> Unit,
    onDeleteTx: (TransactionItem) -> Unit,
    onAssignAccount: (String, String) -> Unit,
    onAssignAllUnassigned: (String) -> Unit,
    onAutoMatchByVia: () -> Unit,
    onDeleteAllManual: () -> Unit,
    onSaveRecurring: (String?, String, String, Long, Long, String, String, String, String) -> Unit,
    onDeleteRecurring: (RecurringRule) -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    val colors = WangiTheme.colors
    val fmt: (Long) -> String = { FinanceCalculator.formatRupiah(it, hideBalance) }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    LaunchedEffect(isScrolling) { onScrollChanged(isScrolling) }

    val quickSuggestions = remember(data) { FinanceCalculator.quickAddSuggestions(data) }
    val unassigned = remember(data) { data.transactions.filter { !data.hasAccount(it.ac) } }
    val matchCount = remember(data) { FinanceCalculator.matchByVia(data).size }
    var bulkAccId by remember(data.accounts) { mutableStateOf(data.accounts.firstOrNull()?.id.orEmpty()) }
    var showDeleteManualConfirm by remember { mutableStateOf(false) }

    // Recurring form state
    var rcType by remember { mutableStateOf("in") }
    var rcName by remember { mutableStateOf("") }
    var rcAmount by remember { mutableStateOf("") }
    var rcDay by remember { mutableStateOf("25") }
    var rcStart by remember { mutableStateOf(FinanceCalculator.todayStr().take(7)) }
    var rcCat by remember { mutableStateOf("Gaji") }
    var rcVia by remember { mutableStateOf("") }
    var rcAcc by remember(data.accounts) { mutableStateOf(data.accounts.firstOrNull()?.id.orEmpty()) }

    val periodTxs = remember(data, from, to, filter) {
        val q = filter.query.trim().lowercase(Locale.ROOT)
        data.transactions
            .filter { it.d >= from && it.d <= to }
            .filter { tx ->
                val okType = filter.type.isBlank() || tx.t == filter.type
                val okCat = filter.category.isBlank() || tx.c == filter.category
                val okVia = filter.via.isBlank() || tx.via == filter.via
                val okAcc = when (filter.accountId) {
                    "" -> true
                    "__none__" -> !data.hasAccount(tx.ac)
                    else -> tx.ac == filter.accountId
                }
                val okDay = filter.dayOfMonth.isBlank() || (tx.d.takeLast(2).toIntOrNull()?.toString() == filter.dayOfMonth)
                val okQ = q.isBlank() || tx.n.lowercase(Locale.ROOT).contains(q) ||
                    tx.c.lowercase(Locale.ROOT).contains(q) || tx.via.lowercase(Locale.ROOT).contains(q)
                okType && okCat && okVia && okAcc && okDay && okQ
            }
            .sortedWith(compareByDescending<TransactionItem> { it.d }.thenByDescending { it.h })
    }
    val groupedByDay = remember(periodTxs) { periodTxs.groupBy { it.d } }
    val allCategories = remember(data) { (WangiDefaults.CATEGORIES + data.transactions.map { it.c }).distinct().sorted() }
    val allVias = remember(data) { (WangiDefaults.PAYMENT_METHODS + data.transactions.map { it.via }).filter { it.isNotBlank() }.distinct().sorted() }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().testTag("transactions_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick-add suggestions
        if (quickSuggestions.isNotEmpty()) {
            item(key = "quick_add") {
                WangiCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text(s.t("Catat kilat", "Quick log"), style = MaterialTheme.typography.titleSmall, color = colors.text)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickSuggestions.forEach { sug ->
                            Surface(
                                onClick = { onQuickAdd(sug) },
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceAlt,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(sug.n.ifBlank { s.categoryLabel(sug.c) }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = colors.text)
                                    Text(fmt(sug.a), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (sug.t == "in") colors.income else colors.expense)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recurring transactions CRUD
        item(key = "recurring_card") {
            ExpandableWangiCard(
                title = s.t("Transaksi rutin (${data.recurring.size})", "Recurring (${data.recurring.size})"),
                subtitle = s.t("Auto-catat tiap bulan (gaji, uang saku, langganan)", "Auto-logged monthly (paycheck, subs)"),
            ) {
                data.recurring.forEach { rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.n, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.text)
                            Text(
                                text = "${if (rule.t == "in") s.t("Masuk", "In") else s.t("Keluar", "Out")} · ${s.t("Tgl", "Day")} ${rule.day} · ${fmt(rule.a)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                        IconButton(onClick = { onDeleteRecurring(rule) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.expense)
                        }
                    }
                }
                HorizontalDivider(color = colors.border)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = rcType == "in", onClick = { rcType = "in" }, label = { Text(s.t("Masuk", "Income")) })
                    FilterChip(selected = rcType == "out", onClick = { rcType = "out" }, label = { Text(s.t("Keluar", "Expense")) })
                }
                OutlinedTextField(
                    value = rcName,
                    onValueChange = { rcName = it },
                    label = { Text(s.t("Nama (contoh: Gaji, Spotify, Netflix)", "Name (e.g. Paycheck, Spotify)")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RupiahTextField(rcAmount, { rcAmount = it }, s.t("Nominal", "Amount"), Modifier.weight(1.3f))
                    OutlinedTextField(
                        value = rcDay,
                        onValueChange = { rcDay = it.filter(Char::isDigit).take(2) },
                        label = { Text(s.t("Tgl (1–31)", "Day (1–31)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = wangiFieldColors(),
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WangiDropdown(s.t("Kategori", "Category"), WangiDefaults.CATEGORIES.map { it to s.categoryLabel(it) }, rcCat, { rcCat = it }, Modifier.weight(1f))
                    if (data.accounts.isNotEmpty()) {
                        WangiDropdown(s.t("Dompet", "Wallet"), listOf("" to s.t("Belum dipilih", "None")) + data.accounts.map { it.id to it.name }, rcAcc, { rcAcc = it }, Modifier.weight(1f))
                    }
                }
                Button(
                    onClick = {
                        val amt = FinanceCalculator.parseRupiah(rcAmount)
                        val day = (rcDay.toLongOrNull() ?: 1L).coerceIn(1L, 31L)
                        if (rcName.isNotBlank() && amt > 0L) {
                            onSaveRecurring(null, rcType, rcName.trim(), amt, day, rcStart, rcCat, rcVia, rcAcc)
                            rcName = ""
                            rcAmount = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.t("Tambah rutin", "Add recurring"))
                }
            }
        }

        // Unassigned account bulk banner
        if (unassigned.isNotEmpty() && data.accounts.isNotEmpty()) {
            item(key = "unassigned_banner") {
                WangiCard(containerColor = colors.warningContainer, borderColor = colors.warning.copy(alpha = 0.35f)) {
                    Text(
                        text = s.t("${unassigned.size} catatan belum masuk dompet nih", "${unassigned.size} entries aren't linked to a wallet"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        WangiDropdown(
                            label = s.t("Masukin semua ke", "Assign all to"),
                            options = data.accounts.map { it.id to it.name },
                            selected = bulkAccId,
                            onSelected = { bulkAccId = it },
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { if (bulkAccId.isNotBlank()) onAssignAllUnassigned(bulkAccId) },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                        ) {
                            Text(s.t("Gas", "Apply"))
                        }
                    }
                    if (matchCount > 0) {
                        OutlinedButton(onClick = onAutoMatchByVia, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.t("Cocokin otomatis $matchCount dari metode bayar", "Auto-match $matchCount from method"))
                        }
                    }
                }
            }
        }

        // Search & Filter card
        item(key = "tx_filters") {
            WangiCard {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { onFilterChange(filter.copy(query = it)) },
                    placeholder = { Text(s.t("Cari jajan, kategori, metode...", "Search spend, category, method...")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filter.query.isNotBlank()) {
                            IconButton(onClick = { onFilterChange(filter.copy(query = "")) }) {
                                Icon(Icons.Rounded.Clear, contentDescription = s.t("Hapus", "Clear"))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("tx_search_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to s.t("Semua", "All"), "out" to s.t("Keluar", "Out"), "in" to s.t("Masuk", "In")).forEach { (k, label) ->
                        FilterChip(
                            selected = filter.type == k,
                            onClick = { onFilterChange(filter.copy(type = k)) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accent.copy(alpha = 0.16f),
                                selectedLabelColor = colors.accent,
                            ),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WangiDropdown(
                        label = s.t("Kategori", "Category"),
                        options = listOf("" to s.t("Semua", "All")) + allCategories.map { it to s.categoryLabel(it) },
                        selected = filter.category,
                        onSelected = { onFilterChange(filter.copy(category = it)) },
                        modifier = Modifier.weight(1f),
                    )
                    WangiDropdown(
                        label = "Via",
                        options = listOf("" to s.t("Semua", "All")) + allVias.map { it to s.viaLabel(it) },
                        selected = filter.via,
                        onSelected = { onFilterChange(filter.copy(via = it)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (data.accounts.isNotEmpty() || filter.isActive) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (data.accounts.isNotEmpty()) {
                            WangiDropdown(
                                label = s.t("Dompet", "Wallet"),
                                options = listOf("" to s.t("Semua", "All"), "__none__" to s.t("Belum masuk dompet", "No wallet")) + data.accounts.map { it.id to it.name },
                                selected = filter.accountId,
                                onSelected = { onFilterChange(filter.copy(accountId = it)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (filter.isActive) {
                            TextButton(
                                onClick = { onFilterChange(TxFilter()) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(s.t("Reset", "Reset"), color = colors.expense)
                            }
                        }
                    }
                }
            }
        }

        // Day-grouped transaction list
        if (groupedByDay.isEmpty()) {
            item(key = "tx_empty") {
                WangiCard {
                    Text(
                        text = s.t("Belum ada catatan yang cocok nih di periode ini.", "Nothing matches here yet for this period."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
            }
        } else {
            groupedByDay.forEach { (date, items) ->
                val dayOut = items.filter { FinanceCalculator.isExpenseTx(it) }.sumOf { it.a }
                item(key = "hdr_$date") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(FinanceCalculator.formatDateShort(date, s.lang), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.text)
                        if (dayOut > 0L) {
                            Text(
                                text = "${s.t("Keluar", "Out")}: ${fmt(dayOut)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.expense,
                            )
                        }
                    }
                }
                items(items, key = { "tx_${it.id}" }) { tx ->
                    WangiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = tx.n.ifBlank { s.categoryLabel(tx.c) },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.text,
                                    )
                                    if (tx.ob.isNotBlank()) BadgeChip(s.t("liabilitas", "liability"), colors.warning, colors.warningContainer)
                                    if (tx.pi.isNotBlank()) BadgeChip(s.t("piutang", "receivable"), colors.income, colors.incomeContainer)
                                    if (tx.rc.isNotBlank()) BadgeChip(s.t("rutin", "recurring"), colors.accent, colors.surfaceAlt)
                                }
                                val accLabel = data.accountName(tx.ac).ifBlank { s.t("Belum masuk dompet", "No wallet") }
                                Text(
                                    text = listOf(s.categoryLabel(tx.c), s.viaLabel(tx.via), accLabel, tx.h).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                            Text(
                                text = (if (tx.t == "in") "+" else "−") + fmt(tx.a),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (tx.t == "in") colors.income else colors.expense,
                            )
                        }
                        if (!data.hasAccount(tx.ac) && data.accounts.isNotEmpty()) {
                            WangiDropdown(
                                label = s.t("Pilih dompet", "Assign wallet"),
                                options = listOf("" to s.t("Pilih dompet...", "Select wallet...")) + data.accounts.map { it.id to it.name },
                                selected = "",
                                onSelected = { if (it.isNotBlank()) onAssignAccount(tx.id, it) },
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { onEditTx(tx) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah", "Edit"), tint = colors.muted)
                            }
                            IconButton(onClick = { onDeleteTx(tx) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus", "Delete"), tint = colors.expense)
                            }
                        }
                    }
                }
            }
            item(key = "delete_manual_btn") {
                TextButton(
                    onClick = { showDeleteManualConfirm = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(s.t("Hapus semua catatan manual", "Delete all manual entries"), color = colors.expense)
                }
            }
        }
    }

    if (showDeleteManualConfirm) {
        ConfirmDialog(
            title = s.t("Hapus semua catatan manual?", "Delete all manual entries?"),
            message = s.t(
                "Cuma catatan yang kamu input manual yang dihapus. Bayaran tagihan, tabungan, sama piutang tetap aman kok.",
                "Only manually logged entries will be deleted. Bills, savings, and receivables stay safe.",
            ),
            confirmText = s.t("Gas hapus", "Delete all"),
            cancelText = s.t("Gajadi", "Cancel"),
            onConfirm = onDeleteAllManual,
            onDismiss = { showDeleteManualConfirm = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionFormSheet(
    existing: TransactionItem?,
    data: FinanceData,
    s: WangiStrings,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, String, Long, String, String, String) -> Unit,
) {
    val colors = WangiTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(existing) { mutableStateOf(existing?.t ?: "out") }
    var date by remember(existing) { mutableStateOf(existing?.d ?: FinanceCalculator.todayStr()) }
    var time by remember(existing) { mutableStateOf(existing?.h?.ifBlank { FinanceCalculator.nowTimeStr() } ?: FinanceCalculator.nowTimeStr()) }
    var category by remember(existing) { mutableStateOf(existing?.c ?: "Makan") }
    var customCat by remember { mutableStateOf("") }
    var amount by remember(existing) { mutableStateOf(existing?.let { FinanceCalculator.formatInputThousands(it.a.toString()) }.orEmpty()) }
    var note by remember(existing) { mutableStateOf(existing?.n.orEmpty()) }
    var via by remember(existing) { mutableStateOf(existing?.via.orEmpty()) }
    var accountId by remember(existing, data.accounts) {
        mutableStateOf(existing?.ac ?: data.accounts.firstOrNull()?.id.orEmpty())
    }

    var isScanning by remember { mutableStateOf(false) }
    var scanStatus by remember { mutableStateOf<String?>(null) }
    var scanIsError by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun handleReceiptUri(uri: Uri) {
        isScanning = true
        scanStatus = null
        scanIsError = false
        scope.launch {
            val result = ReceiptScanner.scanReceiptUri(context, uri)
            isScanning = false
            result.onSuccess { parsed ->
                val detectedParts = mutableListOf<String>()
                if (parsed.amount != null && parsed.amount > 0L) {
                    type = "out"
                    amount = FinanceCalculator.formatInputThousands(parsed.amount.toString())
                    detectedParts += FinanceCalculator.formatRupiah(parsed.amount)
                }
                if (!parsed.date.isNullOrBlank()) {
                    date = parsed.date
                    detectedParts += parsed.date
                }
                if (!parsed.time.isNullOrBlank()) {
                    time = parsed.time
                }
                if (!parsed.merchant.isNullOrBlank()) {
                    note = parsed.merchant
                    detectedParts += parsed.merchant
                }
                if (!parsed.category.isNullOrBlank()) {
                    category = parsed.category
                }
                if (!parsed.via.isNullOrBlank()) {
                    via = parsed.via
                }
                if (detectedParts.isNotEmpty()) {
                    scanIsError = false
                    scanStatus = s.t(
                        "Struk kebaca: ${detectedParts.joinToString(" • ")}. Cek ulang sebelum simpan ya!",
                        "Detected: ${detectedParts.joinToString(" • ")}. Review before saving!",
                    )
                } else {
                    scanIsError = true
                    scanStatus = s.t(
                        "Teks struk kurang jelas nih. Coba foto lebih dekat & terang ya.",
                        "Couldn't clearly read the receipt. Try a closer, brighter photo.",
                    )
                }
            }.onFailure {
                scanIsError = true
                scanStatus = s.t(
                    "Gagal baca foto struk. Coba ulangi atau pilih foto lain ya.",
                    "Failed to scan the receipt image. Try again or pick another photo.",
                )
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) handleReceiptUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            handleReceiptUri(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            runCatching { ReceiptScanner.createCameraOutputUri(context) }
                .onSuccess { uri ->
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                }
                .onFailure {
                    scanIsError = true
                    scanStatus = s.t("Gagal membuka kamera.", "Could not open camera.")
                }
        } else {
            scanIsError = true
            scanStatus = s.t(
                "Izin kamera belum diberikan — kamu masih bisa pilih dari Galeri.",
                "Camera permission denied — you can still pick from Gallery.",
            )
        }
    }

    val catOptions = remember(data) {
        (WangiDefaults.CATEGORIES + data.transactions.map { it.c }).distinct() + listOf("__custom__")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (existing != null) s.t("Edit transaksi", "Edit entry") else s.t("Catat transaksi baru", "Log something new"),
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )

            // Offline Receipt Scanner Card (ML Kit on-device OCR)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceAlt,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.t("Scan Struk (Offline)", "Scan Receipt (Offline)"),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text,
                            )
                            Text(
                                text = s.t(
                                    "Auto-isi nominal, tanggal, toko & kategori langsung di HP",
                                    "Auto-fill amount, date, store & category on-device",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    runCatching { ReceiptScanner.createCameraOutputUri(context) }
                                        .onSuccess { uri ->
                                            pendingCameraUri = uri
                                            cameraLauncher.launch(uri)
                                        }
                                        .onFailure {
                                            scanIsError = true
                                            scanStatus = s.t("Gagal membuka kamera.", "Could not open camera.")
                                        }
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            enabled = !isScanning,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_receipt_camera_button"),
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.t("Kamera", "Camera"))
                        }

                        OutlinedButton(
                            onClick = {
                                galleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            enabled = !isScanning,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_receipt_gallery_button"),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.t("Galeri", "Gallery"))
                        }
                    }

                    if (isScanning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                            Text(
                                text = s.t("Lagi baca struk...", "Reading receipt..."),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                    } else if (!scanStatus.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (scanIsError) colors.expenseContainer else colors.incomeContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = scanStatus.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (scanIsError) colors.expense else colors.income,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = type == "out",
                    onClick = { type = "out" },
                    label = { Text(s.t("Keluar", "Spent")) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.expenseContainer,
                        selectedLabelColor = colors.expense,
                    ),
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = type == "in",
                    onClick = { type = "in" },
                    label = { Text(s.t("Masuk", "Earned")) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.incomeContainer,
                        selectedLabelColor = colors.income,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
            RupiahTextField(
                value = amount,
                onValueChange = { amount = it },
                label = s.t("Nominal", "Amount"),
                modifier = Modifier.testTag("tx_amount_input"),
            )
            WangiDropdown(
                label = s.t("Kategori", "Category"),
                options = catOptions.map { it to if (it == "__custom__") s.t("+ Kategori baru...", "+ New category...") else s.categoryLabel(it) },
                selected = category,
                onSelected = { category = it },
            )
            if (category == "__custom__") {
                OutlinedTextField(
                    value = customCat,
                    onValueChange = { customCat = it },
                    label = { Text(s.t("Nama kategori baru", "New category name")) },
                    singleLine = true,
                    colors = wangiFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DatePickerField(s.t("Tanggal", "Date"), date, { date = it }, Modifier.weight(1f))
                TimePickerField(s.t("Jam", "Time"), time, { time = it }, Modifier.weight(0.75f))
            }
            WangiDropdown(
                label = s.t("Metode bayar (Via)", "Payment method (Via)"),
                options = listOf("" to s.t("Belum dipilih", "Not picked")) + WangiDefaults.PAYMENT_METHODS.map { it to s.viaLabel(it) },
                selected = via,
                onSelected = { via = it },
            )
            if (data.accounts.isNotEmpty()) {
                WangiDropdown(
                    label = s.t("Dompet", "Wallet"),
                    options = listOf("" to s.t("Tanpa dompet", "No wallet")) + data.accounts.map { it.id to it.name },
                    selected = accountId,
                    onSelected = { accountId = it },
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(s.t("Catatan (opsional)", "Note (optional)")) },
                singleLine = true,
                colors = wangiFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val amt = FinanceCalculator.parseRupiah(amount)
                    val finalCat = if (category == "__custom__") customCat.trim().ifBlank { "Lainnya" } else category
                    if (amt > 0L) {
                        onSave(existing?.id, date, time, type, finalCat, amt, note.trim(), via, accountId)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("tx_save_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (existing != null) s.t("Simpan update", "Save update") else s.t("Gas simpan", "Save it"))
            }
        }
    }
}
