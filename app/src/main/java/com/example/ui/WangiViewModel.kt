package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountItem
import com.example.data.FinanceCalculator
import com.example.data.FinanceData
import com.example.data.LiabilityItem
import com.example.data.LiabilityOccurrence
import com.example.data.ReceivableItem
import com.example.data.RecurringRule
import com.example.data.SavingsGoal
import com.example.data.TransactionItem
import com.example.data.TransferItem
import com.example.data.UiState
import com.example.data.WangiRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class MainTab { HOME, WALLETS, TRANSACTIONS, LIABILITIES, SAVINGS, RECEIVABLES, SETTINGS, PRIVACY, TERMS }

data class SnackbarMessage(
    val text: String,
    val undoAction: (suspend () -> Unit)? = null,
    val id: Long = System.nanoTime(),
)

data class TxFilter(
    val query: String = "",
    val type: String = "",
    val category: String = "",
    val via: String = "",
    val accountId: String = "",
    val dayOfMonth: String = "",
) {
    val isActive: Boolean
        get() = query.isNotBlank() || type.isNotBlank() || category.isNotBlank() ||
            via.isNotBlank() || accountId.isNotBlank() || dayOfMonth.isNotBlank()
}

data class LiabilityFilter(
    val query: String = "",
    val kind: String = "",
    val status: String = "",
    val accountId: String = "",
)

class WangiViewModel(
    private val repository: WangiRepository,
    val currentUserId: String,
) : ViewModel() {

    private var periodInitialized = false
    private var recurringSynced = false

    val financeState: StateFlow<UiState<FinanceData>> = repository.observeAllData(currentUserId)
        .map<FinanceData, UiState<FinanceData>> { data ->
            if (!periodInitialized) {
                periodInitialized = true
                val (f, t) = FinanceCalculator.currentCycle(data.settings.pd.toInt().coerceIn(1, 31))
                _periodFrom.value = f
                _periodTo.value = t
            }
            if (!recurringSynced && data.recurring.isNotEmpty()) {
                recurringSynced = true
                viewModelScope.launch { repository.syncRecurringTransactions(data) }
            }
            UiState.Success(data)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing finance data", rootError)
            emit(UiState.Error(rootError.message ?: "Gagal memuat data keuangan."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    private val initialCycle = FinanceCalculator.currentCycle(1)
    private val _periodFrom = MutableStateFlow(initialCycle.first)
    val periodFrom: StateFlow<String> = _periodFrom.asStateFlow()

    private val _periodTo = MutableStateFlow(initialCycle.second)
    val periodTo: StateFlow<String> = _periodTo.asStateFlow()

    private val _activeTab = MutableStateFlow(MainTab.HOME)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()
    private var lastPrimaryTab: MainTab = MainTab.HOME

    private val _txFilter = MutableStateFlow(TxFilter())
    val txFilter: StateFlow<TxFilter> = _txFilter.asStateFlow()

    private val _obFilter = MutableStateFlow(LiabilityFilter())
    val obFilter: StateFlow<LiabilityFilter> = _obFilter.asStateFlow()

    private val _selectedDay = MutableStateFlow<Int?>(null)
    val selectedDay: StateFlow<Int?> = _selectedDay.asStateFlow()

    private val _snackbar = MutableStateFlow<SnackbarMessage?>(null)
    val snackbar: StateFlow<SnackbarMessage?> = _snackbar.asStateFlow()

    // Quick-add / edit dialog triggers managed from MainShell
    private val _openTxSheet = MutableStateFlow<TransactionItem?>(null)
    val openTxSheet: StateFlow<TransactionItem?> = _openTxSheet.asStateFlow()
    private val _showNewTxSheet = MutableStateFlow(false)
    val showNewTxSheet: StateFlow<Boolean> = _showNewTxSheet.asStateFlow()

    private val _prefillInstallment = MutableStateFlow<Pair<Long, Int>?>(null)
    val prefillInstallment: StateFlow<Pair<Long, Int>?> = _prefillInstallment.asStateFlow()

    init {
        viewModelScope.launch { repository.ensureSettingsExists() }
    }

    fun selectTab(tab: MainTab) {
        if (tab in listOf(MainTab.HOME, MainTab.WALLETS, MainTab.TRANSACTIONS, MainTab.LIABILITIES, MainTab.SAVINGS, MainTab.RECEIVABLES)) {
            lastPrimaryTab = tab
        }
        _activeTab.value = tab
    }

    fun goBackFromSecondary() {
        _activeTab.value = when (_activeTab.value) {
            MainTab.PRIVACY, MainTab.TERMS -> MainTab.SETTINGS
            MainTab.SETTINGS -> lastPrimaryTab
            else -> MainTab.HOME
        }
    }

    fun consumeSnackbar() {
        _snackbar.value = null
    }

    fun showMessage(text: String, undo: (suspend () -> Unit)? = null) {
        _snackbar.value = SnackbarMessage(text = text, undoAction = undo)
    }

    fun triggerUndo(msg: SnackbarMessage) {
        val action = msg.undoAction ?: return
        _snackbar.value = null
        viewModelScope.launch { action() }
    }

    fun setPeriod(from: String, to: String) {
        if (from.length == 10 && to.length == 10 && from <= to) {
            _periodFrom.value = from
            _periodTo.value = to
            _selectedDay.value = null
        }
    }

    fun shiftPeriod(deltaMonths: Int, startDay: Int) {
        val (f, t) = FinanceCalculator.shiftCycle(_periodFrom.value, deltaMonths, startDay)
        setPeriod(f, t)
    }

    fun applyPreset(preset: String, startDay: Int) {
        val (f, t) = when (preset) {
            "cur" -> FinanceCalculator.currentCycle(startDay)
            "prev" -> {
                val cur = FinanceCalculator.currentCycle(startDay)
                FinanceCalculator.shiftCycle(cur.first, -1, startDay)
            }
            else -> FinanceCalculator.last30Days()
        }
        setPeriod(f, t)
    }

    fun updateCycleStartDay(day: Int) {
        val safe = day.coerceIn(1, 31)
        val (f, t) = FinanceCalculator.currentCycle(safe)
        setPeriod(f, t)
        launchResult(repositoryBlock = { repository.updateSettings(pd = safe.toLong()) })
    }

    fun updateAllocPcts(m: Long, h: Long, d: Long) {
        launchResult(repositoryBlock = { repository.updateSettings(pctM = m, pctH = h, pctD = d) })
    }

    fun setSelectedDay(day: Int?) {
        _selectedDay.value = day
    }

    fun updateTxFilter(filter: TxFilter) {
        _txFilter.value = filter
    }

    fun jumpToTransactionsDay(day: Int) {
        _txFilter.value = TxFilter(type = "out", dayOfMonth = day.toString())
        selectTab(MainTab.TRANSACTIONS)
    }

    fun updateObFilter(filter: LiabilityFilter) {
        _obFilter.value = filter
    }

    fun openNewTransaction() {
        _openTxSheet.value = null
        _showNewTxSheet.value = true
    }

    fun openEditTransaction(tx: TransactionItem) {
        _openTxSheet.value = tx
        _showNewTxSheet.value = true
    }

    fun dismissTxSheet() {
        _showNewTxSheet.value = false
        _openTxSheet.value = null
    }

    fun consumePrefillInstallment() {
        _prefillInstallment.value = null
    }

    fun useInstallmentCalculatorResult(monthly: Long, months: Int) {
        _prefillInstallment.value = monthly to months
    }

    private fun launchResult(
        successMsg: String? = null,
        undo: (suspend () -> Unit)? = null,
        repositoryBlock: suspend () -> Result<Unit>,
    ) {
        viewModelScope.launch {
            val res = repositoryBlock()
            res.onSuccess {
                if (successMsg != null) showMessage(successMsg, undo)
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Waduh, gagal nyimpen nih. Coba lagi ya.")
            }
        }
    }

    // ---- Accounts ----
    fun saveAccount(existingId: String?, name: String, s0: Long) {
        launchResult("Dompet tersimpan!") { repository.saveAccount(existingId, name, s0) }
    }

    fun deleteAccount(acc: AccountItem) {
        launchResult(
            successMsg = "Dompet dihapus",
            undo = { repository.saveAccount(null, acc.name, acc.s0) },
        ) { repository.deleteAccount(acc.id) }
    }

    fun adjustAccountBalance(accountId: String, date: String, time: String, delta: Long) {
        if (delta == 0L) return
        launchResult("Sip, saldo udah disesuaikan!") { repository.addAdjustment(accountId, date, time, delta) }
    }

    fun adjustPreviousPeriodBalance(data: FinanceData, acc: AccountItem, targetBalance: Long) {
        val from = _periodFrom.value
        val to = _periodTo.value
        val oldAw = FinanceCalculator.accountFlow(data, acc.id, from, to).aw
        val diff = targetBalance - oldAw
        if (diff == 0L) return
        val first = FinanceCalculator.firstActivityDate(data)
        if (first.isBlank() || first >= from) {
            launchResult("Saldo awal di-update!") { repository.saveAccount(acc.id, acc.name, acc.s0 + diff) }
        } else {
            val prevDay = FinanceCalculator.addDays(from, -1)
            launchResult("Sisa bulan lalu di-update!") {
                repository.addAdjustment(acc.id, prevDay, "23:59", diff)
            }
        }
    }

    fun deleteAdjustment(adjId: String) {
        launchResult("Catatan penyesuaian dihapus") { repository.deleteAdjustment(adjId) }
    }

    fun clearLegacyAdj(accountId: String) {
        launchResult("Penyesuaian lama dihapus") { repository.clearLegacyAccountAdj(accountId) }
    }

    fun markAccountChecked(accountId: String) {
        launchResult("Mantap, saldo udah pas!") { repository.markAccountChecked(accountId) }
    }

    // ---- Transfers ----
    fun saveTransfer(existingId: String?, date: String, time: String, from: String, to: String, amount: Long, fee: Long) {
        launchResult("Transfer kecatat!") { repository.saveTransfer(existingId, date, time, from, to, amount, fee) }
    }

    fun deleteTransfer(tr: TransferItem) {
        launchResult(
            successMsg = "Transfer dihapus",
            undo = { repository.saveTransfer(null, tr.d, tr.h, tr.from, tr.to, tr.a, tr.fee) },
        ) { repository.deleteTransfer(tr.id) }
    }

    // ---- Transactions ----
    fun saveTransaction(
        existingId: String?,
        date: String,
        time: String,
        type: String,
        category: String,
        amount: Long,
        note: String,
        via: String,
        accountId: String,
    ) {
        launchResult(if (existingId == null) "Oke, transaksi kecatat!" else "Sip, transaksi di-update!") {
            repository.saveTransaction(existingId, date, time, type, category, amount, note, via, accountId)
        }
    }

    fun quickLogTransaction(sample: TransactionItem) {
        launchResult("Sat-set! Transaksi kecatat.") {
            repository.saveTransaction(
                existingId = null,
                date = FinanceCalculator.todayStr(),
                time = FinanceCalculator.nowTimeStr(),
                type = sample.t,
                category = sample.c,
                amount = sample.a,
                note = sample.n,
                via = sample.via,
                accountId = sample.ac,
            )
        }
    }

    fun deleteTransaction(tx: TransactionItem, data: FinanceData) {
        launchResult(
            successMsg = "Catatan dihapus",
            undo = {
                repository.saveTransaction(null, tx.d, tx.h, tx.t, tx.c, tx.a, tx.n, tx.via, tx.ac, tx.ob, tx.sv, tx.pi, tx.pid, tx.rc, tx.ym)
            },
        ) { repository.deleteTransaction(tx, data) }
    }

    fun assignAccount(txId: String, accountId: String) {
        launchResult { repository.assignAccountToTransaction(txId, accountId) }
    }

    fun assignAccountToAll(data: FinanceData, accountId: String) {
        val pairs = data.transactions.filter { !data.hasAccount(it.ac) }.map { it.id to accountId }
        if (pairs.isNotEmpty()) {
            launchResult("${pairs.size} transaksi udah masuk dompet!") { repository.batchAssignAccounts(pairs) }
        }
    }

    fun autoMatchAccountsByVia(data: FinanceData): Int {
        val matched = FinanceCalculator.matchByVia(data)
        if (matched.isEmpty()) return 0
        val pairs = matched.map { (tx, acc) -> tx.id to acc.id }
        launchResult("Keren, ${pairs.size} transaksi kecocokin!") { repository.batchAssignAccounts(pairs) }
        return pairs.size
    }

    fun deleteManualTransactions(data: FinanceData) {
        launchResult("Semua transaksi manual udah bersih") { repository.deleteManualTransactions(data) }
    }

    // ---- Recurring ----
    fun saveRecurring(
        existingId: String?,
        t: String,
        n: String,
        a: Long,
        day: Long,
        start: String,
        c: String,
        via: String,
        ac: String,
        currentData: FinanceData,
    ) {
        viewModelScope.launch {
            val res = repository.saveRecurring(existingId, t, n, a, day, start, c, via, ac)
            res.onSuccess {
                showMessage("Transaksi rutin tersimpan!")
                recurringSynced = false
            }.onFailure {
                showMessage(it.localizedMessage ?: "Gagal nyimpen rutin nih.")
            }
        }
    }

    fun deleteRecurring(rule: RecurringRule) {
        launchResult("Transaksi rutin dihapus") { repository.deleteRecurring(rule.id) }
    }

    // ---- Liabilities ----
    fun saveLiability(
        existingId: String?,
        k: String,
        n: String,
        a: Long,
        day: Long,
        start: String,
        tenor: Long,
        paidN: Long,
        sisa: Long,
        rate: Double,
        ac: String,
        via: String,
        note: String,
    ) {
        launchResult("Tagihan tersimpan!") {
            repository.saveLiability(existingId, k, n, a, day, start, tenor, paidN, sisa, rate, ac, via, note)
        }
    }

    fun deleteLiability(ob: LiabilityItem, data: FinanceData) {
        launchResult("Tagihan dihapus") { repository.deleteLiability(ob.id, data) }
    }

    fun deleteAllLiabilities(data: FinanceData) {
        launchResult("Semua tagihan udah bersih") { repository.deleteAllCollection(data, "liabilities") }
    }

    fun payLiability(occ: LiabilityOccurrence) {
        launchResult("Keren! ${occ.liability.n} lunas!") {
            repository.payLiability(occ, _periodFrom.value, _periodTo.value)
        }
    }

    fun unpayLiability(occ: LiabilityOccurrence) {
        launchResult("Status lunas dibatalin") { repository.unpayLiability(occ) }
    }

    fun updateLiabilityRecordField(
        obId: String,
        ym: String,
        due: String? = null,
        amt: Long? = null,
        via: String? = null,
        ac: String? = null,
        note: String? = null,
    ) {
        launchResult {
            repository.upsertLiabilityRecord(obId = obId, ym = ym, due = due, amt = amt, via = via, ac = ac, note = note)
        }
    }

    fun updatePaidTxDate(txId: String, newDate: String, existingTx: TransactionItem) {
        launchResult {
            repository.saveTransaction(
                existingId = txId,
                date = newDate,
                time = existingTx.h,
                type = existingTx.t,
                category = existingTx.c,
                amount = existingTx.a,
                note = existingTx.n,
                via = existingTx.via,
                accountId = existingTx.ac,
                ob = existingTx.ob,
                ym = existingTx.ym,
            )
        }
    }

    fun dedupeLiabilities(data: FinanceData) {
        launchResult("Beres! Tagihan dobel udah dirapihin.") { repository.dedupeLiabilities(data) }
    }

    // ---- Savings ----
    fun saveSavingsGoal(existingId: String?, n: String, target: Long, s0: Long, dl: String, ac: String) {
        launchResult("Target nabung tersimpan!") { repository.saveSavingsGoal(existingId, n, target, s0, dl, ac) }
    }

    fun deleteSavingsGoal(g: SavingsGoal, data: FinanceData) {
        launchResult("Tabungan dihapus") { repository.deleteSavingsGoal(g.id, data) }
    }

    fun deleteAllSavings(data: FinanceData) {
        launchResult("Semua tabungan udah bersih") { repository.deleteAllCollection(data, "savings") }
    }

    fun moveSavings(goal: SavingsGoal, amount: Long, isDeposit: Boolean, accountId: String, via: String) {
        launchResult(if (isDeposit) "Nice! Setoran tabungan masuk." else "Penarikan kecatat!") {
            repository.saveTransaction(
                existingId = null,
                date = FinanceCalculator.todayStr(),
                time = FinanceCalculator.nowTimeStr(),
                type = if (isDeposit) "out" else "in",
                category = if (isDeposit) "Tabungan" else "Tarik Tabungan",
                amount = amount,
                note = goal.n,
                via = via,
                accountId = accountId,
                sv = goal.id,
            )
        }
    }

    // ---- Receivables ----
    fun saveReceivable(existingId: String?, n: String, total: Long, d: String, due: String, plan: Long, note: String) {
        launchResult("Catatan piutang tersimpan!") { repository.saveReceivable(existingId, n, total, d, due, plan, note) }
    }

    fun collectReceivable(item: ReceivableItem, amount: Long, accountId: String, via: String) {
        launchResult("Asik, uang balik kecatat!") { repository.collectReceivable(item, amount, accountId, via) }
    }

    fun undoLastReceivablePayment(item: ReceivableItem, data: FinanceData) {
        launchResult("Penerimaan terakhir dibatalin") { repository.undoLastReceivablePayment(item, data) }
    }

    fun deleteReceivable(item: ReceivableItem, data: FinanceData) {
        launchResult("Piutang dihapus") { repository.deleteReceivable(item.id, data) }
    }

    fun deleteAllReceivables(data: FinanceData) {
        launchResult("Semua piutang udah bersih") { repository.deleteAllCollection(data, "receivables") }
    }

    // ---- Budgets ----
    fun saveBudget(category: String, limit: Long) {
        launchResult("Limit jajan disimpan!") { repository.saveBudget(category, limit) }
    }

    fun deleteBudget(budId: String) {
        launchResult("Limit dihapus") { repository.deleteBudget(budId) }
    }

    // ---- Backup & Cleanup ----
    fun markBackupExported() {
        launchResult { repository.updateSettings(bk = FinanceCalculator.todayStr()) }
    }

    fun restoreSnapshot(current: FinanceData, incoming: FinanceData) {
        launchResult("Backup berhasil dipulihin!") { repository.restoreFullSnapshot(current, incoming) }
    }

    fun deletePeriodHistory(data: FinanceData) {
        launchResult("Riwayat periode ini udah bersih") { repository.deletePeriodHistory(data, _periodFrom.value, _periodTo.value) }
    }

    fun deleteDataBeforePeriod(data: FinanceData) {
        launchResult("Data lama udah dirapihin") { repository.deleteDataBeforePeriod(data, _periodFrom.value, _periodTo.value) }
    }

    fun deletePeriodAdjustments(data: FinanceData) {
        launchResult("Penyesuaian periode dihapus") { repository.deletePeriodAdjustments(data, _periodFrom.value, _periodTo.value) }
    }

    fun clearAllAdjustments(data: FinanceData) {
        launchResult("Semua penyesuaian udah di-reset") { repository.clearAllAdjustmentsAndOpening(data) }
    }

    fun deleteAllData(data: FinanceData) {
        launchResult("Semua data udah dihapus bersih") { repository.deleteAllUserData(data) }
    }

    private companion object {
        const val TAG = "WangiVM"
    }
}
