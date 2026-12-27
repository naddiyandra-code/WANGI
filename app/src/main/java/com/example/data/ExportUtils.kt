package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.CRC32
import kotlin.math.roundToLong

object ExportUtils {

    private fun xmlEscape(s: String): String = s
        .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun colLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.insert(0, ('A'.code + (i % 26)).toChar())
            i = (i / 26) - 1
        }
        return sb.toString()
    }

    private fun excelDateSerial(ymd: String): Long? {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(ymd)) return null
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val ms = sdf.parse(ymd)?.time ?: return null
        val epoch = sdf.parse("1899-12-30")?.time ?: return null
        return ((ms - epoch) / 86_400_000.0).roundToLong()
    }

    private data class XlsxSheet(
        val name: String,
        val rows: List<List<Any?>>,
        val headerRow: Int = 0,
        val widths: List<Int> = emptyList(),
    )

    private fun zipStore(entries: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        val centralDir = ByteArrayOutputStream()
        var offset = 0

        fun le(vararg pairs: Pair<Int, Int>): ByteArray {
            val buf = ByteBuffer.allocate(pairs.sumOf { it.second }).order(ByteOrder.LITTLE_ENDIAN)
            pairs.forEach { (v, n) ->
                when (n) {
                    2 -> buf.putShort(v.toShort())
                    4 -> buf.putInt(v)
                }
            }
            return buf.array()
        }

        entries.forEach { (name, content) ->
            val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
            val dataBytes = content.toByteArray(StandardCharsets.UTF_8)
            val crc = CRC32().apply { update(dataBytes) }.value.toInt()
            val meta = arrayOf(
                20 to 2, 0x800 to 2, 0 to 2, 0 to 2, 33 to 2,
                crc to 4, dataBytes.size to 4, dataBytes.size to 4,
                nameBytes.size to 2, 0 to 2,
            )
            out.write(le(0x04034b50 to 4, *meta))
            out.write(nameBytes)
            out.write(dataBytes)

            centralDir.write(
                le(
                    0x02014b50 to 4, 20 to 2, *meta,
                    0 to 2, 0 to 2, 0 to 2, 0 to 4, offset to 4,
                )
            )
            centralDir.write(nameBytes)
            offset += 30 + nameBytes.size + dataBytes.size
        }

        val dirBytes = centralDir.toByteArray()
        out.write(dirBytes)
        out.write(
            le(
                0x06054b50 to 4, 0 to 4, entries.size to 2,
                entries.size to 2, dirBytes.size to 4, offset to 4, 0 to 2,
            )
        )
        return out.toByteArray()
    }

    private fun buildXlsx(sheets: List<XlsxSheet>): ByteArray {
        val h = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
        val ns = "http://schemas.openxmlformats.org/"
        val m = "${ns}spreadsheetml/2006/main"
        val or = "${ns}officeDocument/2006/relationships"
        val ct = "application/vnd.openxmlformats-officedocument.spreadsheetml."

        fun cellXml(v: Any?, ref: String, isHead: Boolean): String {
            if (v == null || v == "") return ""
            if (v is Number) return """<c r="$ref" s="2"><v>$v</v></c>"""
            val str = v.toString()
            if (!isHead) {
                val serial = excelDateSerial(str)
                if (serial != null) return """<c r="$ref" s="3"><v>$serial</v></c>"""
            }
            return """<c r="$ref" t="inlineStr"${if (isHead) """ s="1"""" else ""}><is><t xml:space="preserve">${xmlEscape(str)}</t></is></c>"""
        }

        fun sheetXml(sheet: XlsxSheet): String {
            val cols = if (sheet.widths.isNotEmpty()) sheet.widths else List(sheet.rows.maxOfOrNull { it.size } ?: 1) { 18 }
            val colXml = cols.mapIndexed { i, w -> """<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""" }.joinToString("")
            val rowsXml = sheet.rows.mapIndexed { y, r ->
                val cells = r.mapIndexed { x, v -> cellXml(v, "${colLetter(x)}${y + 1}", y == sheet.headerRow) }.joinToString("")
                """<row r="${y + 1}">$cells</row>"""
            }.joinToString("")
            return """$h<worksheet xmlns="$m"><sheetViews><sheetView workbookViewId="0"><pane ySplit="${sheet.headerRow + 1}" topLeftCell="A${sheet.headerRow + 2}" state="frozen"/></sheetView></sheetViews><cols>$colXml</cols><sheetData>$rowsXml</sheetData></worksheet>"""
        }

        val overrides = sheets.indices.joinToString("") { i ->
            """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="${ct}worksheet+xml"/>"""
        }
        val sheetDefs = sheets.mapIndexed { i, s ->
            """<sheet name="${xmlEscape(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
        }.joinToString("")
        val relDefs = sheets.indices.joinToString("") { i ->
            """<Relationship Id="rId${i + 1}" Type="$or/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
        }

        val entries = mutableListOf(
            "[Content_Types].xml" to """$h<Types xmlns="${ns}package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="${ct}sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="${ct}styles+xml"/>$overrides</Types>""",
            "_rels/.rels" to """$h<Relationships xmlns="${ns}package/2006/relationships"><Relationship Id="rId1" Type="$or/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """$h<workbook xmlns="$m" xmlns:r="$or"><sheets>$sheetDefs</sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """$h<Relationships xmlns="${ns}package/2006/relationships">$relDefs<Relationship Id="rId${sheets.size + 1}" Type="$or/styles" Target="styles.xml"/></Relationships>""",
            "xl/styles.xml" to """$h<styleSheet xmlns="$m"><fonts count="2"><font><sz val="11"/><name val="Arial"/></font><font><b/><sz val="11"/><name val="Arial"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="4"><xf/><xf fontId="1" applyFont="1"/><xf numFmtId="3" applyNumberFormat="1"/><xf numFmtId="15" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""",
        )
        sheets.forEachIndexed { i, s -> entries.add("xl/worksheets/sheet${i + 1}.xml" to sheetXml(s)) }
        return zipStore(entries)
    }

    fun exportAllXlsx(data: FinanceData, s: WangiStrings): ByteArray {
        val sortedTx = data.transactions.sortedWith(compareBy({ it.d }, { it.h }))
        val sortedTr = data.transfers.sortedWith(compareBy({ it.d }, { it.h }))
        val sheets = listOf(
            XlsxSheet(
                name = s.t("Transaksi", "Transactions"),
                rows = listOf(
                    listOf(s.t("Tanggal", "Date"), s.t("Jenis", "Type"), s.t("Kategori", "Category"), s.t("Catatan", "Notes"), "Via", s.t("Akun", "Account"), s.t("Jumlah", "Amount"))
                ) + sortedTx.map {
                    listOf(
                        it.d,
                        if (it.t == "in") s.t("Pendapatan", "Income") else s.t("Pengeluaran", "Expenses"),
                        s.categoryLabel(it.c),
                        it.n,
                        s.viaLabel(it.via),
                        data.accountName(it.ac),
                        it.a,
                    )
                },
            ),
            XlsxSheet(
                name = s.t("Akun", "Accounts"),
                rows = listOf(listOf(s.t("Akun", "Account"), s.t("Saldo", "Balance"), s.t("Di tabungan", "In savings"))) +
                    data.accounts.map { acc ->
                        listOf(
                            acc.name,
                            FinanceCalculator.accountBalance(data, acc.id),
                            data.savings.filter { it.ac == acc.id }.sumOf { FinanceCalculator.savingsSaved(data, it) },
                        )
                    },
            ),
            XlsxSheet(
                name = s.t("Pindah saldo", "Transfers"),
                rows = listOf(listOf(s.t("Tanggal", "Date"), s.t("Dari", "From"), s.t("Ke", "To"), s.t("Jumlah", "Amount"), s.t("Biaya admin", "Admin fee"))) +
                    sortedTr.map { listOf(it.d, data.accountName(it.from), data.accountName(it.to), it.a, it.fee) },
            ),
            XlsxSheet(
                name = s.t("Liabilitas", "Liabilities"),
                rows = listOf(
                    listOf(
                        s.t("Jenis", "Type"), s.t("Nama", "Name"), s.t("Per bulan", "Per month"),
                        s.t("Tanggal jatuh tempo", "Due day"), "Tenor", s.t("Sudah dibayar", "Payments made"),
                        s.t("Sisa utang", "Remaining debt"),
                    )
                ) + data.liabilities.map { o ->
                    listOf(
                        s.liabilityLabel(o.k), o.n, o.a, o.day,
                        if (o.k == "cicilan") o.tenor else "",
                        if (o.k == "cicilan") o.paidN else "",
                        if (o.k == "hutang") o.sisa else "",
                    )
                },
            ),
            XlsxSheet(
                name = s.t("Pembayaran", "Payments"),
                rows = listOf(listOf(s.t("Bulan", "Month"), s.t("Nama", "Name"), s.t("Jumlah", "Amount"))) +
                    data.liabilityRecords.filter { it.paidTxId.isNotBlank() }.sortedBy { it.ym }.map { rec ->
                        val name = data.liabilities.firstOrNull { it.id == rec.obId }?.n.orEmpty()
                        listOf(rec.ym, name, rec.paidAmount)
                    },
            ),
            XlsxSheet(
                name = s.t("Tabungan", "Savings"),
                rows = listOf(listOf(s.t("Nama", "Name"), s.t("Terkumpul", "Saved"), "Target", s.t("Akun", "Account"))) +
                    data.savings.map { g -> listOf(g.n, FinanceCalculator.savingsSaved(data, g), if (g.target > 0) g.target else "", data.accountName(g.ac)) },
            ),
            XlsxSheet(
                name = s.t("Piutang", "Receivables"),
                rows = listOf(listOf(s.t("Peminjam", "Borrower"), s.t("Tanggal", "Date"), s.t("Dipinjamkan", "Lent"), s.t("Sudah diterima", "Received"), s.t("Sisa", "Remaining"))) +
                    data.receivables.map { p -> listOf(p.n, p.d, p.total, FinanceCalculator.receivableReceived(data, p), FinanceCalculator.receivableRemaining(data, p)) },
            ),
        )
        return buildXlsx(sheets)
    }

    fun exportStatementXlsx(data: FinanceData, from: String, to: String, s: WangiStrings): ByteArray {
        val used = mutableSetOf<String>()
        val sheets = data.accounts.map { acc ->
            data class Mov(val d: String, val desc: String, val outAmt: Long, val inAmt: Long)
            val movs = mutableListOf<Mov>()
            data.transactions.filter { it.ac == acc.id && it.d >= from && it.d <= to }.forEach { t ->
                val desc = listOf(s.categoryLabel(t.c), t.n).filter { it.isNotBlank() }.joinToString(" - ")
                movs.add(Mov(t.d, desc, if (t.t == "out") t.a else 0L, if (t.t == "in") t.a else 0L))
            }
            data.transfers.filter { it.d >= from && it.d <= to }.forEach { tr ->
                if (tr.from == acc.id) {
                    movs.add(Mov(tr.d, "${s.t("Transfer ke", "Transfer to")} ${data.accountName(tr.to)}", tr.a, 0L))
                    if (tr.fee > 0L) movs.add(Mov(tr.d, s.t("Biaya admin", "Admin fee"), tr.fee, 0L))
                }
                if (tr.to == acc.id) {
                    movs.add(Mov(tr.d, "${s.t("Transfer dari", "Transfer from")} ${data.accountName(tr.from)}", 0L, tr.a))
                }
            }
            data.adjustmentsFor(acc.id).filter { it.d >= from && it.d <= to }.forEach { adj ->
                movs.add(Mov(adj.d, s.t("Penyesuaian saldo", "Balance adjustment"), if (adj.a < 0) -adj.a else 0L, if (adj.a > 0) adj.a else 0L))
            }
            movs.sortBy { it.d }
            val aw = FinanceCalculator.accountFlow(data, acc.id, from, to).aw
            var bal = aw
            var totalOut = 0L
            var totalIn = 0L
            val bodyRows = movs.map { m ->
                bal += m.inAmt - m.outAmt
                totalOut += m.outAmt
                totalIn += m.inAmt
                listOf(m.d, m.desc, if (m.outAmt > 0) m.outAmt else "", if (m.inAmt > 0) m.inAmt else "", bal)
            }
            val base = acc.name.replace(Regex("[\\[\\]:*?/\\\\']"), " ").trim().ifBlank { s.t("Akun", "Account") }.take(27)
            var name = base
            var i = 2
            while (used.contains(name.lowercase(Locale.ROOT)) || name.equals("history", ignoreCase = true)) {
                name = "$base ${i++}"
            }
            used.add(name.lowercase(Locale.ROOT))
            val rows = listOf(
                listOf(s.t("Rekening koran", "Account statement"), acc.name),
                listOf(s.t("Periode", "Period"), "${FinanceCalculator.formatDateShort(from, s.lang)} - ${FinanceCalculator.formatDateShort(to, s.lang)}"),
                emptyList(),
                listOf(s.t("Tanggal", "Date"), s.t("Keterangan", "Description"), s.t("Debit (keluar)", "Debit (out)"), s.t("Kredit (masuk)", "Credit (in)"), s.t("Saldo", "Balance")),
                listOf(from, s.t("Saldo awal", "Opening balance"), "", "", aw),
            ) + bodyRows + listOf(
                listOf("", s.t("Total mutasi", "Total movements"), totalOut, totalIn, ""),
                listOf("", s.t("Saldo akhir", "Closing balance"), "", "", bal),
            )
            XlsxSheet(name = name, rows = rows, headerRow = 3, widths = listOf(18, 40, 18, 18, 18))
        }
        return buildXlsx(sheets)
    }

    fun exportCsv(data: FinanceData, s: WangiStrings): String {
        fun q(raw: String): String {
            var x = raw
            if (x.isNotEmpty() && x[0] in listOf('=', '+', '-', '@')) x = "'$x"
            return "\"${x.replace("\"", "\"\"")}\""
        }
        val header = if (s.isEn) {
            listOf("Date", "Type", "Category", "Notes", "Via", "Account", "Amount")
        } else {
            listOf("Tanggal", "Jenis", "Kategori", "Catatan", "Via", "Akun", "Jumlah")
        }
        val sb = StringBuilder("\uFEFF")
        sb.append(header.joinToString(";") { q(it) }).append("\r\n")
        data.transactions.sortedBy { it.d }.forEach { t ->
            val typeStr = if (t.t == "in") s.t("Pendapatan", "Income") else s.t("Pengeluaran", "Expenses")
            val fields = listOf(
                q(t.d),
                q(typeStr),
                q(s.categoryLabel(t.c)),
                q(t.n),
                q(s.viaLabel(t.via)),
                q(data.accountName(t.ac)),
                t.a.toString(),
            )
            sb.append(fields.joinToString(";")).append("\r\n")
        }
        return sb.toString()
    }

    fun exportIcs(data: FinanceData, s: WangiStrings, today: String = FinanceCalculator.todayStr()): String? {
        val events = mutableListOf<String>()
        fun clean(x: String) = x.replace(Regex("[\\\\;,]")) { "\\${it.value}" }.replace("\n", " ")
        val ini = today.take(7)
        val stamp = today.replace("-", "") + "T000000Z"

        data.liabilities.forEach { ob ->
            var remaining = when (ob.k) {
                "cicilan" -> (ob.tenor - ob.paidN).toInt().coerceAtLeast(0)
                "hutang" -> if (ob.a > 0) kotlin.math.ceil(ob.sisa.toDouble() / ob.a).toInt().coerceAtLeast(0) else 0
                else -> 12
            }
            var y = ini.substring(0, 4).toInt()
            var m = ini.substring(5, 7).toInt()
            var guard = 0
            while (guard++ < 120 && remaining > 0) {
                val ym = "%04d-%02d".format(Locale.US, y, m)
                m++
                if (m > 12) { m = 1; y++ }
                if (ob.start.isNotBlank() && ym < ob.start) continue
                val rec = data.recordFor(ob.id, ym)
                if (rec != null && rec.paidTxId.isNotBlank()) continue
                remaining--
                val dim = FinanceCalculator.daysInMonth(ym.substring(0, 4).toInt(), ym.substring(5, 7).toInt())
                val d = rec?.due?.takeIf { it.length == 10 }
                    ?: "%s-%02d".format(Locale.US, ym, kotlin.math.min(ob.day.toInt().coerceIn(1, 31), dim))
                val amt = if (rec != null && rec.amt > 0L) rec.amt else ob.a
                events.add("BEGIN:VEVENT")
                events.add("UID:${ob.id}-$ym@wangi")
                events.add("DTSTAMP:$stamp")
                events.add("DTSTART;VALUE=DATE:${d.replace("-", "")}")
                events.add("SUMMARY:${clean("${s.t("Bayar", "Pay")} ${ob.n} ${FinanceCalculator.formatRupiah(amt)}")}")
                events.add("BEGIN:VALARM")
                events.add("ACTION:DISPLAY")
                events.add("DESCRIPTION:${clean(ob.n)}")
                events.add("TRIGGER:-PT15H")
                events.add("END:VALARM")
                events.add("END:VEVENT")
            }
        }
        if (events.isEmpty()) return null
        return (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Wangi//ID") + events + listOf("END:VCALENDAR")).joinToString("\r\n")
    }

    /** Export backup in JSON compatible with the original WangI web format. */
    fun exportJson(data: FinanceData): String {
        val root = JSONObject()
        root.put("pd", data.settings.pd)
        root.put("pct", JSONObject().apply {
            put("m", data.settings.pctM)
            put("h", data.settings.pctH)
            put("d", data.settings.pctD)
        })
        if (data.settings.sejak.isNotBlank()) root.put("sejak", data.settings.sejak)
        if (data.settings.bk.isNotBlank()) root.put("bk", data.settings.bk)

        root.put("ac", JSONArray().apply {
            data.accounts.forEach { acc ->
                put(JSONObject().apply {
                    put("id", acc.id); put("n", acc.name); put("s0", acc.s0)
                    if (acc.adj != 0L) put("adj", acc.adj)
                    if (acc.cekAt > 0L) put("cek", JSONObject().put("at", acc.cekAt))
                    put("adjs", JSONArray().apply {
                        data.adjustmentsFor(acc.id).forEach { adj ->
                            put(JSONObject().apply { put("id", adj.id); put("d", adj.d); put("h", adj.h); put("a", adj.a) })
                        }
                    })
                })
            }
        })
        root.put("tx", JSONArray().apply {
            data.transactions.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("d", t.d); put("h", t.h); put("t", t.t); put("c", t.c); put("a", t.a)
                    put("n", t.n); put("via", t.via); put("ac", t.ac)
                    if (t.ob.isNotBlank()) put("ob", t.ob)
                    if (t.sv.isNotBlank()) put("sv", t.sv)
                    if (t.pi.isNotBlank()) put("pi", t.pi)
                    if (t.pid.isNotBlank()) put("pid", t.pid)
                    if (t.rc.isNotBlank()) put("rc", t.rc)
                    if (t.ym.isNotBlank()) put("ym", t.ym)
                })
            }
        })
        root.put("tr", JSONArray().apply {
            data.transfers.forEach { x ->
                put(JSONObject().apply {
                    put("id", x.id); put("d", x.d); put("h", x.h); put("from", x.from); put("to", x.to); put("a", x.a); put("fee", x.fee)
                })
            }
        })
        root.put("ob", JSONArray().apply {
            data.liabilities.forEach { o ->
                val recs = data.liabilityRecords.filter { it.obId == o.id }
                put(JSONObject().apply {
                    put("id", o.id); put("k", o.k); put("n", o.n); put("a", o.a); put("day", o.day)
                    put("start", o.start); put("tenor", o.tenor); put("paidN", o.paidN); put("sisa", o.sisa)
                    put("rate", o.rate); put("ac", o.ac); put("via", o.via); put("note", o.note)
                    put("paid", JSONObject().apply {
                        recs.filter { it.paidTxId.isNotBlank() }.forEach { r ->
                            put(r.ym, JSONObject().put("t", r.paidTxId).put("a", r.paidAmount))
                        }
                    })
                    put("due", JSONObject().apply { recs.filter { it.due.isNotBlank() }.forEach { put(it.ym, it.due) } })
                    put("amt", JSONObject().apply { recs.filter { it.amt > 0L }.forEach { put(it.ym, it.amt) } })
                    put("vias", JSONObject().apply { recs.filter { it.via.isNotBlank() }.forEach { put(it.ym, it.via) } })
                    put("acs", JSONObject().apply { recs.filter { it.ac.isNotBlank() }.forEach { put(it.ym, it.ac) } })
                    put("notes", JSONObject().apply { recs.filter { it.note.isNotBlank() }.forEach { put(it.ym, it.note) } })
                })
            }
        })
        root.put("sv", JSONArray().apply {
            data.savings.forEach { g ->
                put(JSONObject().apply { put("id", g.id); put("n", g.n); put("target", g.target); put("s0", g.s0); put("dl", g.dl); put("ac", g.ac) })
            }
        })
        root.put("pi", JSONArray().apply {
            data.receivables.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("n", p.n); put("total", p.total); put("d", p.d); put("due", p.due); put("plan", p.plan); put("note", p.note)
                    put("pay", JSONArray().apply {
                        data.paymentsFor(p.id).forEach { pay ->
                            put(JSONObject().apply { put("id", pay.id); put("d", pay.d); put("a", pay.a); put("txId", pay.txId) })
                        }
                    })
                })
            }
        })
        root.put("rc", JSONArray().apply {
            data.recurring.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("t", r.t); put("n", r.n); put("a", r.a); put("day", r.day); put("start", r.start)
                    put("c", r.c); put("via", r.via); put("ac", r.ac)
                    put("skip", JSONObject().apply { r.skipYms.forEach { put(it, 1) } })
                })
            }
        })
        root.put("bud", JSONObject().apply {
            data.budgets.forEach { b -> put(b.category, b.limit) }
        })
        return root.toString(2)
    }

    /** Parse WangI web/Android JSON backup into FinanceData (null if invalid). */
    fun parseBackupJson(json: String): FinanceData? = try {
        val root = JSONObject(json)
        if (!root.has("tx") || !root.has("ob")) return null
        val pct = root.optJSONObject("pct")
        val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        val ymRegex = Regex("^\\d{4}-\\d{2}$")
        fun safeOptDate(raw: String): String = raw.trim().take(10).takeIf { dateRegex.matches(it) }.orEmpty()
        fun safeOptYm(raw: String): String = raw.trim().take(7).takeIf { ymRegex.matches(it) }.orEmpty()
        val settings = UserSettings(
            pd = root.optLong("pd", 1L).coerceIn(1L, 31L),
            pctM = pct?.optLong("m", 50L)?.coerceIn(0L, 100L) ?: 50L,
            pctH = pct?.optLong("h", 20L)?.coerceIn(0L, 100L) ?: 20L,
            pctD = pct?.optLong("d", 20L)?.coerceIn(0L, 100L) ?: 20L,
            sejak = safeOptDate(root.optString("sejak", "")),
            bk = safeOptDate(root.optString("bk", "")),
        )
        fun safeId(raw: String, fallback: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
            return cleaned.ifBlank { fallback }
        }
        val accounts = mutableListOf<AccountItem>()
        val adjustments = mutableListOf<AccountAdjustment>()
        val acArr = root.optJSONArray("ac") ?: JSONArray()
        for (i in 0 until acArr.length()) {
            val o = acArr.getJSONObject(i)
            val id = safeId(o.optString("id"), "ac_$i")
            accounts.add(
                AccountItem(
                    id = id,
                    name = o.optString("n", "Akun").take(80),
                    s0 = o.optLong("s0", 0L),
                    adj = o.optLong("adj", 0L),
                    cekAt = o.optJSONObject("cek")?.optLong("at", 0L) ?: 0L,
                )
            )
            val adjs = o.optJSONArray("adjs") ?: JSONArray()
            for (j in 0 until adjs.length()) {
                val a = adjs.getJSONObject(j)
                adjustments.add(
                    AccountAdjustment(
                        id = safeId(a.optString("id"), "${id}_adj_$j"),
                        accountId = id,
                        d = a.optString("d", FinanceCalculator.todayStr()).take(10),
                        h = a.optString("h", ""),
                        a = a.optLong("a", 0L),
                    )
                )
            }
        }
        val txs = mutableListOf<TransactionItem>()
        val txArr = root.optJSONArray("tx") ?: JSONArray()
        for (i in 0 until txArr.length()) {
            val o = txArr.getJSONObject(i)
            txs.add(
                TransactionItem(
                    id = safeId(o.optString("id"), "tx_$i"),
                    d = safeOptDate(o.optString("d", "")).ifBlank { FinanceCalculator.todayStr() },
                    h = o.optString("h", "").take(10),
                    t = if (o.optString("t") == "in") "in" else "out",
                    c = o.optString("c", "Lainnya").ifBlank { "Lainnya" }.take(80),
                    a = o.optLong("a", 0L).coerceAtLeast(0L),
                    n = o.optString("n", "").take(300),
                    via = o.optString("via", "").take(60),
                    ac = o.optString("ac", "").take(128),
                    ob = o.optString("ob", "").take(128),
                    sv = o.optString("sv", "").take(128),
                    pi = o.optString("pi", "").take(128),
                    pid = o.optString("pid", "").take(128),
                    rc = o.optString("rc", "").take(128),
                    ym = safeOptYm(o.optString("ym", "")),
                )
            )
        }
        val transfers = mutableListOf<TransferItem>()
        val trArr = root.optJSONArray("tr") ?: JSONArray()
        for (i in 0 until trArr.length()) {
            val o = trArr.getJSONObject(i)
            val from = o.optString("from", "")
            val to = o.optString("to", "")
            val a = o.optLong("a", 0L)
            if (from.isNotBlank() && to.isNotBlank() && from != to && a > 0L) {
                transfers.add(
                    TransferItem(
                        id = safeId(o.optString("id"), "tr_$i"),
                        d = o.optString("d", FinanceCalculator.todayStr()).take(10),
                        h = o.optString("h", "").take(10),
                        from = from, to = to, a = a, fee = o.optLong("fee", 0L).coerceAtLeast(0L),
                    )
                )
            }
        }
        val liabilities = mutableListOf<LiabilityItem>()
        val records = mutableListOf<LiabilityRecord>()
        val obArr = root.optJSONArray("ob") ?: JSONArray()
        for (i in 0 until obArr.length()) {
            val o = obArr.getJSONObject(i)
            val id = safeId(o.optString("id"), "ob_$i")
            val kind = o.optString("k", "tagihan").let { if (it in listOf("tagihan", "cicilan", "hutang")) it else "tagihan" }
            liabilities.add(
                LiabilityItem(
                    id = id, k = kind, n = o.optString("n", "Tagihan").take(120),
                    a = o.optLong("a", 0L).coerceAtLeast(0L),
                    day = o.optLong("day", 1L).coerceIn(1L, 31L),
                    start = safeOptYm(o.optString("start", "")),
                    tenor = o.optLong("tenor", 0L).coerceAtLeast(0L),
                    paidN = o.optLong("paidN", 0L).coerceAtLeast(0L),
                    sisa = o.optLong("sisa", 0L),
                    rate = o.optDouble("rate", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 1000.0) ?: 0.0,
                    ac = o.optString("ac", "").take(128),
                    via = o.optString("via", "").take(60),
                    note = o.optString("note", "").take(400),
                )
            )
            val recMap = mutableMapOf<String, LiabilityRecord>()
            fun ensure(ym: String): LiabilityRecord =
                recMap.getOrPut(ym) { LiabilityRecord(id = safeId("${id}_$ym", "rec_${i}_$ym"), obId = id, ym = ym) }
            o.optJSONObject("paid")?.let { obj ->
                obj.keys().forEach { ym ->
                    if (Regex("^\\d{4}-\\d{2}$").matches(ym)) {
                        val p = obj.optJSONObject(ym)
                        if (p != null) {
                            recMap[ym] = ensure(ym).copy(paidTxId = p.optString("t", ""), paidAmount = p.optLong("a", 0L).coerceAtLeast(0L))
                        }
                    }
                }
            }
            o.optJSONObject("due")?.let { obj -> obj.keys().forEach { ym -> if (Regex("^\\d{4}-\\d{2}$").matches(ym)) recMap[ym] = ensure(ym).copy(due = obj.optString(ym, "")) } }
            o.optJSONObject("amt")?.let { obj -> obj.keys().forEach { ym -> if (Regex("^\\d{4}-\\d{2}$").matches(ym)) recMap[ym] = ensure(ym).copy(amt = obj.optLong(ym, 0L)) } }
            o.optJSONObject("vias")?.let { obj -> obj.keys().forEach { ym -> if (Regex("^\\d{4}-\\d{2}$").matches(ym)) recMap[ym] = ensure(ym).copy(via = obj.optString(ym, "")) } }
            o.optJSONObject("acs")?.let { obj -> obj.keys().forEach { ym -> if (Regex("^\\d{4}-\\d{2}$").matches(ym)) recMap[ym] = ensure(ym).copy(ac = obj.optString(ym, "")) } }
            o.optJSONObject("notes")?.let { obj -> obj.keys().forEach { ym -> if (Regex("^\\d{4}-\\d{2}$").matches(ym)) recMap[ym] = ensure(ym).copy(note = obj.optString(ym, "")) } }
            records.addAll(recMap.values)
        }
        val savings = mutableListOf<SavingsGoal>()
        val svArr = root.optJSONArray("sv") ?: JSONArray()
        for (i in 0 until svArr.length()) {
            val o = svArr.getJSONObject(i)
            savings.add(
                SavingsGoal(
                    id = safeId(o.optString("id"), "sv_$i"),
                    n = o.optString("n", "Tabungan").take(120),
                    target = o.optLong("target", 0L).coerceAtLeast(0L),
                    s0 = o.optLong("s0", 0L),
                    dl = safeOptYm(o.optString("dl", "")),
                    ac = o.optString("ac", "").take(128),
                )
            )
        }
        val receivables = mutableListOf<ReceivableItem>()
        val payments = mutableListOf<ReceivablePayment>()
        val piArr = root.optJSONArray("pi") ?: JSONArray()
        for (i in 0 until piArr.length()) {
            val o = piArr.getJSONObject(i)
            val id = safeId(o.optString("id"), "pi_$i")
            val total = o.optLong("total", 0L)
            if (total <= 0L) continue
            receivables.add(
                ReceivableItem(
                    id = id, n = o.optString("n", "Peminjam").take(120), total = total,
                    d = safeOptDate(o.optString("d", "")).ifBlank { FinanceCalculator.todayStr() },
                    due = safeOptDate(o.optString("due", "")),
                    plan = o.optLong("plan", 0L).coerceAtLeast(0L),
                    note = o.optString("note", "").take(400),
                )
            )
            val payArr = o.optJSONArray("pay") ?: JSONArray()
            for (j in 0 until payArr.length()) {
                val p = payArr.getJSONObject(j)
                val pid = safeId(p.optString("id"), "${id}_pay_$j")
                val txId = p.optString("txId").ifBlank { txs.firstOrNull { it.pid == pid }?.id ?: pid }
                val a = p.optLong("a", 0L)
                if (a > 0L) {
                    payments.add(
                        ReceivablePayment(id = pid, piId = id, d = p.optString("d", FinanceCalculator.todayStr()).take(10), a = a, txId = txId)
                    )
                }
            }
        }
        val recurring = mutableListOf<RecurringRule>()
        val rcArr = root.optJSONArray("rc") ?: JSONArray()
        for (i in 0 until rcArr.length()) {
            val o = rcArr.getJSONObject(i)
            val skipList = mutableListOf<String>()
            o.optJSONObject("skip")?.keys()?.forEach { if (skipList.size < 120) skipList.add(it) }
            val a = o.optLong("a", 0L)
            if (a > 0L) {
                recurring.add(
                    RecurringRule(
                        id = safeId(o.optString("id"), "rc_$i"),
                        t = if (o.optString("t") == "out") "out" else "in",
                        n = o.optString("n", "Rutin").take(120),
                        a = a, day = o.optLong("day", 1L).coerceIn(1L, 31L),
                        start = safeOptYm(o.optString("start", "")).ifBlank { FinanceCalculator.todayStr().take(7) },
                        c = o.optString("c", "Gaji").ifBlank { "Gaji" }.take(80),
                        via = o.optString("via", "").take(60),
                        ac = o.optString("ac", "").take(128),
                        skipYms = skipList,
                    )
                )
            }
        }
        val budgets = mutableListOf<CategoryBudget>()
        root.optJSONObject("bud")?.let { obj ->
            var idx = 0
            obj.keys().forEach { cat ->
                val lim = obj.optLong(cat, 0L)
                if (lim > 0L) {
                    budgets.add(CategoryBudget(id = safeId("bud_${cat.lowercase(Locale.ROOT)}", "bud_$idx"), category = cat.take(80), limit = lim))
                    idx++
                }
            }
        }
        FinanceData(settings, accounts, adjustments, txs, transfers, liabilities, records, savings, receivables, payments, recurring, budgets)
    } catch (_: Exception) {
        null
    }
}
