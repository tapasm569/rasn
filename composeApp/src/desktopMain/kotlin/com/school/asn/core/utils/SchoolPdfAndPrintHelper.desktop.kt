package com.school.asn.core.utils

import com.school.asn.core.database.entity.*
import java.awt.Desktop
import java.io.File

private fun exportDir(): File = File(System.getProperty("user.home"), ".adarsha_sishu_niketan/exports").apply { mkdirs() }

actual fun generateAndOpenFeeReceiptPdf(
    school: SchoolEntity?,
    student: StudentEntity,
    fee: FeeRecordEntity
) {
    try {
        val sName = school?.schoolName?.ifBlank { "Adarsha Sishu Niketan" } ?: "Adarsha Sishu Niketan"
        val sAddr = school?.address?.ifBlank { "Ranirhat, Mekhliganj, Cooch Behar - 735301" } ?: "Ranirhat, Mekhliganj, Cooch Behar - 735301"
        val receiptId = fee.receiptNo.ifBlank { "REC-${fee.id}" }
        val baseVal = if (fee.baseAmount > 0.0) fee.baseAmount else maxOf(0.0, fee.amountPaid - fee.lateFeeAmount)
        val waiverRow = if (fee.waivedFineAmount > 0.0) {
            "<tr><td style='color:#dc2626'>Late Fine Concession (Waived)</td><td style='text-align:right;color:#dc2626'>- Rs. ${FeeCalculator.formatMoney(fee.waivedFineAmount)}</td></tr>"
        } else ""

        val html = """
        <!DOCTYPE html><html><head><meta charset="utf-8"><title>Receipt $receiptId</title>
        <style>body{font-family:Arial,sans-serif;max-width:650px;margin:20px auto;border:2px solid #0F3D6E;padding:24px}
        .hdr{background:#0F3D6E;color:#fff;padding:18px;border-radius:8px}table{width:100%;border-collapse:collapse;margin-top:14px}
        td,th{padding:8px;border-bottom:1px solid #e2e8f0}.tot{background:#eff6ff;font-size:18px;font-weight:bold;color:#16a34a}</style></head>
        <body onload="window.print()">
        <div class="hdr"><h2 style="margin:0">$sName</h2><p style="margin:4px 0 0">$sAddr</p><strong>OFFICIAL FEE PAYMENT RECEIPT</strong></div>
        <table><tr><td><b>Receipt No:</b> $receiptId</td><td style="text-align:right"><b>Date:</b> ${fee.paymentDate}</td></tr>
        <tr><td><b>Student:</b> ${student.name}</td><td style="text-align:right"><b>Class:</b> ${student.gradeClass} | <b>Roll:</b> ${student.rollNo}</td></tr>
        <tr><td colspan="2"><b>Fee Allocation:</b> ${FeeCalculator.formatPaidMonthsReadable(fee.feeMonth)}</td></tr>
        <tr><td>Base Fee Received</td><td style="text-align:right">Rs. ${FeeCalculator.formatMoney(baseVal)}</td></tr>
        <tr><td>Late Fine Charged</td><td style="text-align:right">Rs. ${FeeCalculator.formatMoney(fee.lateFeeAmount)}</td></tr>
        $waiverRow
        <tr class="tot"><td>TOTAL AMOUNT PAID</td><td style="text-align:right">Rs. ${FeeCalculator.formatMoney(fee.amountPaid)}</td></tr></table>
        <p style="color:#16a34a;font-weight:bold">Status: PAID</p></body></html>
        """.trimIndent()

        val file = File(exportDir(), "${receiptId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.html")
        file.writeText(html)
        if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(file)
    } catch (e: Exception) { e.printStackTrace() }
}

actual fun printThermalFeeReceipt(school: SchoolEntity?, student: StudentEntity, fee: FeeRecordEntity) {
    generateAndOpenFeeReceiptPdf(school, student, fee)
}

actual fun generateAndOpenMarksheetPdf(
    school: SchoolEntity?,
    student: StudentEntity,
    examName: String,
    results: List<ExamResultEntity>,
    componentsByResult: Map<Long, List<ExamResultComponentEntity>>
) {
    generateAndOpenClassMarksheetsPdf(school, listOf(student), examName, mapOf(student.id to results), mapOf(student.id to componentsByResult))
}

actual fun generateAndOpenClassMarksheetsPdf(
    school: SchoolEntity?,
    students: List<StudentEntity>,
    examName: String,
    resultsByStudent: Map<Long, List<ExamResultEntity>>,
    componentsByStudent: Map<Long, Map<Long, List<ExamResultComponentEntity>>>
) {
    try {
        val sName = school?.schoolName?.ifBlank { "Adarsha Sishu Niketan" } ?: "Adarsha Sishu Niketan"
        val sb = StringBuilder("<!DOCTYPE html><html><head><meta charset='utf-8'><title>$examName</title>")
        sb.append("<style>body{font-family:Arial,sans-serif}.sheet{max-width:750px;margin:20px auto;border:2px solid #0F3D6E;padding:24px;page-break-after:always}table{width:100%;border-collapse:collapse;margin-top:12px}th{background:#0F3D6E;color:#fff;padding:8px}td{padding:8px;border:1px solid #cbd5e1;text-align:center}</style></head><body onload='window.print()'>")

        for (st in students) {
            val res = resultsByStudent[st.id].orEmpty()
            if (res.isEmpty()) continue
            var grandFull = 0
            var grandObt = 0
            var passed = true
            sb.append("<div class='sheet'><h2 style='color:#0F3D6E;text-align:center;margin:0'>$sName</h2><h4 style='text-align:center;color:#d97706;margin:6px 0'>$examName</h4>")
            sb.append("<p><b>Student:</b> ${st.name} &nbsp;|&nbsp; <b>Class:</b> ${st.gradeClass} &nbsp;|&nbsp; <b>Roll:</b> ${st.rollNo}</p>")
            sb.append("<table><tr><th style='text-align:left'>Subject</th><th style='text-align:left'>Components</th><th>Full</th><th>Obtained</th><th>Grade</th></tr>")
            for (r in res) {
                val comps = componentsByStudent[st.id]?.get(r.id).orEmpty().sortedBy { it.position }
                val tot = r.obtainedMarks + comps.sumOf { it.obtainedMarks }
                grandFull += r.fullMarks
                grandObt += tot
                if (tot < r.fullMarks * 0.35) passed = false
                val compText = if (comps.isNotEmpty()) {
                    comps.joinToString(" &nbsp;|&nbsp; ") { "${it.componentName}: <b>${it.obtainedMarks}</b>/${it.maxMarks}" }
                } else {
                    listOfNotNull(
                        if (r.writtenMarks > 0) "Written: ${r.writtenMarks}" else null,
                        if (r.oralMarks > 0) "Oral: ${r.oralMarks}" else null,
                        if (r.practicalMarks > 0) "Practical: ${r.practicalMarks}" else null
                    ).joinToString(" &nbsp;|&nbsp; ").ifBlank { "-" }
                }
                sb.append("<tr><td style='text-align:left'><b>${r.subjectName}</b></td><td style='text-align:left'>$compText</td><td>${r.fullMarks}</td><td><b>$tot</b></td><td><b>${r.grade}</b></td></tr>")
            }
            val pct = if (grandFull > 0) (grandObt.toDouble() / grandFull * 100.0) else 0.0
            sb.append("</table><p style='margin-top:14px;font-size:15px'><b>Grand Total:</b> $grandObt / $grandFull &nbsp;|&nbsp; <b>Percentage:</b> ${FeeCalculator.formatMoney(pct)}% &nbsp;|&nbsp; <b>Result:</b> <span style='color:${if (passed) "#16a34a" else "#dc2626"}'>${if (passed) "PASSED" else "FAILED"}</span></p></div>")
        }
        sb.append("</body></html>")
        val file = File(exportDir(), "Marksheets_${examName.replace(Regex("[^A-Za-z0-9_-]"), "_")}.html")
        file.writeText(sb.toString())
        if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(file)
    } catch (e: Exception) { e.printStackTrace() }
}
