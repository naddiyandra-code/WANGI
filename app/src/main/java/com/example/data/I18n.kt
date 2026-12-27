package com.example.data

class WangiStrings(val lang: AppLang) {
    val isEn: Boolean get() = lang == AppLang.EN
    fun t(id: String, en: String): String = if (isEn) en else id

    fun categoryLabel(raw: String): String = if (isEn) when (raw) {
        "Makan" -> "Food & Coffee"
        "Transport" -> "Transport"
        "Belanja" -> "Shopping"
        "Hiburan" -> "Fun & Hangouts"
        "Kesehatan" -> "Health"
        "Pendidikan" -> "Education"
        "Dana Darurat" -> "Emergency Fund"
        "Gaji" -> "Paycheck"
        "Lainnya" -> "Other"
        "Tagihan" -> "Bills"
        "Cicilan" -> "Installments"
        "Utang" -> "Debt"
        "Tarik Tabungan" -> "Savings Withdrawal"
        "Tabungan" -> "Savings"
        "Piutang" -> "Receivables"
        else -> raw
    } else when (raw) {
        "Makan" -> "Makan & Ngopi"
        "Belanja" -> "Belanja & Checkout"
        "Hiburan" -> "Healing & Seru-seruan"
        "Gaji" -> "Gaji & Cuan"
        "Tagihan" -> "Tagihan"
        "Cicilan" -> "Cicilan"
        "Utang" -> "Utang"
        "Tarik Tabungan" -> "Tarik Tabungan"
        "Tabungan" -> "Nabung"
        "Piutang" -> "Piutang"
        else -> raw
    }

    fun viaLabel(raw: String): String = if (!isEn) {
        if (raw.isBlank()) "Belum dipilih" else raw
    } else when (raw) {
        "" -> "Not picked"
        "Tunai" -> "Cash"
        "Transfer Bank" -> "Bank Transfer"
        "Kartu Debit" -> "Debit Card"
        "Kartu Kredit" -> "Credit Card"
        "Autodebet" -> "Auto Debit"
        "Lainnya" -> "Other"
        else -> raw
    }

    fun liabilityLabel(kind: String): String = when (kind) {
        "cicilan" -> t("Cicilan", "Installments")
        "hutang" -> t("Utang", "Debt")
        else -> t("Tagihan", "Bills")
    }

    fun liabilityGroupLabel(kind: String): String = when (kind) {
        "cicilan" -> t("Cicilan aktif", "Active installments")
        "hutang" -> t("Utang", "Debt")
        else -> t("Tagihan bulanan", "Monthly bills")
    }
}
