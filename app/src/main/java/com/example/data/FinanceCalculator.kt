package com.example.data

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class AccountFlow(
    val aw: Long,
    val mi: Long,
    val ko: Long,
    val pd: Long,
    val ad: Long,
    val sd: Long,
)

data class LiabilityOccurrence(
    val liability: LiabilityItem,
    val ym: String,
    val dueDate: String,
    val record: LiabilityRecord?,
    val isPaid: Boolean,
    val amount: Long,
    val paidTxId: String,
    val effectiveVia: String,
    val effectiveAc: String,
    val monthNote: String,
)

data class LedgerSummary(
    val awal: Long,
    val mi: Long,
    val ko: Long,
    val ad: Long,
    val pd: Long,
    val unassignedCount: Int,
    val saldo: Long,
)

data class PeriodCalc(
    val tm: List<TransactionItem>,
    val inc: Long,
    val out: Long,
    val gaji: Long,
    val ambil: Long,
    val lalu: Long,
    val occurrences: List<LiabilityOccurrence>,
    val pend: Long,
    val tot: Long,
    val sisa: Long,
    val days: Int,
    val left: Int?,
    val nyata: LedgerSummary?,
)

data class ReminderEntry(
    val dueDate: String,
    val daysUntil: Int,
    val name: String,
    val group: String,
    val amount: Long,
    val isReceivable: Boolean,
    val extraUnpaidCount: Int,
)

data class AllocationRow(
    val key: String,
    val labelId: String,
    val labelEn: String,
    val percent: Int,
    val allocated: Long,
    val spent: Long,
    val remaining: Long,
    val perDay: Long,
)

data class InstallmentCalcResult(
    val principal: Long = 0L,
    val monthly: Long = 0L,
    val totalInterest: Long = 0L,
    val totalPayment: Long = 0L,
    val months: Int = 0,
    val error: String? = null,
)

data class DebtSimResult(
    val months: Int,
    val totalPaid: Long,
    val totalInterest: Long,
)

data class StrategyComparison(
    val key: String,
    val labelId: String,
    val labelEn: String,
    val descId: String,
    val descEn: String,
    val result: DebtSimResult?,
)

data class TrendPoint(
    val ym: String,
    val income: Long,
    val expense: Long,
)

object FinanceCalculator {
    private val idLocale = Locale("id", "ID")
    private val enLocale = Locale.ENGLISH

    fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun nowTimeStr(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    fun daysInMonth(year: Int, month1Based: Int): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month1Based - 1)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun endOfMonth(year: Int, month1Based: Int): String =
        "%04d-%02d-%02d".format(Locale.US, year, month1Based, daysInMonth(year, month1Based))

    fun parseDate(dateStr: String): Calendar {
        val parts = dateStr.split("-")
        val cal = Calendar.getInstance()
        cal.clear()
        if (parts.size == 3) {
            cal.set(
                parts[0].toIntOrNull() ?: 2026,
                (parts[1].toIntOrNull() ?: 1) - 1,
                parts[2].toIntOrNull() ?: 1,
                0,
                0,
                0,
            )
        }
        return cal
    }

    fun formatYmd(cal: Calendar): String =
        "%04d-%02d-%02d".format(
            Locale.US,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )

    fun daysBetween(fromDate: String, toDate: String): Int {
        val a = parseDate(fromDate).timeInMillis
        val b = parseDate(toDate).timeInMillis
        return Math.round((b - a) / 86_400_000.0).toInt()
    }

    fun addDays(dateStr: String, delta: Int): String {
        val cal = parseDate(dateStr)
        cal.add(Calendar.DAY_OF_MONTH, delta)
        return formatYmd(cal)
    }

    fun cycleStart(year: Int, month1Based: Int, startDay: Int): String {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month1Based - 1)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val clampedDay = min(startDay.coerceIn(1, 31), daysInMonth(y, m))
        return "%04d-%02d-%02d".format(Locale.US, y, m, clampedDay)
    }

    fun cycleRange(year: Int, month1Based: Int, startDay: Int): Pair<String, String> {
        val start = cycleStart(year, month1Based, startDay)
        val nextStart = cycleStart(year, month1Based + 1, startDay)
        val end = addDays(nextStart, -1)
        return start to end
    }

    fun currentCycle(startDay: Int, today: String = todayStr()): Pair<String, String> {
        val cal = parseDate(today)
        val y = cal.get(Calendar.YEAR)
        var m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val clamped = min(startDay.coerceIn(1, 31), daysInMonth(y, m))
        if (d < clamped) m -= 1
        return cycleRange(y, m, startDay)
    }

    fun last30Days(today: String = todayStr()): Pair<String, String> =
        addDays(today, -29) to today

    fun shiftCycle(fromDate: String, deltaMonths: Int, startDay: Int): Pair<String, String> {
        val cal = parseDate(fromDate)
        return cycleRange(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1 + deltaMonths, startDay)
    }

    fun formatRupiah(amount: Long, hidden: Boolean = false): String {
        if (hidden) return "Rp••••"
        val fmt = NumberFormat.getIntegerInstance(idLocale)
        return if (amount < 0) "−Rp${fmt.format(abs(amount))}" else "Rp${fmt.format(amount)}"
    }

    fun formatInputThousands(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        val value = digits.toLongOrNull() ?: return digits
        return NumberFormat.getIntegerInstance(idLocale).format(value)
    }

    fun parseRupiah(raw: String): Long {
        val cleaned = raw.trim()
        val negative = cleaned.startsWith("-") || cleaned.startsWith("−")
        val digits = cleaned.filter { it.isDigit() }
        val v = digits.toLongOrNull() ?: 0L
        return if (negative) -v else v
    }

    fun formatDateShort(dateStr: String, lang: AppLang): String {
        if (dateStr.length != 10) return dateStr
        val loc = if (lang == AppLang.EN) enLocale else idLocale
        return SimpleDateFormat("d MMM yyyy", loc).format(parseDate(dateStr).time)
    }

    fun formatMonthYear(ym: String, lang: AppLang): String {
        if (ym.length < 7) return ym
        val loc = if (lang == AppLang.EN) enLocale else idLocale
        return SimpleDateFormat("MMM yyyy", loc).format(parseDate("$ym-01").time)
    }

    fun formatMonthLong(ym: String, lang: AppLang): String {
        if (ym.length < 7) return ym
        val loc = if (lang == AppLang.EN) enLocale else idLocale
        return SimpleDateFormat("MMMM yyyy", loc).format(parseDate("$ym-01").time)
    }

    fun formatShortMoney(n: Long, lang: AppLang, hidden: Boolean): String {
        if (hidden || n == 0L) return ""
        val en = lang == AppLang.EN
        val (div, unit) = when {
            n >= 1_000_000 -> 1_000_000.0 to if (en) "M" else "jt"
            n >= 1_000 -> 1_000.0 to if (en) "K" else "rb"
            else -> 1.0 to ""
        }
        val num = n / div
        val text = if (num % 1.0 == 0.0) num.toInt().toString() else "%.1f".format(Locale.US, num)
        return "$text$unit"
    }

    fun isLiabilityFinished(o: LiabilityItem): Boolean = when (o.k) {
        "cicilan" -> o.tenor > 0 && o.paidN >= o.tenor
        "hutang" -> o.sisa <= 0
        else -> false
    }

    fun liabilityInfoText(o: LiabilityItem, s: WangiStrings, hidden: Boolean): String = when (o.k) {
        "cicilan" -> "${o.paidN}/${o.tenor} ${s.t("bulan", "months")}"
        "hutang" -> {
            val base = "${s.t("Sisa", "Left")} ${formatRupiah(max(o.sisa, 0L), hidden)}"
            if (o.rate > 0.0) "$base · ${s.t("bunga", "rate")} ${o.rate}%/${s.t("thn", "yr")}" else base
        }
        else -> s.t("Tiap bulan", "Monthly")
    }

    fun firstActivityDate(data: FinanceData): String {
        val allDates = data.transactions.map { it.d } + data.transfers.map { it.d }
        return allDates.filter { it.length == 10 }.minOrNull().orEmpty()
    }

    fun isIncomeTx(t: TransactionItem): Boolean = t.t == "in" && t.sv.isBlank() && t.pi.isBlank()
    fun isExpenseTx(t: TransactionItem): Boolean = t.t == "out" && t.sv.isBlank()

    fun savingsSaved(data: FinanceData, goal: SavingsGoal): Long {
        val net = data.transactions.filter { it.sv == goal.id }.sumOf { if (it.t == "out") it.a else -it.a }
        return goal.s0 + net
    }

    fun receivableReceived(data: FinanceData, item: ReceivableItem): Long =
        data.paymentsFor(item.id).sumOf { it.a }

    fun receivableRemaining(data: FinanceData, item: ReceivableItem): Long =
        max(item.total - receivableReceived(data, item), 0L)

    fun accountBalance(data: FinanceData, accountId: String): Long {
        val acc = data.accounts.firstOrNull { it.id == accountId } ?: return 0L
        val adjsSum = data.adjustmentsFor(accountId).sumOf { it.a }
        val txSum = data.transactions.filter { it.ac == accountId }
            .sumOf { if (it.t == "in") it.a else -it.a }
        val trSum = data.transfers.sumOf { tr ->
            (if (tr.to == accountId) tr.a else 0L) -
                (if (tr.from == accountId) tr.a + tr.fee else 0L)
        }
        return acc.s0 + acc.adj + adjsSum + txSum + trSum
    }

    fun accountFlow(data: FinanceData, accountId: String, from: String, to: String): AccountFlow {
        val acc = data.accounts.firstOrNull { it.id == accountId }
            ?: return AccountFlow(0, 0, 0, 0, 0, 0)
        var aw = acc.s0 + acc.adj
        var mi = 0L
        var ko = 0L
        var pd = 0L
        var ad = 0L
        var sd = 0L

        fun add(d: String, kind: String, delta: Long) {
            when {
                d < from -> aw += delta
                d > to -> sd += delta
                kind == "mi" -> mi += delta
                kind == "ko" -> ko -= delta
                kind == "pd" -> pd += delta
                kind == "ad" -> ad += delta
            }
        }

        data.transactions.filter { it.ac == accountId }.forEach {
            add(it.d, if (it.t == "in") "mi" else "ko", if (it.t == "in") it.a else -it.a)
        }
        data.transfers.forEach { tr ->
            if (tr.to == accountId) add(tr.d, "pd", tr.a)
            if (tr.from == accountId) add(tr.d, "pd", -(tr.a + tr.fee))
        }
        data.adjustmentsFor(accountId).forEach { adj ->
            add(adj.d, "ad", adj.a)
        }
        return AccountFlow(aw, mi, ko, pd, ad, sd)
    }

    fun liabilityOccurrences(data: FinanceData, from: String, to: String): List<LiabilityOccurrence> {
        val results = mutableListOf<LiabilityOccurrence>()
        val remMap = mutableMapOf<String, Long>()
        val monthSet = mutableSetOf(from.take(7), to.take(7))
        data.liabilityRecords.forEach { rec ->
            if (rec.due.length == 10 && rec.due >= from && rec.due <= to) {
                monthSet.add(rec.ym)
            }
        }
        val sortedMonths = monthSet.filter { it.length == 7 }.sorted()
        val firstYm = sortedMonths.first()
        val lastYm = sortedMonths.last()

        var y = firstYm.substring(0, 4).toInt()
        var m = firstYm.substring(5, 7).toInt()
        val ty = lastYm.substring(0, 4).toInt()
        val tm = lastYm.substring(5, 7).toInt()
        val sejak = data.settings.sejak

        while (y < ty || (y == ty && m <= tm)) {
            val ym = "%04d-%02d".format(Locale.US, y, m)
            val dim = daysInMonth(y, m)
            data.liabilities.forEach { ob ->
                val rec = data.recordFor(ob.id, ym)
                val dueDate = rec?.due?.takeIf { it.length == 10 }
                    ?: "%s-%02d".format(Locale.US, ym, min(ob.day.toInt().coerceIn(1, 31), dim))
                if (dueDate < from || dueDate > to) return@forEach
                if (sejak.isNotBlank() && dueDate < sejak) return@forEach

                val effectiveVia = rec?.via?.takeIf { it.isNotBlank() } ?: ob.via
                val effectiveAc = rec?.ac?.takeIf { it.isNotBlank() } ?: ob.ac
                val monthNote = rec?.note.orEmpty()

                if (rec != null && rec.paidTxId.isNotBlank()) {
                    results.add(
                        LiabilityOccurrence(
                            liability = ob,
                            ym = ym,
                            dueDate = dueDate,
                            record = rec,
                            isPaid = true,
                            amount = rec.paidAmount,
                            paidTxId = rec.paidTxId,
                            effectiveVia = effectiveVia,
                            effectiveAc = effectiveAc,
                            monthNote = monthNote,
                        )
                    )
                    return@forEach
                }

                if (isLiabilityFinished(ob)) return@forEach
                if (ob.start.isNotBlank() && ym < ob.start) return@forEach

                var amount = if (ob.k == "tagihan" && rec != null && rec.amt > 0L) rec.amt else ob.a
                if (ob.k == "cicilan") {
                    val left = remMap.getOrPut(ob.id) { max(ob.tenor - ob.paidN, 0L) }
                    if (left <= 0L) return@forEach
                    remMap[ob.id] = left - 1L
                }
                if (ob.k == "hutang") {
                    val left = remMap.getOrPut(ob.id) { max(ob.sisa, 0L) }
                    if (left <= 0L) return@forEach
                    amount = min(ob.a, left)
                    remMap[ob.id] = left - amount
                }
                results.add(
                    LiabilityOccurrence(
                        liability = ob,
                        ym = ym,
                        dueDate = dueDate,
                        record = rec,
                        isPaid = false,
                        amount = amount,
                        paidTxId = "",
                        effectiveVia = effectiveVia,
                        effectiveAc = effectiveAc,
                        monthNote = monthNote,
                    )
                )
            }
            m++
            if (m > 12) {
                m = 1
                y++
            }
        }
        return results.sortedBy { it.dueDate }
    }

    fun calculatePeriod(data: FinanceData, from: String, to: String, today: String = todayStr()): PeriodCalc {
        val tm = data.transactions.filter { it.d >= from && it.d <= to }
        val masuk = tm.filter { isIncomeTx(it) }.sumOf { it.a }
        val svIn = tm.filter { it.sv.isNotBlank() && it.t == "in" }.sumOf { it.a }
        val svOut = tm.filter { it.sv.isNotBlank() && it.t == "out" }.sumOf { it.a }
        val ambil = max(svIn - svOut, 0L)

        val lama = when {
            from > today -> 0L
            data.accounts.isNotEmpty() -> data.accounts.sumOf { accountFlow(data, it.id, from, to).aw }
            else -> data.transactions.filter { it.d < from }.sumOf { if (it.t == "in") it.a else -it.a }
        }
        val lalu = max(lama, 0L)
        val incFallback = masuk + ambil + lalu
        val outFallback = tm.filter { it.t == "out" }.sumOf { it.a } - min(svIn, svOut)

        val occs = liabilityOccurrences(data, from, to)
        val pend = occs.filter { !it.isPaid }.sumOf { it.amount }
        val tot = occs.sumOf { it.amount }
        val days = max(daysBetween(from, to) + 1, 1)
        val left = when {
            today > to -> null
            today < from -> days
            else -> max(daysBetween(today, to) + 1, 1)
        }

        if (data.accounts.isNotEmpty() && from <= today) {
            val flows = data.accounts.map { accountFlow(data, it.id, from, to) }
            val first = firstActivityDate(data)
            val belum = first.isNotBlank() && to < first
            val awal = if (belum) 0L else flows.sumOf { it.aw }
            val lepas = tm.filter { !data.hasAccount(it.ac) }
            val mi = flows.sumOf { it.mi } + lepas.filter { it.t == "in" }.sumOf { it.a }
            val ko = flows.sumOf { it.ko } + lepas.filter { it.t == "out" }.sumOf { it.a }
            val ad = flows.sumOf { it.ad }
            val pd = flows.sumOf { it.pd }
            val i = awal + mi + max(ad, 0L)
            val o = ko - pd + max(-ad, 0L)
            return PeriodCalc(
                tm = tm,
                inc = i,
                out = o,
                gaji = masuk,
                ambil = ambil,
                lalu = lalu,
                occurrences = occs,
                pend = pend,
                tot = tot,
                sisa = i - o - pend,
                days = days,
                left = left,
                nyata = LedgerSummary(awal, mi, ko, ad, pd, lepas.size, i - o),
            )
        }

        return PeriodCalc(
            tm = tm,
            inc = incFallback,
            out = outFallback,
            gaji = masuk,
            ambil = ambil,
            lalu = lalu,
            occurrences = occs,
            pend = pend,
            tot = tot,
            sisa = incFallback - outFallback - pend,
            days = days,
            left = left,
            nyata = null,
        )
    }

    fun calculateAllocations(data: FinanceData, calc: PeriodCalc): Pair<Long, List<AllocationRow>> {
        val sp = { catLower: String ->
            calc.tm.filter { it.t == "out" && it.c.lowercase(Locale.ROOT) == catLower }.sumOf { it.a }
        }
        val mSpent = sp("makan")
        val hSpent = sp("hiburan")
        val dSpent = sp("dana darurat")
        val base = calc.sisa + mSpent + hSpent + dSpent
        val safeBase = max(base, 0L)
        val divisor = (calc.left ?: calc.days).coerceAtLeast(1)

        fun build(key: String, lId: String, lEn: String, pct: Int, spent: Long): AllocationRow {
            val alloc = (safeBase * pct) / 100L
            val rem = alloc - spent
            val perDay = if (calc.left != null) rem / divisor else alloc / divisor
            return AllocationRow(key, lId, lEn, pct, alloc, spent, rem, perDay)
        }

        val rows = listOf(
            build("m", "Makan & Ngopi", "Food & Coffee", data.settings.pctM.toInt(), mSpent),
            build("h", "Healing", "Fun & Hangouts", data.settings.pctH.toInt(), hSpent),
            build("d", "Dana Darurat", "Emergency Fund", data.settings.pctD.toInt(), dSpent),
        )
        return base to rows
    }

    fun buildReminders(data: FinanceData, today: String = todayStr()): List<ReminderEntry> {
        val results = mutableListOf<ReminderEntry>()
        val cal = parseDate(today)
        val y0 = cal.get(Calendar.YEAR)
        val m0 = cal.get(Calendar.MONTH) + 1
        val ym0 = today.take(7)
        val yms = listOf(
            "%04d-%02d".format(Locale.US, if (m0 == 1) y0 - 1 else y0, if (m0 == 1) 12 else m0 - 1),
            ym0,
            "%04d-%02d".format(Locale.US, if (m0 == 12) y0 + 1 else y0, if (m0 == 12) 1 else m0 + 1),
        )

        data.liabilities.forEach { ob ->
            if (isLiabilityFinished(ob)) return@forEach
            var best: ReminderEntry? = null
            var unpaidCount = 0
            yms.forEach { ym ->
                val minYm = ob.start.ifBlank { ym0 }
                if (ym < minYm) return@forEach
                val rec = data.recordFor(ob.id, ym)
                if (rec != null && rec.paidTxId.isNotBlank()) return@forEach
                val dim = daysInMonth(ym.substring(0, 4).toInt(), ym.substring(5, 7).toInt())
                val due = rec?.due?.takeIf { it.length == 10 }
                    ?: "%s-%02d".format(Locale.US, ym, min(ob.day.toInt().coerceIn(1, 31), dim))
                val k = daysBetween(today, due)
                if (k > 7) return@forEach
                unpaidCount++
                val amt = when {
                    ob.k == "hutang" -> min(ob.a, max(ob.sisa, 0L))
                    ob.k == "tagihan" && rec != null && rec.amt > 0L -> rec.amt
                    else -> ob.a
                }
                if (best == null || k < best!!.daysUntil) {
                    best = ReminderEntry(due, k, ob.n, ob.k, amt, false, 0)
                }
            }
            best?.let {
                val adjCount = if (ob.k == "cicilan") min(unpaidCount, max((ob.tenor - ob.paidN).toInt(), 1)) else unpaidCount
                results.add(it.copy(extraUnpaidCount = max(adjCount - 1, 0)))
            }
        }

        data.receivables.forEach { pi ->
            val rem = receivableRemaining(data, pi)
            if (rem > 0L && pi.due.length == 10) {
                val k = daysBetween(today, pi.due)
                if (k <= 7) {
                    results.add(ReminderEntry(pi.due, k, pi.n, "piutang", rem, true, 0))
                }
            }
        }

        return results.sortedBy { it.daysUntil }
    }

    fun duplicateLiabilityGroups(liabilities: List<LiabilityItem>): List<List<LiabilityItem>> {
        val key: (LiabilityItem) -> String = { o ->
            listOf(o.k, o.n.trim().lowercase(Locale.ROOT), o.a, o.day, o.start, o.tenor).joinToString("|")
        }
        return liabilities.groupBy(key).values.filter { it.size > 1 }
    }

    fun duplicateLiabilityCount(liabilities: List<LiabilityItem>): Int =
        duplicateLiabilityGroups(liabilities).sumOf { it.size - 1 }

    fun calculateInstallment(
        priceRaw: String,
        dpRaw: String,
        rateRaw: String,
        tenorRaw: String,
        method: String,
        s: WangiStrings,
    ): InstallmentCalcResult {
        val h = parseRupiah(priceRaw)
        val dp = if (dpRaw.isBlank()) 0L else parseRupiah(dpRaw)
        val r = rateRaw.trim().replace(",", ".").toDoubleOrNull() ?: 0.0
        val n = tenorRaw.trim().toIntOrNull() ?: 0
        if (h <= 0L) return InstallmentCalcResult(error = s.t("Harga atau pinjaman harus diisi, contoh 20.000.000.", "Enter a valid price or loan amount."))
        if (dp < 0L || dp >= h) return InstallmentCalcResult(error = s.t("Uang muka harus lebih kecil dari harga.", "Down payment must be smaller than the price."))
        if (r < 0.0 || r > 1000.0) return InstallmentCalcResult(error = s.t("Bunga diisi angka persen, contoh 12 atau 7,5.", "Enter interest as a percentage, e.g. 12 or 7.5."))
        if (n !in 1..600) return InstallmentCalcResult(error = s.t("Tenor harus 1 sampai 600 bulan.", "Loan term must be 1 to 600 months."))

        val p = h - dp
        val i = r / 1200.0
        val monthly = ceil(
            if (method == "flat") {
                p.toDouble() / n + p * i
            } else {
                if (i > 0.0) p * i / (1.0 - (1.0 + i).pow(-n)) else p.toDouble() / n
            }
        ).toLong()
        val total = monthly * n
        return InstallmentCalcResult(
            principal = p,
            monthly = monthly,
            totalInterest = max(total - p, 0L),
            totalPayment = total,
            months = n,
        )
    }

    fun simulateDebt(items: List<LiabilityItem>, monthlyBudget: Long, mode: String): DebtSimResult? {
        data class SimRow(val isDebt: Boolean, var bal: Double, val r: Double, val minPay: Double)
        val rows = items.map { o ->
            val bal = if (o.k == "hutang") max(o.sisa, 0L).toDouble() else max(o.tenor - o.paidN, 0L).toDouble() * o.a
            val r = if (o.k == "hutang") o.rate / 1200.0 else 0.0
            SimRow(o.k == "hutang", bal, r, o.a.toDouble())
        }.toMutableList()

        val initialPrincipal = rows.sumOf { it.bal }
        var k = 0
        var totalPaid = 0.0
        while (rows.any { it.bal > 0.5 } && k < 600) {
            k++
            var used = 0.0
            rows.forEach { if (it.bal > 0.0) it.bal += it.bal * it.r }
            rows.forEach {
                if (it.bal > 0.0) {
                    val q = min(it.minPay, it.bal)
                    it.bal -= q
                    used += q
                    totalPaid += q
                }
            }
            if (mode != "jadwal") {
                var extra = monthlyBudget.toDouble() - used
                val activeDebts = rows.filter { it.isDebt && it.bal > 0.5 }
                val sorted = if (mode == "av") {
                    activeDebts.sortedWith(compareByDescending<SimRow> { it.r }.thenBy { it.bal })
                } else {
                    activeDebts.sortedBy { it.bal }
                }
                for (row in sorted) {
                    if (extra <= 0.0) break
                    val q = min(extra, row.bal)
                    row.bal -= q
                    extra -= q
                    totalPaid += q
                }
            }
        }
        return if (rows.any { it.bal > 0.5 }) {
            null
        } else {
            DebtSimResult(
                months = k,
                totalPaid = Math.round(totalPaid),
                totalInterest = max(Math.round(totalPaid - initialPrincipal), 0L),
            )
        }
    }

    fun formatDuration(months: Int, s: WangiStrings): String {
        val y = months / 12
        val m = months % 12
        val yPart = if (y > 0) "$y ${s.t("tahun", if (y == 1) "year" else "years")} " else ""
        val mPart = if (m > 0 || y == 0) "$m ${s.t("bulan", if (m == 1) "month" else "months")}" else ""
        return (yPart + mPart).trim()
    }

    fun payoffMonthLabel(monthsFromNow: Int, lang: AppLang): String {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthsFromNow - 1)
        val ym = "%04d-%02d".format(Locale.US, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        return formatMonthLong(ym, lang)
    }

    fun last6MonthsTrend(data: FinanceData, today: String = todayStr()): Pair<List<TrendPoint>, List<Pair<String, Long>>> {
        val cal = parseDate(today)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val months = mutableListOf<String>()
        for (i in 0 until 6) {
            months.add(0, "%04d-%02d".format(Locale.US, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1))
            cal.add(Calendar.MONTH, -1)
        }
        val points = months.map { ym ->
            val list = data.transactions.filter { it.d.startsWith(ym) }
            TrendPoint(
                ym = ym,
                income = list.filter { isIncomeTx(it) }.sumOf { it.a },
                expense = list.filter { isExpenseTx(it) }.sumOf { it.a },
            )
        }
        val cur = months[5]
        val prev = months[4]
        val curByCat = data.transactions.filter { it.d.startsWith(cur) && isExpenseTx(it) }
            .groupBy { it.c }.mapValues { (_, list) -> list.sumOf { it.a } }
        val prevByCat = data.transactions.filter { it.d.startsWith(prev) && isExpenseTx(it) }
            .groupBy { it.c }.mapValues { (_, list) -> list.sumOf { it.a } }
        val increases = curByCat.map { (cat, v) -> cat to (v - (prevByCat[cat] ?: 0L)) }
            .filter { it.second > 0L }
            .sortedByDescending { it.second }
            .take(3)
        return points to increases
    }

    fun quickAddSuggestions(data: FinanceData): List<TransactionItem> {
        val grouped = data.transactions
            .filter { it.ob.isBlank() && it.pi.isBlank() && it.sv.isBlank() && it.rc.isBlank() }
            .groupBy { listOf(it.t, it.c, it.n, it.via, it.ac, it.a).joinToString("|") }
        return grouped.values
            .filter { it.size >= 2 }
            .sortedByDescending { it.size }
            .take(5)
            .map { it.first() }
    }

    fun matchByVia(data: FinanceData): List<Pair<TransactionItem, AccountItem>> {
        fun norm(s: String): String = s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        val result = mutableListOf<Pair<TransactionItem, AccountItem>>()
        data.transactions.filter { !data.hasAccount(it.ac) }.forEach { tx ->
            var v = norm(tx.via)
            if (v == "cash") v = "tunai"
            val matches = data.accounts.filter { acc ->
                val an = norm(acc.name)
                an.length > 1 && v.contains(an)
            }
            if (matches.size == 1) result.add(tx to matches[0])
        }
        return result
    }

    fun spentInRange(data: FinanceData, from: String, to: String): List<TransactionItem> =
        data.transactions.filter { isExpenseTx(it) && it.d >= from && it.d <= to }

    fun safeFloor(v: Double): Long = floor(v).toLong()
}
