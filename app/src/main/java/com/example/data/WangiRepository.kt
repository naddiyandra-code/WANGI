package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class WangiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String): DocumentReference = db.collection("users").document(uid)
    private fun subCol(uid: String, name: String) = userDoc(uid).collection(name)

    private inline fun <reified T : Any> observeSubCollection(uid: String, name: String): Flow<List<T>> {
        val path = "users/$uid/$name"
        return subCol(uid, name)
            .snapshots()
            .map { snap -> snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val ex = fsErr ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, path)
                }
                throw error
            }
    }

    private fun observeSettings(uid: String): Flow<UserSettings> {
        val path = "users/$uid"
        return userDoc(uid)
            .snapshots()
            .map { snap ->
                snap.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserSettings(userId = uid)
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val ex = fsErr ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.GET, path)
                }
                throw error
            }
    }

    @Suppress("UNCHECKED_CAST")
    fun observeAllData(uid: String): Flow<FinanceData> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val flows: List<Flow<Any>> = listOf(
            observeSettings(uid),
            observeSubCollection<AccountItem>(uid, "accounts"),
            observeSubCollection<AccountAdjustment>(uid, "adjustments"),
            observeSubCollection<TransactionItem>(uid, "transactions"),
            observeSubCollection<TransferItem>(uid, "transfers"),
            observeSubCollection<LiabilityItem>(uid, "liabilities"),
            observeSubCollection<LiabilityRecord>(uid, "liabilityRecords"),
            observeSubCollection<SavingsGoal>(uid, "savings"),
            observeSubCollection<ReceivableItem>(uid, "receivables"),
            observeSubCollection<ReceivablePayment>(uid, "receivablePayments"),
            observeSubCollection<RecurringRule>(uid, "recurring"),
            observeSubCollection<CategoryBudget>(uid, "budgets"),
        )
        emitAll(
            combine(flows) { arr ->
                FinanceData(
                    settings = arr[0] as UserSettings,
                    accounts = arr[1] as List<AccountItem>,
                    adjustments = arr[2] as List<AccountAdjustment>,
                    transactions = arr[3] as List<TransactionItem>,
                    transfers = arr[4] as List<TransferItem>,
                    liabilities = arr[5] as List<LiabilityItem>,
                    liabilityRecords = arr[6] as List<LiabilityRecord>,
                    savings = arr[7] as List<SavingsGoal>,
                    receivables = arr[8] as List<ReceivableItem>,
                    receivablePayments = arr[9] as List<ReceivablePayment>,
                    recurring = arr[10] as List<RecurringRule>,
                    budgets = arr[11] as List<CategoryBudget>,
                )
            }
        )
    }

    private suspend fun guardWrite(op: OperationType, path: String, block: suspend (String) -> Unit): Result<Unit> =
        try {
            val uid = requireUserId()
            block(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }

    // ---- User Settings ----
    suspend fun ensureSettingsExists(): Result<Unit> = guardWrite(OperationType.CREATE, "users/self") { uid ->
        val ref = userDoc(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "pd" to 1L,
                    "pctM" to 50L,
                    "pctH" to 20L,
                    "pctD" to 20L,
                    "sejak" to "",
                    "bk" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
    }

    suspend fun updateSettings(
        pd: Long? = null,
        pctM: Long? = null,
        pctH: Long? = null,
        pctD: Long? = null,
        sejak: String? = null,
        bk: String? = null,
    ): Result<Unit> = guardWrite(OperationType.UPDATE, "users/self") { uid ->
        val ref = userDoc(uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "pd" to (pd ?: 1L).coerceIn(1L, 31L),
                    "pctM" to (pctM ?: 50L).coerceIn(0L, 100L),
                    "pctH" to (pctH ?: 20L).coerceIn(0L, 100L),
                    "pctD" to (pctD ?: 20L).coerceIn(0L, 100L),
                    "sejak" to (sejak ?: ""),
                    "bk" to (bk ?: ""),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } else {
            val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            pd?.let { map["pd"] = it.coerceIn(1L, 31L) }
            pctM?.let { map["pctM"] = it.coerceIn(0L, 100L) }
            pctH?.let { map["pctH"] = it.coerceIn(0L, 100L) }
            pctD?.let { map["pctD"] = it.coerceIn(0L, 100L) }
            sejak?.let { map["sejak"] = it }
            bk?.let { map["bk"] = it }
            ref.update(map).await()
        }
    }

    // ---- Accounts & Adjustments ----
    suspend fun saveAccount(existingId: String?, name: String, s0: Long): Result<Unit> =
        guardWrite(if (existingId == null) OperationType.CREATE else OperationType.UPDATE, "users/self/accounts") { uid ->
            val trimmed = name.trim().take(80)
            require(trimmed.isNotEmpty()) { "Account name required" }
            if (existingId.isNullOrBlank()) {
                subCol(uid, "accounts").document().set(
                    mapOf(
                        "userId" to uid,
                        "name" to trimmed,
                        "s0" to s0,
                        "adj" to 0L,
                        "cekAt" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                subCol(uid, "accounts").document(existingId).update(
                    mapOf("name" to trimmed, "s0" to s0, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }

    suspend fun deleteAccount(accountId: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/accounts/$accountId") { uid ->
            subCol(uid, "accounts").document(accountId).delete().await()
        }

    suspend fun markAccountChecked(accountId: String, epochMs: Long = System.currentTimeMillis()): Result<Unit> =
        guardWrite(OperationType.UPDATE, "users/self/accounts/$accountId") { uid ->
            subCol(uid, "accounts").document(accountId).update(
                mapOf("cekAt" to epochMs, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun addAdjustment(accountId: String, date: String, time: String, delta: Long): Result<Unit> =
        guardWrite(OperationType.CREATE, "users/self/adjustments") { uid ->
            subCol(uid, "adjustments").document().set(
                mapOf(
                    "userId" to uid,
                    "accountId" to accountId,
                    "d" to date,
                    "h" to time,
                    "a" to delta,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }

    suspend fun deleteAdjustment(adjId: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/adjustments/$adjId") { uid ->
            subCol(uid, "adjustments").document(adjId).delete().await()
        }

    suspend fun clearLegacyAccountAdj(accountId: String): Result<Unit> =
        guardWrite(OperationType.UPDATE, "users/self/accounts/$accountId") { uid ->
            subCol(uid, "accounts").document(accountId).update(
                mapOf("adj" to 0L, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    // ---- Transactions ----
    suspend fun saveTransaction(
        existingId: String?,
        date: String,
        time: String,
        type: String,
        category: String,
        amount: Long,
        note: String,
        via: String,
        accountId: String,
        ob: String = "",
        sv: String = "",
        pi: String = "",
        pid: String = "",
        rc: String = "",
        ym: String = "",
    ): Result<Unit> = guardWrite(
        if (existingId == null) OperationType.CREATE else OperationType.UPDATE,
        "users/self/transactions",
    ) { uid ->
        val cat = category.trim().ifBlank { "Lainnya" }.take(80)
        val safeType = if (type == "in") "in" else "out"
        require(amount >= 0L) { "Amount must be >= 0" }
        val payload = mapOf(
            "d" to date,
            "h" to time.take(10),
            "t" to safeType,
            "c" to cat,
            "a" to amount,
            "n" to note.trim().take(300),
            "via" to via.trim().take(60),
            "ac" to accountId.trim().take(128),
            "ob" to ob.take(128),
            "sv" to sv.take(128),
            "pi" to pi.take(128),
            "pid" to pid.take(128),
            "rc" to rc.take(128),
            "ym" to ym.take(7),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (existingId.isNullOrBlank()) {
            subCol(uid, "transactions").document().set(
                payload + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subCol(uid, "transactions").document(existingId).update(payload).await()
        }
    }

    suspend fun deleteTransaction(tx: TransactionItem, data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/transactions/${tx.id}") { uid ->
            if (tx.rc.isNotBlank() && tx.ym.isNotBlank()) {
                val rule = data.recurring.firstOrNull { it.id == tx.rc }
                if (rule != null && !rule.skipYms.contains(tx.ym) && rule.skipYms.size < 120) {
                    subCol(uid, "recurring").document(rule.id).update(
                        mapOf("skipYms" to (rule.skipYms + tx.ym), "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            subCol(uid, "transactions").document(tx.id).delete().await()
        }

    suspend fun assignAccountToTransaction(txId: String, accountId: String): Result<Unit> =
        guardWrite(OperationType.UPDATE, "users/self/transactions/$txId") { uid ->
            subCol(uid, "transactions").document(txId).update(
                mapOf("ac" to accountId, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun batchAssignAccounts(pairs: List<Pair<String, String>>): Result<Unit> =
        guardWrite(OperationType.UPDATE, "users/self/transactions") { uid ->
            pairs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (txId, acId) ->
                    batch.update(
                        subCol(uid, "transactions").document(txId),
                        mapOf("ac" to acId, "updatedAt" to FieldValue.serverTimestamp()),
                    )
                }
                batch.commit().await()
            }
        }

    // ---- Transfers ----
    suspend fun saveTransfer(
        existingId: String?,
        date: String,
        time: String,
        from: String,
        to: String,
        amount: Long,
        fee: Long,
    ): Result<Unit> = guardWrite(
        if (existingId == null) OperationType.CREATE else OperationType.UPDATE,
        "users/self/transfers",
    ) { uid ->
        require(from.isNotBlank() && to.isNotBlank() && from != to && amount > 0L && fee >= 0L) {
            "Invalid transfer details"
        }
        val payload = mapOf(
            "d" to date,
            "h" to time.take(10),
            "from" to from,
            "to" to to,
            "a" to amount,
            "fee" to fee,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (existingId.isNullOrBlank()) {
            subCol(uid, "transfers").document().set(
                payload + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subCol(uid, "transfers").document(existingId).update(payload).await()
        }
    }

    suspend fun deleteTransfer(trId: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/transfers/$trId") { uid ->
            subCol(uid, "transfers").document(trId).delete().await()
        }

    // ---- Liabilities & Monthly Records ----
    suspend fun saveLiability(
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
    ): Result<Unit> = guardWrite(
        if (existingId == null) OperationType.CREATE else OperationType.UPDATE,
        "users/self/liabilities",
    ) { uid ->
        val safeK = if (k in listOf("tagihan", "cicilan", "hutang")) k else "tagihan"
        val name = n.trim().take(120)
        require(name.isNotEmpty() && a >= 0L && day in 1L..31L) { "Invalid liability" }
        val payload = mapOf(
            "k" to safeK,
            "n" to name,
            "a" to a,
            "day" to day,
            "start" to start.take(7),
            "tenor" to tenor.coerceIn(0L, 1200L),
            "paidN" to paidN.coerceIn(0L, 1200L),
            "sisa" to sisa,
            "rate" to rate.coerceIn(0.0, 1000.0),
            "ac" to ac.take(128),
            "via" to via.take(60),
            "note" to note.trim().take(400),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (existingId.isNullOrBlank()) {
            subCol(uid, "liabilities").document().set(
                payload + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subCol(uid, "liabilities").document(existingId).update(payload).await()
        }
    }

    suspend fun deleteLiability(obId: String, data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/liabilities/$obId") { uid ->
            val batch = db.batch()
            batch.delete(subCol(uid, "liabilities").document(obId))
            data.liabilityRecords.filter { it.obId == obId }.forEach { rec ->
                batch.delete(subCol(uid, "liabilityRecords").document(rec.id))
            }
            data.transactions.filter { it.ob == obId }.forEach { tx ->
                batch.delete(subCol(uid, "transactions").document(tx.id))
            }
            batch.commit().await()
        }

    suspend fun upsertLiabilityRecord(
        obId: String,
        ym: String,
        paidTxId: String? = null,
        paidAmount: Long? = null,
        due: String? = null,
        amt: Long? = null,
        via: String? = null,
        ac: String? = null,
        note: String? = null,
    ): Result<Unit> = guardWrite(OperationType.WRITE, "users/self/liabilityRecords/${obId}_$ym") { uid ->
        val recId = "${obId}_$ym".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val ref = subCol(uid, "liabilityRecords").document(recId)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "obId" to obId,
                    "ym" to ym,
                    "paidTxId" to (paidTxId ?: ""),
                    "paidAmount" to (paidAmount ?: 0L),
                    "due" to (due ?: ""),
                    "amt" to (amt ?: 0L),
                    "via" to (via ?: ""),
                    "ac" to (ac ?: ""),
                    "note" to (note ?: "").take(400),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } else {
            val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            paidTxId?.let { map["paidTxId"] = it }
            paidAmount?.let { map["paidAmount"] = it }
            due?.let { map["due"] = it }
            amt?.let { map["amt"] = it }
            via?.let { map["via"] = it }
            ac?.let { map["ac"] = it }
            note?.let { map["note"] = it.take(400) }
            ref.update(map).await()
        }
    }

    suspend fun payLiability(
        occ: LiabilityOccurrence,
        fromDate: String,
        toDate: String,
    ): Result<Unit> = guardWrite(OperationType.WRITE, "users/self/liabilities/${occ.liability.id}") { uid ->
        val ob = occ.liability
        val txRef = subCol(uid, "transactions").document()
        val today = FinanceCalculator.todayStr()
        val payDate = if (today in fromDate..toDate) today else occ.dueDate
        val recId = "${ob.id}_${occ.ym}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val recRef = subCol(uid, "liabilityRecords").document(recId)
        val recExists = recRef.get().await().exists()

        val batch = db.batch()
        batch.set(
            txRef,
            mapOf(
                "userId" to uid,
                "d" to payDate,
                "h" to FinanceCalculator.nowTimeStr(),
                "t" to "out",
                "c" to WangiDefaults.liabilityLabel(ob.k),
                "a" to occ.amount,
                "n" to ob.n,
                "via" to occ.effectiveVia,
                "ac" to occ.effectiveAc,
                "ob" to ob.id,
                "ym" to occ.ym,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
        if (!recExists) {
            batch.set(
                recRef,
                mapOf(
                    "userId" to uid,
                    "obId" to ob.id,
                    "ym" to occ.ym,
                    "paidTxId" to txRef.id,
                    "paidAmount" to occ.amount,
                    "due" to occ.dueDate,
                    "amt" to occ.amount,
                    "via" to occ.effectiveVia,
                    "ac" to occ.effectiveAc,
                    "note" to occ.monthNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        } else {
            batch.update(
                recRef,
                mapOf(
                    "paidTxId" to txRef.id,
                    "paidAmount" to occ.amount,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        val obUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        if (occ.effectiveVia.isNotBlank()) obUpdates["via"] = occ.effectiveVia
        if (occ.effectiveAc.isNotBlank()) obUpdates["ac"] = occ.effectiveAc
        if (ob.k == "cicilan") obUpdates["paidN"] = ob.paidN + 1L
        if (ob.k == "hutang") obUpdates["sisa"] = ob.sisa - occ.amount
        batch.update(subCol(uid, "liabilities").document(ob.id), obUpdates)
        batch.commit().await()
    }

    suspend fun unpayLiability(occ: LiabilityOccurrence): Result<Unit> =
        guardWrite(OperationType.WRITE, "users/self/liabilities/${occ.liability.id}") { uid ->
            val ob = occ.liability
            val batch = db.batch()
            if (occ.paidTxId.isNotBlank()) {
                batch.delete(subCol(uid, "transactions").document(occ.paidTxId))
            }
            occ.record?.let { rec ->
                batch.update(
                    subCol(uid, "liabilityRecords").document(rec.id),
                    mapOf("paidTxId" to "", "paidAmount" to 0L, "updatedAt" to FieldValue.serverTimestamp()),
                )
            }
            val obUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (ob.k == "cicilan") obUpdates["paidN"] = (ob.paidN - 1L).coerceAtLeast(0L)
            if (ob.k == "hutang") obUpdates["sisa"] = ob.sisa + occ.amount
            batch.update(subCol(uid, "liabilities").document(ob.id), obUpdates)
            batch.commit().await()
        }

    suspend fun dedupeLiabilities(data: FinanceData): Result<Unit> =
        guardWrite(OperationType.WRITE, "users/self/liabilities") { uid ->
            val groups = FinanceCalculator.duplicateLiabilityGroups(data.liabilities)
            val batch = db.batch()
            groups.forEach { group ->
                val sorted = group.sortedByDescending { ob ->
                    data.liabilityRecords.count { it.obId == ob.id && it.paidTxId.isNotBlank() }
                }
                val keep = sorted.first()
                var addPaidN = 0L
                var subSisa = 0L
                sorted.drop(1).forEach { dup ->
                    val dupRecs = data.liabilityRecords.filter { it.obId == dup.id }
                    dupRecs.forEach { rec ->
                        val keepRec = data.recordFor(keep.id, rec.ym)
                        if (rec.paidTxId.isNotBlank() && (keepRec == null || keepRec.paidTxId.isBlank())) {
                            val newId = "${keep.id}_${rec.ym}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                            batch.set(
                                subCol(uid, "liabilityRecords").document(newId),
                                mapOf(
                                    "userId" to uid, "obId" to keep.id, "ym" to rec.ym,
                                    "paidTxId" to rec.paidTxId, "paidAmount" to rec.paidAmount,
                                    "due" to rec.due, "amt" to rec.amt, "via" to rec.via,
                                    "ac" to rec.ac, "note" to rec.note,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                ),
                            )
                            batch.update(
                                subCol(uid, "transactions").document(rec.paidTxId),
                                mapOf("ob" to keep.id, "updatedAt" to FieldValue.serverTimestamp()),
                            )
                            if (keep.k == "cicilan") addPaidN++
                            if (keep.k == "hutang") subSisa += rec.paidAmount
                        } else if (rec.paidTxId.isNotBlank()) {
                            batch.delete(subCol(uid, "transactions").document(rec.paidTxId))
                        }
                        batch.delete(subCol(uid, "liabilityRecords").document(rec.id))
                    }
                    data.transactions.filter { it.ob == dup.id && dupRecs.none { r -> r.paidTxId == it.id } }
                        .forEach { batch.delete(subCol(uid, "transactions").document(it.id)) }
                    batch.delete(subCol(uid, "liabilities").document(dup.id))
                }
                if (addPaidN > 0L || subSisa > 0L) {
                    val upd = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                    if (addPaidN > 0L) upd["paidN"] = keep.paidN + addPaidN
                    if (subSisa > 0L) upd["sisa"] = keep.sisa - subSisa
                    batch.update(subCol(uid, "liabilities").document(keep.id), upd)
                }
            }
            batch.commit().await()
        }

    // ---- Savings ----
    suspend fun saveSavingsGoal(
        existingId: String?,
        n: String,
        target: Long,
        s0: Long,
        dl: String,
        ac: String,
    ): Result<Unit> = guardWrite(
        if (existingId == null) OperationType.CREATE else OperationType.UPDATE,
        "users/self/savings",
    ) { uid ->
        val name = n.trim().take(120)
        require(name.isNotEmpty() && target >= 0L) { "Invalid savings goal" }
        val payload = mapOf(
            "n" to name,
            "target" to target,
            "s0" to s0,
            "dl" to dl.take(7),
            "ac" to ac.take(128),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (existingId.isNullOrBlank()) {
            subCol(uid, "savings").document().set(
                payload + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subCol(uid, "savings").document(existingId).update(payload).await()
        }
    }

    suspend fun deleteSavingsGoal(svId: String, data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/savings/$svId") { uid ->
            val batch = db.batch()
            batch.delete(subCol(uid, "savings").document(svId))
            data.transactions.filter { it.sv == svId }.forEach {
                batch.delete(subCol(uid, "transactions").document(it.id))
            }
            batch.commit().await()
        }

    // ---- Receivables (Piutang) ----
    suspend fun saveReceivable(
        existingId: String?,
        n: String,
        total: Long,
        d: String,
        due: String,
        plan: Long,
        note: String,
    ): Result<Unit> = guardWrite(
        if (existingId == null) OperationType.CREATE else OperationType.UPDATE,
        "users/self/receivables",
    ) { uid ->
        val name = n.trim().take(120)
        require(name.isNotEmpty() && total > 0L) { "Invalid receivable" }
        val payload = mapOf(
            "n" to name,
            "total" to total,
            "d" to d,
            "due" to due.take(10),
            "plan" to plan.coerceAtLeast(0L),
            "note" to note.trim().take(400),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (existingId.isNullOrBlank()) {
            subCol(uid, "receivables").document().set(
                payload + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subCol(uid, "receivables").document(existingId).update(payload).await()
        }
    }

    suspend fun collectReceivable(
        item: ReceivableItem,
        amount: Long,
        accountId: String,
        via: String,
    ): Result<Unit> = guardWrite(OperationType.CREATE, "users/self/receivablePayments") { uid ->
        require(amount > 0L) { "Amount must be > 0" }
        val today = FinanceCalculator.todayStr()
        val time = FinanceCalculator.nowTimeStr()
        val payRef = subCol(uid, "receivablePayments").document()
        val txRef = subCol(uid, "transactions").document()
        val batch = db.batch()
        batch.set(
            txRef,
            mapOf(
                "userId" to uid, "d" to today, "h" to time, "t" to "in",
                "c" to "Piutang", "a" to amount, "n" to item.n, "via" to via,
                "ac" to accountId, "pi" to item.id, "pid" to payRef.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.set(
            payRef,
            mapOf(
                "userId" to uid, "piId" to item.id, "d" to today, "a" to amount, "txId" to txRef.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.commit().await()
    }

    suspend fun undoLastReceivablePayment(item: ReceivableItem, data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/receivablePayments") { uid ->
            val last = data.paymentsFor(item.id).firstOrNull() ?: return@guardWrite
            val batch = db.batch()
            batch.delete(subCol(uid, "receivablePayments").document(last.id))
            batch.delete(subCol(uid, "transactions").document(last.txId))
            batch.commit().await()
        }

    suspend fun deleteReceivable(piId: String, data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/receivables/$piId") { uid ->
            val batch = db.batch()
            batch.delete(subCol(uid, "receivables").document(piId))
            data.paymentsFor(piId).forEach { batch.delete(subCol(uid, "receivablePayments").document(it.id)) }
            data.transactions.filter { it.pi == piId }.forEach { batch.delete(subCol(uid, "transactions").document(it.id)) }
            batch.commit().await()
        }

    // ---- Recurring ----
    suspend fun saveRecurring(
        existingId: String?,
        t: String,
        n: String,
        a: Long,
        day: Long,
        start: String,
        c: String,
        via: String,
        ac: String,
    ): Result<Unit> = guardWrite(
        if (existingId == null) OperationType.CREATE else OperationType.UPDATE,
        "users/self/recurring",
    ) { uid ->
        val name = n.trim().take(120)
        require(name.isNotEmpty() && a > 0L && day in 1L..31L) { "Invalid recurring rule" }
        val payload = mapOf(
            "t" to if (t == "out") "out" else "in",
            "n" to name,
            "a" to a,
            "day" to day,
            "start" to start.take(7),
            "c" to c.trim().ifBlank { "Gaji" }.take(80),
            "via" to via.take(60),
            "ac" to ac.take(128),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (existingId.isNullOrBlank()) {
            subCol(uid, "recurring").document().set(
                payload + mapOf("userId" to uid, "skipYms" to emptyList<String>(), "createdAt" to FieldValue.serverTimestamp())
            ).await()
        } else {
            subCol(uid, "recurring").document(existingId).update(payload).await()
        }
    }

    suspend fun deleteRecurring(rcId: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/recurring/$rcId") { uid ->
            subCol(uid, "recurring").document(rcId).delete().await()
        }

    suspend fun syncRecurringTransactions(data: FinanceData, today: String = FinanceCalculator.todayStr()): Result<Unit> =
        guardWrite(OperationType.CREATE, "users/self/transactions") { uid ->
            val batch = db.batch()
            var count = 0
            data.recurring.forEach { r ->
                val start = r.start.ifBlank { today.take(7) }
                var y = start.substring(0, 4).toIntOrNull() ?: return@forEach
                var m = start.substring(5, 7).toIntOrNull() ?: return@forEach
                var guard = 0
                while (guard++ < 120) {
                    val ym = "%04d-%02d".format(Locale.US, y, m)
                    val dim = FinanceCalculator.daysInMonth(y, m)
                    val d = "%s-%02d".format(Locale.US, ym, kotlin.math.min(r.day.toInt().coerceIn(1, 31), dim))
                    if (d > today) break
                    val already = data.transactions.any { it.rc == r.id && it.ym == ym }
                    if (!r.skipYms.contains(ym) && !already) {
                        val ref = subCol(uid, "transactions").document()
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid, "d" to d, "h" to "", "t" to r.t,
                                "c" to r.c.ifBlank { if (r.t == "out") "Lainnya" else "Gaji" },
                                "a" to r.a, "n" to r.n, "via" to r.via, "ac" to r.ac,
                                "rc" to r.id, "ym" to ym,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                        count++
                    }
                    m++
                    if (m > 12) { m = 1; y++ }
                }
            }
            if (count > 0) batch.commit().await()
        }

    // ---- Budgets ----
    suspend fun saveBudget(category: String, limit: Long): Result<Unit> =
        guardWrite(OperationType.WRITE, "users/self/budgets") { uid ->
            val cat = category.trim().take(80)
            require(cat.isNotEmpty() && limit > 0L) { "Invalid budget" }
            val docId = "bud_" + cat.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(80)
            val ref = subCol(uid, "budgets").document(docId.ifBlank { "bud_default" })
            val exists = ref.get().await().exists()
            if (!exists) {
                ref.set(
                    mapOf(
                        "userId" to uid, "category" to cat, "limit" to limit,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.update(mapOf("category" to cat, "limit" to limit, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
        }

    suspend fun deleteBudget(budId: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/budgets/$budId") { uid ->
            subCol(uid, "budgets").document(budId).delete().await()
        }

    // ---- Cleanup / Delete All / Backup Restore ----
    private suspend fun deleteRefs(refs: List<DocumentReference>) {
        refs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    suspend fun deleteManualTransactions(data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/transactions") { uid ->
            val refs = data.transactions.filter { it.ob.isBlank() && it.pi.isBlank() && it.sv.isBlank() }
                .map { subCol(uid, "transactions").document(it.id) }
            deleteRefs(refs)
        }

    suspend fun deleteAllCollection(data: FinanceData, collection: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/$collection") { uid ->
            val refs = when (collection) {
                "liabilities" -> data.liabilities.map { subCol(uid, "liabilities").document(it.id) } +
                    data.liabilityRecords.map { subCol(uid, "liabilityRecords").document(it.id) } +
                    data.transactions.filter { it.ob.isNotBlank() }.map { subCol(uid, "transactions").document(it.id) }
                "savings" -> data.savings.map { subCol(uid, "savings").document(it.id) } +
                    data.transactions.filter { it.sv.isNotBlank() }.map { subCol(uid, "transactions").document(it.id) }
                "receivables" -> data.receivables.map { subCol(uid, "receivables").document(it.id) } +
                    data.receivablePayments.map { subCol(uid, "receivablePayments").document(it.id) } +
                    data.transactions.filter { it.pi.isNotBlank() }.map { subCol(uid, "transactions").document(it.id) }
                else -> emptyList()
            }
            deleteRefs(refs)
        }

    suspend fun deletePeriodHistory(data: FinanceData, from: String, to: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self") { uid ->
            val refs = mutableListOf<DocumentReference>()
            data.adjustments.filter { it.d in from..to }.forEach { refs.add(subCol(uid, "adjustments").document(it.id)) }
            data.transfers.filter { it.d in from..to }.forEach { refs.add(subCol(uid, "transfers").document(it.id)) }
            data.transactions.filter { it.d in from..to }.forEach { tx ->
                refs.add(subCol(uid, "transactions").document(tx.id))
            }
            deleteRefs(refs)
        }

    suspend fun deleteDataBeforePeriod(data: FinanceData, from: String, to: String): Result<Unit> =
        guardWrite(OperationType.WRITE, "users/self") { uid ->
            val safeFrom = sanitizeOptDate(from)
            val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
            data.accounts.forEach { acc ->
                val aw = FinanceCalculator.accountFlow(data, acc.id, from, to).aw.coerceIn(-MAX_AMOUNT, MAX_AMOUNT)
                updates.add(
                    subCol(uid, "accounts").document(acc.id) to
                        mapOf("s0" to aw, "adj" to 0L, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            data.savings.forEach { g ->
                val oldNet = data.transactions.filter { it.sv == g.id && it.d < from }
                    .sumOf { if (it.t == "in") it.a else -it.a }
                val newS0 = (g.s0 - oldNet).coerceIn(-MAX_AMOUNT, MAX_AMOUNT)
                updates.add(
                    subCol(uid, "savings").document(g.id) to
                        mapOf("s0" to newS0, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            updates.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, map) -> batch.update(ref, map) }
                batch.commit().await()
            }
            val refs = mutableListOf<DocumentReference>()
            data.adjustments.filter { it.d < from }.forEach { refs.add(subCol(uid, "adjustments").document(it.id)) }
            data.transfers.filter { it.d < from }.forEach { refs.add(subCol(uid, "transfers").document(it.id)) }
            data.transactions.filter { it.d < from }.forEach { refs.add(subCol(uid, "transactions").document(it.id)) }
            deleteRefs(refs)
            if (safeFrom.isNotBlank()) {
                val userRef = userDoc(uid)
                val snap = userRef.get().await()
                if (!snap.exists()) {
                    userRef.set(
                        mapOf(
                            "userId" to uid,
                            "pd" to data.settings.pd.coerceIn(1L, 31L),
                            "pctM" to data.settings.pctM.coerceIn(0L, 100L),
                            "pctH" to data.settings.pctH.coerceIn(0L, 100L),
                            "pctD" to data.settings.pctD.coerceIn(0L, 100L),
                            "sejak" to safeFrom,
                            "bk" to sanitizeOptDate(data.settings.bk),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    userRef.update(
                        mapOf("sejak" to safeFrom, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
        }

    suspend fun deletePeriodAdjustments(data: FinanceData, from: String, to: String): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self/adjustments") { uid ->
            val refs = data.adjustments.filter { it.d in from..to }.map { subCol(uid, "adjustments").document(it.id) }
            deleteRefs(refs)
        }

    suspend fun clearAllAdjustmentsAndOpening(data: FinanceData): Result<Unit> =
        guardWrite(OperationType.WRITE, "users/self/accounts") { uid ->
            data.accounts.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { acc ->
                    batch.update(
                        subCol(uid, "accounts").document(acc.id),
                        mapOf("s0" to 0L, "adj" to 0L, "updatedAt" to FieldValue.serverTimestamp()),
                    )
                }
                batch.commit().await()
            }
            deleteRefs(data.adjustments.map { subCol(uid, "adjustments").document(it.id) })
        }

    suspend fun deleteAllUserData(data: FinanceData): Result<Unit> =
        guardWrite(OperationType.DELETE, "users/self") { uid ->
            val allRefs = mutableListOf<DocumentReference>()
            data.accounts.forEach { allRefs.add(subCol(uid, "accounts").document(it.id)) }
            data.adjustments.forEach { allRefs.add(subCol(uid, "adjustments").document(it.id)) }
            data.transactions.forEach { allRefs.add(subCol(uid, "transactions").document(it.id)) }
            data.transfers.forEach { allRefs.add(subCol(uid, "transfers").document(it.id)) }
            data.liabilities.forEach { allRefs.add(subCol(uid, "liabilities").document(it.id)) }
            data.liabilityRecords.forEach { allRefs.add(subCol(uid, "liabilityRecords").document(it.id)) }
            data.savings.forEach { allRefs.add(subCol(uid, "savings").document(it.id)) }
            data.receivables.forEach { allRefs.add(subCol(uid, "receivables").document(it.id)) }
            data.receivablePayments.forEach { allRefs.add(subCol(uid, "receivablePayments").document(it.id)) }
            data.recurring.forEach { allRefs.add(subCol(uid, "recurring").document(it.id)) }
            data.budgets.forEach { allRefs.add(subCol(uid, "budgets").document(it.id)) }
            deleteRefs(allRefs)
        }

    suspend fun restoreFullSnapshot(current: FinanceData, incoming: FinanceData): Result<Unit> =
        guardWrite(OperationType.WRITE, "users/self") { uid ->
            val ts = FieldValue.serverTimestamp()
            val today = FinanceCalculator.todayStr()
            val defaultYm = today.take(7)

            // 1. Prepare and sanitize all writes FIRST so invalid data never wipes existing records.
            val settingsFields = mapOf<String, Any>(
                "pd" to incoming.settings.pd.coerceIn(1L, 31L),
                "pctM" to incoming.settings.pctM.coerceIn(0L, 100L),
                "pctH" to incoming.settings.pctH.coerceIn(0L, 100L),
                "pctD" to incoming.settings.pctD.coerceIn(0L, 100L),
                "sejak" to sanitizeOptDate(incoming.settings.sejak),
                "bk" to sanitizeOptDate(incoming.settings.bk),
                "updatedAt" to ts,
            )

            val writes = linkedMapOf<String, Pair<DocumentReference, Map<String, Any>>>()
            fun putWrite(col: String, id: String, data: Map<String, Any>) {
                val safeId = sanitizeDocId(id, "${col}_${writes.size}")
                writes["$col/$safeId"] = subCol(uid, col).document(safeId) to data
            }

            incoming.accounts.forEachIndexed { i, a ->
                val id = sanitizeDocId(a.id, "ac_$i")
                putWrite(
                    "accounts", id,
                    mapOf(
                        "userId" to uid,
                        "name" to a.name.trim().ifBlank { "Dompet" }.take(80),
                        "s0" to a.s0.coerceIn(-MAX_AMOUNT, MAX_AMOUNT),
                        "adj" to a.adj.coerceIn(-MAX_AMOUNT, MAX_AMOUNT),
                        "cekAt" to a.cekAt.coerceIn(0L, MAX_EPOCH_MS),
                        "createdAt" to ts,
                        "updatedAt" to ts,
                    ),
                )
            }
            incoming.adjustments.forEachIndexed { i, a ->
                val accId = a.accountId.trim().take(128)
                if (accId.isNotEmpty()) {
                    val id = sanitizeDocId(a.id, "adj_$i")
                    putWrite(
                        "adjustments", id,
                        mapOf(
                            "userId" to uid,
                            "accountId" to accId,
                            "d" to sanitizeDate(a.d, today),
                            "h" to a.h.take(10),
                            "a" to a.a.coerceIn(-MAX_AMOUNT, MAX_AMOUNT),
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }
            incoming.transactions.forEachIndexed { i, t ->
                val id = sanitizeDocId(t.id, "tx_$i")
                putWrite(
                    "transactions", id,
                    mapOf(
                        "userId" to uid,
                        "d" to sanitizeDate(t.d, today),
                        "h" to t.h.take(10),
                        "t" to if (t.t == "in") "in" else "out",
                        "c" to t.c.trim().ifBlank { "Lainnya" }.take(80),
                        "a" to t.a.coerceIn(0L, MAX_AMOUNT),
                        "n" to t.n.take(300),
                        "via" to t.via.take(60),
                        "ac" to t.ac.take(128),
                        "ob" to t.ob.take(128),
                        "sv" to t.sv.take(128),
                        "pi" to t.pi.take(128),
                        "pid" to t.pid.take(128),
                        "rc" to t.rc.take(128),
                        "ym" to sanitizeOptYm(t.ym),
                        "createdAt" to ts,
                        "updatedAt" to ts,
                    ),
                )
            }
            incoming.transfers.forEachIndexed { i, x ->
                val fromAcc = x.from.trim().take(128)
                val toAcc = x.to.trim().take(128)
                val amt = x.a.coerceIn(0L, MAX_AMOUNT)
                if (fromAcc.isNotEmpty() && toAcc.isNotEmpty() && fromAcc != toAcc && amt > 0L) {
                    val id = sanitizeDocId(x.id, "tr_$i")
                    putWrite(
                        "transfers", id,
                        mapOf(
                            "userId" to uid,
                            "d" to sanitizeDate(x.d, today),
                            "h" to x.h.take(10),
                            "from" to fromAcc,
                            "to" to toAcc,
                            "a" to amt,
                            "fee" to x.fee.coerceIn(0L, MAX_FEE),
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }
            incoming.liabilities.forEachIndexed { i, o ->
                val id = sanitizeDocId(o.id, "ob_$i")
                val safeK = if (o.k in listOf("tagihan", "cicilan", "hutang")) o.k else "tagihan"
                val safeRate = o.rate.takeIf { it.isFinite() }?.coerceIn(0.0, 1000.0) ?: 0.0
                putWrite(
                    "liabilities", id,
                    mapOf(
                        "userId" to uid,
                        "k" to safeK,
                        "n" to o.n.trim().ifBlank { "Tagihan" }.take(120),
                        "a" to o.a.coerceIn(0L, MAX_AMOUNT),
                        "day" to o.day.coerceIn(1L, 31L),
                        "start" to sanitizeOptYm(o.start),
                        "tenor" to o.tenor.coerceIn(0L, 1200L),
                        "paidN" to o.paidN.coerceIn(0L, 1200L),
                        "sisa" to o.sisa.coerceIn(-MAX_AMOUNT, MAX_AMOUNT),
                        "rate" to safeRate,
                        "ac" to o.ac.take(128),
                        "via" to o.via.take(60),
                        "note" to o.note.take(400),
                        "createdAt" to ts,
                        "updatedAt" to ts,
                    ),
                )
            }
            incoming.liabilityRecords.forEachIndexed { i, r ->
                val obId = r.obId.trim().take(128)
                val ym = sanitizeOptYm(r.ym)
                if (obId.isNotEmpty() && ym.isNotEmpty()) {
                    val id = sanitizeDocId(r.id, "rec_${i}_$ym")
                    putWrite(
                        "liabilityRecords", id,
                        mapOf(
                            "userId" to uid,
                            "obId" to obId,
                            "ym" to ym,
                            "paidTxId" to r.paidTxId.take(128),
                            "paidAmount" to r.paidAmount.coerceIn(0L, MAX_AMOUNT),
                            "due" to sanitizeOptDate(r.due),
                            "amt" to r.amt.coerceIn(0L, MAX_AMOUNT),
                            "via" to r.via.take(60),
                            "ac" to r.ac.take(128),
                            "note" to r.note.take(400),
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }
            incoming.savings.forEachIndexed { i, g ->
                val id = sanitizeDocId(g.id, "sv_$i")
                putWrite(
                    "savings", id,
                    mapOf(
                        "userId" to uid,
                        "n" to g.n.trim().ifBlank { "Tabungan" }.take(120),
                        "target" to g.target.coerceIn(0L, MAX_AMOUNT),
                        "s0" to g.s0.coerceIn(-MAX_AMOUNT, MAX_AMOUNT),
                        "dl" to sanitizeOptYm(g.dl),
                        "ac" to g.ac.take(128),
                        "createdAt" to ts,
                        "updatedAt" to ts,
                    ),
                )
            }
            incoming.receivables.forEachIndexed { i, p ->
                val tot = p.total.coerceIn(0L, MAX_AMOUNT)
                if (tot > 0L) {
                    val id = sanitizeDocId(p.id, "pi_$i")
                    putWrite(
                        "receivables", id,
                        mapOf(
                            "userId" to uid,
                            "n" to p.n.trim().ifBlank { "Peminjam" }.take(120),
                            "total" to tot,
                            "d" to sanitizeDate(p.d, today),
                            "due" to sanitizeOptDate(p.due),
                            "plan" to p.plan.coerceIn(0L, MAX_AMOUNT),
                            "note" to p.note.take(400),
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }
            incoming.receivablePayments.forEachIndexed { i, p ->
                val piId = p.piId.trim().take(128)
                val txId = p.txId.trim().take(128)
                val amt = p.a.coerceIn(0L, MAX_AMOUNT)
                if (piId.isNotEmpty() && txId.isNotEmpty() && amt > 0L) {
                    val id = sanitizeDocId(p.id, "pay_$i")
                    putWrite(
                        "receivablePayments", id,
                        mapOf(
                            "userId" to uid,
                            "piId" to piId,
                            "d" to sanitizeDate(p.d, today),
                            "a" to amt,
                            "txId" to txId,
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }
            incoming.recurring.forEachIndexed { i, r ->
                val amt = r.a.coerceIn(0L, MAX_AMOUNT)
                if (amt > 0L) {
                    val id = sanitizeDocId(r.id, "rc_$i")
                    val startYm = sanitizeOptYm(r.start).ifBlank { defaultYm }
                    val safeSkip = r.skipYms.map { sanitizeOptYm(it) }.filter { it.isNotEmpty() }.distinct().take(120)
                    putWrite(
                        "recurring", id,
                        mapOf(
                            "userId" to uid,
                            "t" to if (r.t == "out") "out" else "in",
                            "n" to r.n.trim().ifBlank { "Rutin" }.take(120),
                            "a" to amt,
                            "day" to r.day.coerceIn(1L, 31L),
                            "start" to startYm,
                            "c" to r.c.trim().ifBlank { if (r.t == "out") "Lainnya" else "Gaji" }.take(80),
                            "via" to r.via.take(60),
                            "ac" to r.ac.take(128),
                            "skipYms" to safeSkip,
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }
            incoming.budgets.forEachIndexed { i, b ->
                val cat = b.category.trim().take(80)
                val lim = b.limit.coerceIn(0L, MAX_AMOUNT)
                if (cat.isNotEmpty() && lim > 0L) {
                    val id = sanitizeDocId(b.id, "bud_$i")
                    putWrite(
                        "budgets", id,
                        mapOf(
                            "userId" to uid,
                            "category" to cat,
                            "limit" to lim,
                            "createdAt" to ts,
                            "updatedAt" to ts,
                        ),
                    )
                }
            }

            // 2. Delete existing subcollection docs directly from Firestore so every subcollection restore is a clean create (no createdAt collision).
            val toDelete = linkedMapOf<String, DocumentReference>()
            val collections = listOf(
                "accounts", "adjustments", "transactions", "transfers",
                "liabilities", "liabilityRecords", "savings", "receivables",
                "receivablePayments", "recurring", "budgets",
            )
            collections.forEach { col ->
                val snap = subCol(uid, col).get().await()
                snap.documents.forEach { doc -> toDelete[doc.reference.path] = doc.reference }
            }
            // Include any known IDs from in-memory snapshot too
            current.accounts.forEach { val r = subCol(uid, "accounts").document(it.id); toDelete[r.path] = r }
            current.adjustments.forEach { val r = subCol(uid, "adjustments").document(it.id); toDelete[r.path] = r }
            current.transactions.forEach { val r = subCol(uid, "transactions").document(it.id); toDelete[r.path] = r }
            current.transfers.forEach { val r = subCol(uid, "transfers").document(it.id); toDelete[r.path] = r }
            current.liabilities.forEach { val r = subCol(uid, "liabilities").document(it.id); toDelete[r.path] = r }
            current.liabilityRecords.forEach { val r = subCol(uid, "liabilityRecords").document(it.id); toDelete[r.path] = r }
            current.savings.forEach { val r = subCol(uid, "savings").document(it.id); toDelete[r.path] = r }
            current.receivables.forEach { val r = subCol(uid, "receivables").document(it.id); toDelete[r.path] = r }
            current.receivablePayments.forEach { val r = subCol(uid, "receivablePayments").document(it.id); toDelete[r.path] = r }
            current.recurring.forEach { val r = subCol(uid, "recurring").document(it.id); toDelete[r.path] = r }
            current.budgets.forEach { val r = subCol(uid, "budgets").document(it.id); toDelete[r.path] = r }
            deleteRefs(toDelete.values.toList())

            // 3. Update user settings while preserving immutable createdAt if users/{uid} already exists.
            val uRef = userDoc(uid)
            val uSnap = uRef.get().await()
            if (uSnap.exists()) {
                uRef.update(settingsFields).await()
            } else {
                uRef.set(settingsFields + mapOf("userId" to uid, "createdAt" to ts)).await()
            }

            // 4. Write sanitized subcollection documents in safe batches.
            writes.values.toList().chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, map) -> batch.set(ref, map) }
                batch.commit().await()
            }
        }

    private companion object {
        const val MAX_AMOUNT = 100_000_000_000_000L
        const val MAX_FEE = 1_000_000_000_000L
        const val MAX_EPOCH_MS = 9_999_999_999_999L
        val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        val YM_REGEX = Regex("^\\d{4}-\\d{2}$")
        val NON_ID_CHARS = Regex("[^a-zA-Z0-9_\\-]")

        fun sanitizeDocId(raw: String, fallback: String): String {
            val cleaned = raw.replace(NON_ID_CHARS, "_").take(128)
            return cleaned.ifBlank { fallback.replace(NON_ID_CHARS, "_").take(128).ifBlank { "doc_0" } }
        }

        fun sanitizeOptDate(raw: String): String {
            val candidate = raw.trim().take(10)
            return if (DATE_REGEX.matches(candidate)) candidate else ""
        }

        fun sanitizeDate(raw: String, fallback: String): String =
            sanitizeOptDate(raw).ifBlank { fallback }

        fun sanitizeOptYm(raw: String): String {
            val candidate = raw.trim().take(7)
            return if (YM_REGEX.matches(candidate)) candidate else ""
        }
    }
}
