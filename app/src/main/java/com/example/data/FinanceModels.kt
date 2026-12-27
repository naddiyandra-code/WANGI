package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pd: Long = 1L,
    val pctM: Long = 50L,
    val pctH: Long = 20L,
    val pctD: Long = 20L,
    val sejak: String = "",
    val bk: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AccountItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val s0: Long = 0L,
    val adj: Long = 0L,
    val cekAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AccountAdjustment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val d: String = "",
    val h: String = "",
    val a: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TransactionItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val d: String = "",
    val h: String = "",
    val t: String = "out",
    val c: String = "Makan",
    val a: Long = 0L,
    val n: String = "",
    val via: String = "",
    val ac: String = "",
    val ob: String = "",
    val sv: String = "",
    val pi: String = "",
    val pid: String = "",
    val rc: String = "",
    val ym: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TransferItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val d: String = "",
    val h: String = "",
    val from: String = "",
    val to: String = "",
    val a: Long = 0L,
    val fee: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LiabilityItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val k: String = "tagihan",
    val n: String = "",
    val a: Long = 0L,
    val day: Long = 1L,
    val start: String = "",
    val tenor: Long = 0L,
    val paidN: Long = 0L,
    val sisa: Long = 0L,
    val rate: Double = 0.0,
    val ac: String = "",
    val via: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LiabilityRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val obId: String = "",
    val ym: String = "",
    val paidTxId: String = "",
    val paidAmount: Long = 0L,
    val due: String = "",
    val amt: Long = 0L,
    val via: String = "",
    val ac: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val n: String = "",
    val target: Long = 0L,
    val s0: Long = 0L,
    val dl: String = "",
    val ac: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReceivableItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val n: String = "",
    val total: Long = 0L,
    val d: String = "",
    val due: String = "",
    val plan: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReceivablePayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val piId: String = "",
    val d: String = "",
    val a: Long = 0L,
    val txId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RecurringRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val t: String = "in",
    val n: String = "",
    val a: Long = 0L,
    val day: Long = 25L,
    val start: String = "",
    val c: String = "Gaji",
    val via: String = "",
    val ac: String = "",
    val skipYms: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CategoryBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val limit: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class FinanceData(
    val settings: UserSettings = UserSettings(),
    val accounts: List<AccountItem> = emptyList(),
    val adjustments: List<AccountAdjustment> = emptyList(),
    val transactions: List<TransactionItem> = emptyList(),
    val transfers: List<TransferItem> = emptyList(),
    val liabilities: List<LiabilityItem> = emptyList(),
    val liabilityRecords: List<LiabilityRecord> = emptyList(),
    val savings: List<SavingsGoal> = emptyList(),
    val receivables: List<ReceivableItem> = emptyList(),
    val receivablePayments: List<ReceivablePayment> = emptyList(),
    val recurring: List<RecurringRule> = emptyList(),
    val budgets: List<CategoryBudget> = emptyList(),
) {
    fun accountName(id: String): String = accounts.firstOrNull { it.id == id }?.name.orEmpty()
    fun hasAccount(id: String): Boolean = id.isNotBlank() && accounts.any { it.id == id }
    fun recordFor(obId: String, ym: String): LiabilityRecord? =
        liabilityRecords.firstOrNull { it.obId == obId && it.ym == ym }
    fun paymentsFor(piId: String): List<ReceivablePayment> =
        receivablePayments.filter { it.piId == piId }.sortedByDescending { it.d }
    fun adjustmentsFor(accountId: String): List<AccountAdjustment> =
        adjustments.filter { it.accountId == accountId }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object WangiDefaults {
    val CATEGORIES = listOf(
        "Makan",
        "Transport",
        "Belanja",
        "Hiburan",
        "Kesehatan",
        "Pendidikan",
        "Dana Darurat",
        "Gaji",
        "Lainnya",
    )

    val PAYMENT_METHODS = listOf(
        "Tunai",
        "Transfer Bank",
        "QRIS",
        "Kartu Debit",
        "Kartu Kredit",
        "Autodebet",
        "GoPay",
        "OVO",
        "DANA",
        "ShopeePay",
        "Paylater",
        "Lainnya",
    )

    fun liabilityLabel(kind: String): String = when (kind) {
        "cicilan" -> "Cicilan"
        "hutang" -> "Utang"
        else -> "Tagihan"
    }
}
