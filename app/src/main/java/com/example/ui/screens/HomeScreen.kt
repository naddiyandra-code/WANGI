package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountItem
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.WangiDefaults
import com.example.data.WangiStrings
import com.example.ui.components.AmountInputDialog
import com.example.ui.components.BadgeChip
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.ExpandableWangiCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.RupiahTextField
import com.example.ui.components.StatusTag
import com.example.ui.components.WangiCard
import com.example.ui.components.WangiDropdown
import com.example.ui.components.WangiProgressBar
import com.example.ui.components.wangiFieldColors
import com.example.ui.theme.WangiTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    data: FinanceData,
    from: String,
    to: String,
    selectedDay: Int?,
    hideBalance: Boolean,
    s: WangiStrings,
    onSelectDay: (Int?) -> Unit,
    onJumpToDay: (Int) -> Unit,
    onDedupeLiabilities: () -> Unit,
    onAdjustPrevBalance: (AccountItem, Long) -> Unit,
    onUpdateAllocPcts: (Long, Long, Long) -> Unit,
    onSaveBudget: (String, Long) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onScrollChanged: (Boolean) -> Unit,
) {
    val colors = WangiTheme.colors
    val today = remember { FinanceCalculator.todayStr() }
    val calc = remember(data, from, to, today) { FinanceCalculator.calculatePeriod(data, from, to, today) }
    val reminders = remember(data, today) { FinanceCalculator.buildReminders(data, today) }
    val dupCount = remember(data.liabilities) { FinanceCalculator.duplicateLiabilityCount(data.liabilities) }
    val trendPair = remember(data, today) { FinanceCalculator.last6MonthsTrend(data, today) }
    val allocPair = remember(data, calc) { FinanceCalculator.calculateAllocations(data, calc) }

    val fmt: (Long) -> String = { FinanceCalculator.formatRupiah(it, hideBalance) }
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    LaunchedEffect(isScrolling) { onScrollChanged(isScrolling) }

    var showHeroBreakdown by remember { mutableStateOf(false) }
    var editingPrevAccount by remember { mutableStateOf<Pair<AccountItem, Long>?>(null) }
    var showDedupeConfirm by remember { mutableStateOf(false) }

    // Backup reminder check (>= 14 days)
    val backupDaysAgo = remember(data.settings.bk, today) {
        if (data.settings.bk.length == 10) FinanceCalculator.daysBetween(data.settings.bk, today) else null
    }
    val showBackupReminder = (data.transactions.isNotEmpty() || data.liabilities.isNotEmpty()) &&
        (backupDaysAgo == null || backupDaysAgo >= 14)

    // Daily spending map 1..31
    val dayTotals = remember(calc.tm) {
        val map = IntArray(32).map { 0L }.toMutableList()
        calc.tm.filter { FinanceCalculator.isExpenseTx(it) }.forEach { tx ->
            val d = tx.d.takeLast(2).toIntOrNull()
            if (d != null && d in 1..31) map[d] += tx.a
        }
        map
    }
    val activeDays = remember(dayTotals) {
        (1..31).filter { dayTotals[it] > 0L }
    }
    val topDays = remember(dayTotals) {
        (1..31).filter { dayTotals[it] > 0L }.sortedByDescending { dayTotals[it] }.take(5)
    }

    // 7-day rolling spend comparison
    val last7Start = remember(today) { FinanceCalculator.addDays(today, -6) }
    val prev7Start = remember(today) { FinanceCalculator.addDays(today, -13) }
    val prev7End = remember(today) { FinanceCalculator.addDays(today, -7) }
    val last7Spent = remember(data, last7Start, today) {
        FinanceCalculator.spentInRange(data, last7Start, today).sumOf { it.a }
    }
    val prev7Spent = remember(data, prev7Start, prev7End) {
        FinanceCalculator.spentInRange(data, prev7Start, prev7End).sumOf { it.a }
    }

    // Category & via totals in period
    val catTotals = remember(calc.tm) {
        calc.tm.filter { FinanceCalculator.isExpenseTx(it) }
            .groupBy { it.c }
            .mapValues { (_, list) -> list.sumOf { it.a } }
            .entries.sortedByDescending { it.value }
    }
    val viaTotals = remember(calc.tm) {
        calc.tm.filter { FinanceCalculator.isExpenseTx(it) }
            .groupBy { it.via }
            .mapValues { (_, list) -> list.sumOf { it.a } }
            .entries.sortedByDescending { it.value }
    }

    // Edit allocation percents state
    var showAllocEdit by remember { mutableStateOf(false) }
    var pctMInput by remember(data.settings.pctM) { mutableStateOf(data.settings.pctM.toString()) }
    var pctHInput by remember(data.settings.pctH) { mutableStateOf(data.settings.pctH.toString()) }
    var pctDInput by remember(data.settings.pctD) { mutableStateOf(data.settings.pctD.toString()) }

    // Budget form state
    var budCat by remember { mutableStateOf(WangiDefaults.CATEGORIES.first()) }
    var budLimit by remember { mutableStateOf("") }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Duplicate liability warning banner
        if (dupCount > 0) {
            item(key = "dup_banner") {
                WangiCard(
                    containerColor = colors.warningContainer,
                    borderColor = colors.warning.copy(alpha = 0.4f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.warning)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.t("Waduh, ada $dupCount tagihan dobel", "$dupCount duplicate bills spotted"),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text,
                            )
                            Text(
                                text = s.t("Rapihin yuk biar hitungannya nggak dobel.", "Merge them so the math stays clean."),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showDedupeConfirm = true },
                        modifier = Modifier.testTag("home_dedupe_button"),
                    ) {
                        Text(s.t("Rapihin sekarang", "Clean up now"), color = colors.warning)
                    }
                }
            }
        }

        // Reminders card
        if (reminders.isNotEmpty() || showBackupReminder) {
            item(key = "reminders_card") {
                WangiCard(
                    containerColor = colors.warningContainer,
                    borderColor = colors.warning.copy(alpha = 0.3f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.warning, modifier = Modifier.size(18.dp))
                        Text(
                            text = s.t("Heads up! 7 hari ke depan", "Heads up! Next 7 days"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text,
                        )
                    }
                    reminders.forEach { r ->
                        val dueBadge = when {
                            r.daysUntil < 0 -> s.t("Telat ${abs(r.daysUntil)} hr", "${abs(r.daysUntil)}d overdue")
                            r.daysUntil == 0 -> s.t("Hari ini banget!", "Due today!")
                            else -> s.t("${r.daysUntil} hr lagi", "in ${r.daysUntil}d")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(r.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.text)
                                    BadgeChip(
                                        text = if (r.isReceivable) s.t("Piutang", "Receivable") else s.liabilityLabel(r.group),
                                        color = if (r.isReceivable) colors.income else colors.warning,
                                        containerColor = colors.card,
                                    )
                                    if (r.extraUnpaidCount > 0) {
                                        BadgeChip("+${r.extraUnpaidCount}", color = colors.expense, containerColor = colors.expenseContainer)
                                    }
                                }
                                Text(
                                    text = "$dueBadge · ${FinanceCalculator.formatDateShort(r.dueDate, s.lang)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (r.daysUntil < 0) colors.expense else colors.muted,
                                )
                            }
                            Text(
                                text = fmt(r.amount),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (r.isReceivable) colors.income else colors.expense,
                            )
                        }
                    }
                    if (showBackupReminder) {
                        if (reminders.isNotEmpty()) HorizontalDivider(color = colors.warning.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (backupDaysAgo == null) {
                                    s.t("Belum pernah backup JSON nih, yuk amankan.", "No JSON backup yet — let's save one.")
                                } else {
                                    s.t("Backup terakhir $backupDaysAgo hari lalu nih.", "Last backup was $backupDaysAgo days ago.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(s.t("Backup yuk", "Back up"), color = colors.accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Hero card: Dana tersedia setelah liabilitas
        item(key = "hero_card") {
            val isNegative = calc.sisa < 0L
            val heroBg = if (isNegative) colors.heroExpense else colors.card
            val safeDaily = when {
                calc.left != null && calc.left > 0 -> max(calc.sisa, 0L) / calc.left
                calc.days > 0 -> max(calc.sisa, 0L) / calc.days
                else -> 0L
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = heroBg,
                border = BorderStroke(1.dp, if (isNegative) colors.expense.copy(alpha = 0.35f) else colors.border),
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = s.t("Sisa duit aman buat dipakai", "Safe cash after bills"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                    Text(
                        text = fmt(calc.sisa),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isNegative) colors.expense else colors.text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusTag(
                            text = if (calc.left != null) {
                                s.t("Jatah aman/hr: ${fmt(safeDaily)} (${calc.left} hr lagi)", "Safe/day: ${fmt(safeDaily)} (${calc.left}d left)")
                            } else {
                                s.t("Rata-rata/hr: ${fmt(safeDaily)}", "Daily avg: ${fmt(safeDaily)}")
                            },
                            color = if (isNegative) colors.expense else colors.income,
                            containerColor = if (isNegative) colors.expenseContainer else colors.incomeContainer,
                        )
                    }

                    // Expandable real ledger breakdown (nyata)
                    if (calc.nyata != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showHeroBreakdown = !showHeroBreakdown }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = s.t("Kepoin rincian saldo real", "Peek real balance breakdown"),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.accent,
                            )
                            Icon(
                                imageVector = if (showHeroBreakdown) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        }
                        AnimatedVisibility(visible = showHeroBreakdown) {
                            val nyata = calc.nyata
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                KeyValueRow(s.t("Sisa bulan lalu", "Carry-over balance"), fmt(nyata.awal))
                                KeyValueRow(s.t("Duit masuk", "Money in"), fmt(nyata.mi), valueColor = colors.income)
                                KeyValueRow(s.t("Duit keluar", "Money out"), fmt(nyata.ko), valueColor = colors.expense)
                                if (nyata.ad != 0L) KeyValueRow(s.t("Penyesuaian", "Adjustments"), fmt(nyata.ad))
                                if (nyata.pd != 0L) KeyValueRow(s.t("Transfer", "Transfers"), fmt(nyata.pd))
                                KeyValueRow(s.t("Saldo real sekarang", "Actual balance now"), fmt(nyata.saldo), bold = true)
                                KeyValueRow(s.t("Tagihan belum lunas", "Unpaid bills"), fmt(calc.pend), valueColor = colors.warning)
                                if (nyata.unassignedCount > 0) {
                                    Text(
                                        text = s.t("${nyata.unassignedCount} catatan belum masuk dompet nih.", "${nyata.unassignedCount} entries have no wallet yet."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.warning,
                                    )
                                }
                                HorizontalDivider(color = colors.border)
                                Text(
                                    text = s.t("Sisa bulan lalu per dompet (tap buat edit):", "Carry-over per wallet (tap to edit):"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                                data.accounts.forEach { acc ->
                                    val aw = FinanceCalculator.accountFlow(data, acc.id, from, to).aw
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { editingPrevAccount = acc to aw }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(acc.name, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(fmt(aw), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.text)
                                            Icon(Icons.Rounded.Edit, contentDescription = s.t("Ubah", "Edit"), tint = colors.accent, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3-column summary cards
        item(key = "summary_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryMiniCard(
                    label = s.t("Masuk", "Money in"),
                    value = fmt(calc.inc),
                    valueColor = colors.income,
                    modifier = Modifier.weight(1f),
                )
                SummaryMiniCard(
                    label = s.t("Keluar", "Spent"),
                    value = fmt(calc.out),
                    valueColor = colors.expense,
                    modifier = Modifier.weight(1f),
                )
                SummaryMiniCard(
                    label = s.t("Belum lunas", "Unpaid"),
                    value = fmt(calc.pend),
                    valueColor = colors.warning,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 7-day rolling spend comparison
        item(key = "jajan_7d") {
            val diff = last7Spent - prev7Spent
            val pct = if (prev7Spent > 0) ((diff * 100) / prev7Spent).toInt() else null
            WangiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.t("Jajan 7 hari terakhir", "Last 7 days spending"), style = MaterialTheme.typography.titleSmall, color = colors.text)
                        Text(
                            text = "${FinanceCalculator.formatDateShort(last7Start, s.lang)} – ${FinanceCalculator.formatDateShort(today, s.lang)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    Text(
                        text = fmt(last7Spent),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.expense,
                    )
                }
                Text(
                    text = when {
                        prev7Spent == 0L && last7Spent == 0L -> s.t("Wah hemat! Belum ada jajan 14 hari ini.", "Zero spends in the last 14 days!")
                        prev7Spent == 0L -> s.t("7 hari sebelumnya: Rp0", "Previous 7 days: Rp0")
                        diff > 0 -> s.t("Naik ${fmt(diff)} (${pct ?: 0}%) dibanding minggu lalu (${fmt(prev7Spent)})", "Up ${fmt(diff)} (${pct ?: 0}%) vs prior 7 days (${fmt(prev7Spent)})")
                        diff < 0 -> s.t("Turun ${fmt(abs(diff))} (${abs(pct ?: 0)}%) dari minggu lalu, mantap!", "Down ${fmt(abs(diff))} (${abs(pct ?: 0)}%) vs prior 7 days, nice!")
                        else -> s.t("Sama persis kayak minggu lalu (${fmt(prev7Spent)})", "Same as previous 7 days (${fmt(prev7Spent)})")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (diff > 0 && prev7Spent > 0) colors.expense else if (diff < 0) colors.income else colors.muted,
                )
            }
        }

        // Collapsible: Pengeluaran per tanggal
        item(key = "daily_chart") {
            ExpandableWangiCard(
                title = s.t("Pola jajan per tanggal", "Spending by day"),
                subtitle = s.t("Tap batang atau chip buat intip detailnya", "Tap a bar or chip for day details"),
                initiallyExpanded = true,
            ) {
                val maxDayVal = dayTotals.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                val accentColor = colors.accent
                val expenseColor = colors.expense
                val trackColor = colors.surfaceAlt
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    (1..31).forEach { day ->
                        val v = dayTotals[day]
                        val ratio = if (v > 0L) (v.toFloat() / maxDayVal.toFloat()).coerceIn(0.08f, 1f) else 0f
                        val isSel = selectedDay == day
                        Column(
                            modifier = Modifier
                                .width(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectDay(if (isSel) null else day) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(78.dp)
                                    .width(14.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(trackColor),
                                )
                                if (v > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((78f * ratio).dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isSel) accentColor else expenseColor),
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = day.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) accentColor else colors.muted,
                            )
                        }
                    }
                }
                if (topDays.isNotEmpty()) {
                    Text(
                        text = s.t("Tanggal paling boros:", "Biggest spend days:"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        topDays.forEach { d ->
                            val isSel = selectedDay == d
                            FilterChip(
                                selected = isSel,
                                onClick = { onSelectDay(if (isSel) null else d) },
                                label = { Text("${s.t("Tgl", "Day")} $d · ${FinanceCalculator.formatShortMoney(dayTotals[d], s.lang, hideBalance)}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accent.copy(alpha = 0.16f),
                                    selectedLabelColor = colors.accent,
                                ),
                            )
                        }
                    }
                }
                if (selectedDay != null) {
                    val dayTxs = calc.tm.filter { FinanceCalculator.isExpenseTx(it) && it.d.takeLast(2).toIntOrNull() == selectedDay }
                    val daySum = dayTxs.sumOf { it.a }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceAlt,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${s.t("Tanggal", "Day")} $selectedDay (${dayTxs.size} ${s.t("catatan", "tx")})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text,
                                )
                                Text(fmt(daySum), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.expense)
                            }
                            if (dayTxs.isEmpty()) {
                                Text(s.t("Aman, nggak ada jajan di tanggal ini.", "No spends on this day!"), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                            } else {
                                val byCat = dayTxs.groupBy { it.c }.mapValues { it.value.sumOf { tx -> tx.a } }.entries.sortedByDescending { it.value }
                                byCat.forEach { (cat, sum) ->
                                    KeyValueRow(s.categoryLabel(cat), fmt(sum))
                                }
                                Text(s.t("Paling gede:", "Biggest:"), style = MaterialTheme.typography.labelSmall, color = colors.muted)
                                dayTxs.sortedByDescending { it.a }.take(3).forEach { tx ->
                                    KeyValueRow(tx.n.ifBlank { s.categoryLabel(tx.c) }, fmt(tx.a), valueColor = colors.expense)
                                }
                                TextButton(
                                    onClick = { onJumpToDay(selectedDay) },
                                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
                                ) {
                                    Text(s.t("Cek di Catat", "View in Log"), color = colors.accent)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                } else if (activeDays.isEmpty()) {
                    Text(
                        text = s.t("Belum ada jajan di periode ini, keren!", "No expenses logged this cycle yet."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }

        // Collapsible: Lihat detail (Alokasi, DTI, ringkasan utang/piutang, kategori & via)
        item(key = "detail_card") {
            val totalDebt = data.liabilities.filter { it.k == "hutang" }.sumOf { max(it.sisa, 0L) }
            val totalInstallmentRem = data.liabilities.filter { it.k == "cicilan" }.sumOf { max(it.tenor - it.paidN, 0L) * it.a }
            val totalReceivableRem = data.receivables.sumOf { FinanceCalculator.receivableRemaining(data, it) }
            val dtiBase = max(calc.gaji, 0L)
            val dti = if (dtiBase > 0L) (calc.tot.toDouble() / dtiBase.toDouble()) * 100.0 else null

            ExpandableWangiCard(
                title = s.t("Intip detailnya", "See the breakdown"),
                subtitle = s.t("Jatah makan, healing, darurat & rasio cicilan", "Food, fun, emergency splits & DTI ratio"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.t("Jatah budget harian", "Daily budget split"), style = MaterialTheme.typography.titleSmall, color = colors.text)
                    TextButton(onClick = { showAllocEdit = !showAllocEdit }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (showAllocEdit) s.t("Tutup", "Close") else s.t("Atur %", "Edit %"), color = colors.accent)
                    }
                }
                AnimatedVisibility(visible = showAllocEdit) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pctMInput,
                                onValueChange = { pctMInput = it.filter(Char::isDigit).take(3) },
                                label = { Text(s.t("Makan %", "Food %")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = wangiFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = pctHInput,
                                onValueChange = { pctHInput = it.filter(Char::isDigit).take(3) },
                                label = { Text(s.t("Healing %", "Fun %")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = wangiFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = pctDInput,
                                onValueChange = { pctDInput = it.filter(Char::isDigit).take(3) },
                                label = { Text(s.t("Darurat %", "Emerg %")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = wangiFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Button(
                            onClick = {
                                val m = (pctMInput.toLongOrNull() ?: 0L).coerceIn(0, 100)
                                val h = (pctHInput.toLongOrNull() ?: 0L).coerceIn(0, 100)
                                val d = (pctDInput.toLongOrNull() ?: 0L).coerceIn(0, 100)
                                onUpdateAllocPcts(m, h, d)
                                showAllocEdit = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        ) {
                            Text(s.t("Simpan jatah", "Save split"))
                        }
                    }
                }
                allocPair.second.forEach { row ->
                    val ratio = if (row.allocated > 0L) row.spent.toFloat() / row.allocated.toFloat() else 0f
                    val barColor = when {
                        row.remaining < 0L -> colors.expense
                        ratio >= 0.8f -> colors.warning
                        else -> colors.accent
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        KeyValueRow(
                            label = "${if (s.isEn) row.labelEn else row.labelId} (${row.percent}%)",
                            value = "${fmt(row.spent)} / ${fmt(row.allocated)}",
                            valueColor = barColor,
                        )
                        WangiProgressBar(progress = ratio, color = barColor)
                        Text(
                            text = "${s.t("Sisa", "Left")}: ${fmt(row.remaining)} · ${s.t("Jatah/hr", "Daily")}: ${fmt(row.perDay)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }

                HorizontalDivider(color = colors.border)
                Text(s.t("Rasio cicilan & tagihan (DTI)", "Debt-to-income ratio (DTI)"), style = MaterialTheme.typography.titleSmall, color = colors.text)
                KeyValueRow(s.t("Total tagihan periode ini", "Bills this cycle"), fmt(calc.tot), valueColor = colors.warning)
                if (dti != null) {
                    val dtiColor = when {
                        dti < 30.0 -> colors.income
                        dti <= 50.0 -> colors.warning
                        else -> colors.expense
                    }
                    val dtiStatus = when {
                        dti < 30.0 -> s.t("Aman banget (<30%)", "Super healthy (<30%)")
                        dti <= 50.0 -> s.t("Agak mepet (30–50%)", "A bit tight (30–50%)")
                        else -> s.t("Waspada berat (>50%)", "Heavy load (>50%)")
                    }
                    KeyValueRow(dtiStatus, "%.1f%%".format(Locale.US, dti), valueColor = dtiColor, bold = true)
                    WangiProgressBar(progress = (dti / 100.0).toFloat(), color = dtiColor)
                } else {
                    Text(
                        text = s.t("Catat pemasukan dulu biar rasio DTI-nya kelihatan.", "Log income to see your DTI ratio."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }

                HorizontalDivider(color = colors.border)
                KeyValueRow(s.t("Total sisa utang", "Remaining debt"), fmt(totalDebt), valueColor = if (totalDebt > 0) colors.expense else colors.muted)
                KeyValueRow(s.t("Total sisa cicilan", "Remaining installments"), fmt(totalInstallmentRem))
                KeyValueRow(s.t("Total sisa piutang", "Owed to you"), fmt(totalReceivableRem), valueColor = colors.income)

                if (catTotals.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    Text(s.t("Jajan per kategori", "Spending by category"), style = MaterialTheme.typography.titleSmall, color = colors.text)
                    val maxCat = catTotals.first().value.coerceAtLeast(1L)
                    catTotals.forEach { (cat, amt) ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            KeyValueRow(s.categoryLabel(cat), fmt(amt))
                            WangiProgressBar(progress = amt.toFloat() / maxCat.toFloat(), color = colors.accent, heightDp = 6)
                        }
                    }
                }
                if (viaTotals.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    Text(s.t("Jajan per metode bayar", "Spending by method"), style = MaterialTheme.typography.titleSmall, color = colors.text)
                    val maxVia = viaTotals.first().value.coerceAtLeast(1L)
                    viaTotals.forEach { (via, amt) ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            KeyValueRow(s.viaLabel(via), fmt(amt))
                            WangiProgressBar(progress = amt.toFloat() / maxVia.toFloat(), color = colors.warning, heightDp = 6)
                        }
                    }
                }
            }
        }

        // Collapsible: Anggaran per kategori
        item(key = "category_budgets") {
            ExpandableWangiCard(
                title = s.t("Limit jajan per kategori", "Category spend limits"),
                subtitle = s.t("${data.budgets.size} limit lagi aktif", "${data.budgets.size} active limits"),
            ) {
                data.budgets.forEach { bud ->
                    val spent = calc.tm.filter { FinanceCalculator.isExpenseTx(it) && it.c.equals(bud.category, ignoreCase = true) }.sumOf { it.a }
                    val ratio = if (bud.limit > 0L) spent.toFloat() / bud.limit.toFloat() else 0f
                    val color = when {
                        ratio >= 1f -> colors.expense
                        ratio >= 0.8f -> colors.warning
                        else -> colors.income
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(s.categoryLabel(bud.category), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.text)
                                if (ratio >= 1f) {
                                    BadgeChip(s.t("Udah over!", "Over limit!"), colors.expense, colors.expenseContainer)
                                } else if (ratio >= 0.8f) {
                                    BadgeChip(s.t("Hampir limit", "Almost there"), colors.warning, colors.warningContainer)
                                }
                            }
                            WangiProgressBar(progress = ratio, color = color)
                            Text("${fmt(spent)} / ${fmt(bud.limit)} (${(ratio * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                        IconButton(onClick = { onDeleteBudget(bud.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = s.t("Hapus limit", "Delete limit"), tint = colors.muted)
                        }
                    }
                }
                HorizontalDivider(color = colors.border)
                WangiDropdown(
                    label = s.t("Kategori", "Category"),
                    options = WangiDefaults.CATEGORIES.map { it to s.categoryLabel(it) },
                    selected = budCat,
                    onSelected = { budCat = it },
                )
                RupiahTextField(
                    value = budLimit,
                    onValueChange = { budLimit = it },
                    label = s.t("Limit per periode", "Limit per cycle"),
                )
                Button(
                    onClick = {
                        val lim = FinanceCalculator.parseRupiah(budLimit)
                        if (lim > 0L) {
                            onSaveBudget(budCat, lim)
                            budLimit = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.fillMaxWidth().testTag("save_budget_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.t("Simpan limit", "Save limit"))
                }
            }
        }

        // Collapsible: Tren 6 bulan
        item(key = "trend_6m") {
            val points = trendPair.first
            val rises = trendPair.second
            ExpandableWangiCard(
                title = s.t("Cek tren 6 bulan", "6-month vibe check"),
                subtitle = s.t("Masuk vs keluar selama 6 bulan terakhir", "Income vs spending over 6 months"),
            ) {
                val maxVal = points.maxOfOrNull { max(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
                val incColor = colors.income
                val expColor = colors.expense
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .padding(vertical = 8.dp),
                ) {
                    val slotW = size.width / points.size.coerceAtLeast(1)
                    val barW = (slotW * 0.28f).coerceAtMost(28f)
                    points.forEachIndexed { idx, pt ->
                        val cx = idx * slotW + slotW / 2f
                        val incH = (pt.income.toFloat() / maxVal.toFloat()) * size.height
                        val expH = (pt.expense.toFloat() / maxVal.toFloat()) * size.height
                        if (incH > 1f) {
                            drawRoundRect(
                                color = incColor,
                                topLeft = Offset(cx - barW - 2f, size.height - incH),
                                size = Size(barW, incH),
                                cornerRadius = CornerRadius(6f, 6f),
                            )
                        }
                        if (expH > 1f) {
                            drawRoundRect(
                                color = expColor,
                                topLeft = Offset(cx + 2f, size.height - expH),
                                size = Size(barW, expH),
                                cornerRadius = CornerRadius(6f, 6f),
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    points.forEach { pt ->
                        Text(
                            text = FinanceCalculator.formatMonthYear(pt.ym, s.lang).take(3),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(incColor))
                        Text(s.t("Pendapatan", "Income"), style = MaterialTheme.typography.labelSmall, color = colors.muted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(expColor))
                        Text(s.t("Pengeluaran", "Expenses"), style = MaterialTheme.typography.labelSmall, color = colors.muted)
                    }
                }
                if (rises.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    Text(
                        text = s.t("Yang paling naik bulan ini:", "Biggest jumps this month:"),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.text,
                    )
                    rises.forEach { (cat, delta) ->
                        KeyValueRow(s.categoryLabel(cat), "+${fmt(delta)}", valueColor = colors.expense)
                    }
                }
            }
        }
    }

    editingPrevAccount?.let { (acc, oldAw) ->
        AmountInputDialog(
            title = s.t("Edit sisa bulan lalu: ${acc.name}", "Edit carry-over: ${acc.name}"),
            label = s.t("Saldo awal periode ini", "Opening balance for cycle"),
            initialValue = oldAw,
            confirmText = s.t("Simpan", "Save"),
            cancelText = s.t("Batal", "Cancel"),
            onConfirm = { newBal -> onAdjustPrevBalance(acc, newBal) },
            onDismiss = { editingPrevAccount = null },
        )
    }

    if (showDedupeConfirm) {
        ConfirmDialog(
            title = s.t("Rapihin tagihan dobel?", "Merge duplicate bills?"),
            message = s.t(
                "$dupCount catatan dobel bakal digabungin, riwayat bayarmu tetap aman.",
                "$dupCount duplicate entries will be merged while keeping payment history.",
            ),
            confirmText = s.t("Rapihin", "Merge"),
            cancelText = s.t("Nanti aja", "Cancel"),
            isDestructive = false,
            onConfirm = onDedupeLiabilities,
            onDismiss = { showDedupeConfirm = false },
        )
    }
}

@Composable
private fun SummaryMiniCard(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val colors = WangiTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
