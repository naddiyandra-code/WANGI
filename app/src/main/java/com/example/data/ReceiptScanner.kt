package com.example.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ParsedReceipt(
    val amount: Long? = null,
    val date: String? = null,
    val time: String? = null,
    val merchant: String? = null,
    val category: String? = null,
    val via: String? = null,
    val rawText: String = "",
)

object ReceiptScanner {
    private val MONTH_MAP = mapOf(
        "jan" to 1, "januari" to 1, "january" to 1,
        "feb" to 2, "februari" to 2, "february" to 2,
        "mar" to 3, "maret" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "mei" to 5, "may" to 5,
        "jun" to 6, "juni" to 6, "june" to 6,
        "jul" to 7, "juli" to 7, "july" to 7,
        "agu" to 8, "agt" to 8, "aug" to 8, "agustus" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "okt" to 10, "oct" to 10, "oktober" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "des" to 12, "dec" to 12, "desember" to 12, "december" to 12,
    )

    private val MONEY_REGEX = Regex("""(?:rp\.?\s*|idr\s*)?(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d{4,9}(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val DATE_DMY_REGEX = Regex("""\b(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})\b""")
    private val DATE_YMD_REGEX = Regex("""\b(20\d{2})[/\-.](\d{1,2})[/\-.](\d{1,2})\b""")
    private val DATE_TEXT_REGEX = Regex("""\b(\d{1,2})\s+([A-Za-z]{3,10})[.,]?\s+(20\d{2}|\d{2})\b""")
    private val TIME_REGEX = Regex("""\b([01]?\d|2[0-3])[:.]([0-5]\d)\b""")

    private val EXCLUDED_AMOUNT_KEYWORDS = listOf(
        "kembali", "kembalian", "change", "tunai", "cash", "tender",
        "hemat", "diskon", "disc", "discount", "ppn", "pajak", "tax",
        "service", "qty", "poin", "point", "saldo", "telp", "wa ", "hp",
        "npwp", "no.", "no ", "ref", "kode", "voucher", "member",
    )

    private val MERCHANT_NOISE_KEYWORDS = listOf(
        "selamat", "welcome", "terima kasih", "thank you", "struk", "receipt",
        "invoice", "nota", "jl.", "jalan", "telp", "tlp", "phone", "npwp",
        "kasir", "cashier", "tanggal", "date", "waktu", "time", "www.",
        "http", "ig:", "instagram", "twitter", "tiktok", "copy", "reprint",
    )

    fun createCameraOutputUri(context: Context): Uri {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        // Clean older temp receipt files so cache stays tidy
        dir.listFiles()?.forEach { file ->
            if (System.currentTimeMillis() - file.lastModified() > 3_600_000L) {
                file.delete()
            }
        }
        val imageFile = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile,
        )
    }

    suspend fun scanReceiptUri(context: Context, uri: Uri): Result<ParsedReceipt> =
        withContext(Dispatchers.IO) {
            runCatching {
                val image = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                try {
                    val recognized = suspendCancellableCoroutine { cont ->
                        recognizer.process(image)
                            .addOnSuccessListener { visionText ->
                                if (cont.isActive) cont.resume(visionText.text)
                            }
                            .addOnFailureListener { e ->
                                if (cont.isActive) cont.resumeWithException(e)
                            }
                    }
                    parseReceiptText(recognized)
                } finally {
                    recognizer.close()
                }
            }
        }

    fun parseReceiptText(rawText: String): ParsedReceipt {
        val lines = rawText
            .lines()
            .map { it.trim().replace(Regex("""\s+"""), " ") }
            .filter { it.isNotBlank() }

        val amount = extractTotalAmount(lines)
        val date = extractDate(lines)
        val time = extractTime(lines)
        val merchant = extractMerchant(lines)
        val combinedLower = (merchant.orEmpty() + " " + rawText).lowercase(Locale.ROOT)
        val category = guessCategory(combinedLower)
        val via = guessPaymentMethod(rawText.lowercase(Locale.ROOT))

        return ParsedReceipt(
            amount = amount,
            date = date,
            time = time,
            merchant = merchant,
            category = category,
            via = via,
            rawText = rawText,
        )
    }

    private fun extractTotalAmount(lines: List<String>): Long? {
        var bestScore = -1
        var bestAmount: Long? = null

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.ROOT)
            val isExcluded = EXCLUDED_AMOUNT_KEYWORDS.any { lower.contains(it) }
            val keywordScore = when {
                isExcluded -> -1
                lower.contains("grand total") || lower.contains("grandtotal") -> 6
                lower.contains("total bayar") || lower.contains("total tagihan") ||
                    lower.contains("total belanja") || lower.contains("amount due") ||
                    lower.contains("jumlah bayar") -> 5
                Regex("""\btotal\b|\btot\b|\bjumlah\b|\btagihan\b|\bbayar\b""").containsMatchIn(lower) &&
                    !lower.contains("subtotal") && !lower.contains("sub total") &&
                    !lower.contains("total item") && !lower.contains("total qty") -> 4
                lower.contains("subtotal") || lower.contains("sub total") || lower.contains("sub-total") -> 2
                else -> 0
            }

            if (keywordScore < 0) return@forEachIndexed

            val candidates = parseAmountsFromLine(line).toMutableList()
            // Thermal receipts often print "TOTAL" on one line and the number on the next line.
            if (candidates.isEmpty() && keywordScore >= 4 && idx + 1 < lines.size) {
                val nextLower = lines[idx + 1].lowercase(Locale.ROOT)
                if (EXCLUDED_AMOUNT_KEYWORDS.none { nextLower.contains(it) }) {
                    candidates += parseAmountsFromLine(lines[idx + 1])
                }
            }

            val chosen = candidates.maxOrNull() ?: return@forEachIndexed
            val score = if (keywordScore > 0) keywordScore else 1
            if (score > bestScore || (score == bestScore && (bestAmount == null || chosen > bestAmount))) {
                bestScore = score
                bestAmount = chosen
            }
        }

        return bestAmount
    }

    private fun parseAmountsFromLine(line: String): List<Long> {
        val result = mutableListOf<Long>()
        MONEY_REGEX.findAll(line).forEach { match ->
            val raw = match.groupValues[1]
            val parsed = parseRupiahToken(raw)
            if (parsed != null && parsed in 500L..500_000_000L) {
                result.add(parsed)
            }
        }
        return result
    }

    private fun parseRupiahToken(token: String): Long? {
        var cleaned = token.trim()
        // Drop decimal cents like ".00" or ",00"
        cleaned = when {
            cleaned.matches(Regex(""".*[.,]\d{2}$""")) &&
                (cleaned.count { it == '.' } + cleaned.count { it == ',' } >= 2 ||
                    cleaned.endsWith(".00") || cleaned.endsWith(",00")) -> {
                cleaned.dropLast(3)
            }
            cleaned.matches(Regex(""".*[.,]\d{1}$""")) -> cleaned.dropLast(2)
            else -> cleaned
        }
        val digitsOnly = cleaned.filter { it.isDigit() }
        if (digitsOnly.isEmpty() || digitsOnly.length > 10) return null
        return digitsOnly.toLongOrNull()
    }

    private fun extractDate(lines: List<String>): String? {
        for (line in lines) {
            DATE_YMD_REGEX.find(line)?.let { m ->
                val y = m.groupValues[1].toIntOrNull()
                val mo = m.groupValues[2].toIntOrNull()
                val d = m.groupValues[3].toIntOrNull()
                if (isValidDate(y, mo, d)) return formatDate(y!!, mo!!, d!!)
            }
            DATE_TEXT_REGEX.find(line)?.let { m ->
                val d = m.groupValues[1].toIntOrNull()
                val mo = MONTH_MAP[m.groupValues[2].lowercase(Locale.ROOT)]
                val rawY = m.groupValues[3].toIntOrNull()
                val y = rawY?.let { if (it < 100) 2000 + it else it }
                if (isValidDate(y, mo, d)) return formatDate(y!!, mo!!, d!!)
            }
            DATE_DMY_REGEX.find(line)?.let { m ->
                val d = m.groupValues[1].toIntOrNull()
                val mo = m.groupValues[2].toIntOrNull()
                val rawY = m.groupValues[3].toIntOrNull()
                val y = rawY?.let { if (it < 100) 2000 + it else it }
                if (isValidDate(y, mo, d)) return formatDate(y!!, mo!!, d!!)
            }
        }
        return null
    }

    private fun isValidDate(year: Int?, month: Int?, day: Int?): Boolean {
        if (year == null || month == null || day == null) return false
        return year in 2018..2035 && month in 1..12 && day in 1..31
    }

    private fun formatDate(year: Int, month: Int, day: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    private fun extractTime(lines: List<String>): String? {
        for (line in lines) {
            val match = TIME_REGEX.find(line) ?: continue
            val hh = match.groupValues[1].toIntOrNull() ?: continue
            val mm = match.groupValues[2].toIntOrNull() ?: continue
            if (hh in 0..23 && mm in 0..59) {
                return String.format(Locale.US, "%02d:%02d", hh, mm)
            }
        }
        return null
    }

    private fun extractMerchant(lines: List<String>): String? {
        return lines.take(6).firstOrNull { line ->
            val lower = line.lowercase(Locale.ROOT)
            val letterCount = line.count { it.isLetter() }
            letterCount >= 3 &&
                line.length in 3..42 &&
                MERCHANT_NOISE_KEYWORDS.none { lower.contains(it) } &&
                !DATE_DMY_REGEX.containsMatchIn(line) &&
                !DATE_YMD_REGEX.containsMatchIn(line)
        }?.take(42)
    }

    private fun guessCategory(lower: String): String? = when {
        listOf(
            "kopi", "coffee", "cafe", "resto", "restaurant", "warung", "bakso", "mie",
            "nasi", "ayam", "bebek", "pizza", "burger", "starbucks", "kfc", "mcd",
            "hokben", "solaria", "mixue", "chatime", "fore", "kenangan", "janji jiwa",
            "bakery", "roti", "makan", "snack", "boba", "soto", "sate", "ramen", "sushi",
            "dapur", "kitchen", "martabak", "dimsum", "padang", "geprek", "teh",
        ).any { lower.contains(it) } -> "Makan"

        listOf(
            "pertamina", "shell", "spbu", "bensin", "bbm", "parkir", "parking", "tol",
            "grab", "gojek", "maxim", "bluebird", "taxi", "taksi", "kai", "mrt", "krl",
            "transjakarta", "kereta", "pesawat", "travel", "tiket", "bengkel", "oli",
        ).any { lower.contains(it) } -> "Transport"

        listOf(
            "apotek", "apotik", "kimia farma", "k-24", "k24", "guardian", "watsons",
            "dokter", "klinik", "rumah sakit", "rs ", "obat", "farmasi", "optik", "gigi",
            "lab ", "halodoc",
        ).any { lower.contains(it) } -> "Kesehatan"

        listOf(
            "bioskop", "xxi", "cgv", "cinepolis", "cinema", "karaoke", "timezone",
            "game", "steam", "spotify", "netflix", "wisata", "hotel", "tiket masuk",
        ).any { lower.contains(it) } -> "Hiburan"

        listOf(
            "gramedia", "toko buku", "buku", "kursus", "spp", "sekolah", "kampus",
            "universitas", "les ", "seminar", "workshop",
        ).any { lower.contains(it) } -> "Pendidikan"

        listOf(
            "indomaret", "alfamart", "alfamidi", "superindo", "super indo", "transmart",
            "hypermart", "lotte", "hero", "ikea", "ace ", "mr.diy", "mr diy", "miniso",
            "sociolla", "uniqlo", "h&m", "zara", "shopee", "tokopedia", "lazada", "blibli",
            "pasar", "swalayan", "minimarket", "mart", "market", "store", "shop",
        ).any { lower.contains(it) } -> "Belanja"

        else -> null
    }

    private fun guessPaymentMethod(lower: String): String? = when {
        lower.contains("qris") -> "QRIS"
        lower.contains("gopay") || lower.contains("go-pay") -> "GoPay"
        lower.contains("shopeepay") || lower.contains("spay") -> "ShopeePay"
        lower.contains("ovo") -> "OVO"
        lower.contains("dana") -> "DANA"
        lower.contains("paylater") -> "Paylater"
        lower.contains("kredit") || lower.contains("credit") || lower.contains("visa") ||
            lower.contains("mastercard") -> "Kartu Kredit"
        lower.contains("debit") || lower.contains("edc") -> "Kartu Debit"
        lower.contains("transfer") || lower.contains("virtual account") -> "Transfer Bank"
        lower.contains("tunai") || lower.contains("cash") -> "Tunai"
        else -> null
    }
}
