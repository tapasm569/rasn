package com.school.asn.core.utils

import android.Manifest
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import com.school.asn.core.database.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.util.UUID

object AndroidPdfPrintContextHolder {
    var appContext: Context? = null
    var activityRef: WeakReference<ComponentActivity>? = null
}

private fun openPdfFileOnAndroid(context: Context, file: File, chooserTitle: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val chooser = Intent.createChooser(intent, chooserTitle).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

actual fun generateAndOpenFeeReceiptPdf(
    school: SchoolEntity?,
    student: StudentEntity,
    fee: FeeRecordEntity
) {
    val context = AndroidPdfPrintContextHolder.activityRef?.get() ?: AndroidPdfPrintContextHolder.appContext ?: return
    try {
        val directory = File(context.cacheDir, "receipts").apply { mkdirs() }
        val receiptId = fee.receiptNo.ifBlank { "REC-${fee.id}" }
        val safeName = receiptId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(directory, "$safeName.pdf")

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val navy = Color.rgb(15, 61, 110)
        val green = Color.rgb(22, 163, 74)
        val ink = Color.rgb(30, 41, 59)
        val muted = Color.rgb(100, 116, 139)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun text(value: String, x: Float, y: Float, size: Float = 12f, color: Int = ink, bold: Boolean = false) {
            paint.color = color
            paint.textSize = size
            paint.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(value, x, y, paint)
        }
        fun line(y: Float, color: Int = Color.LTGRAY) {
            paint.color = color
            paint.strokeWidth = 1f
            canvas.drawLine(42f, y, 553f, y, paint)
        }

        val sName = (school?.schoolName?.ifBlank { "Adarsha Sishu Niketan" } ?: "Adarsha Sishu Niketan").uppercase()
        val sAddr = school?.address?.ifBlank { "Ranirhat, Mekhliganj, Cooch Behar - 735301" } ?: "Ranirhat, Mekhliganj, Cooch Behar - 735301"

        paint.color = navy
        canvas.drawRect(0f, 0f, 595f, 150f, paint)
        text(sName.take(36), 42f, 55f, 22f, Color.WHITE, true)
        text(sAddr.take(65), 42f, 82f, 12f, Color.WHITE)
        text("OFFICIAL FEE PAYMENT RECEIPT", 42f, 119f, 14f, Color.WHITE, true)

        text("Receipt No.", 42f, 190f, 10f, muted, true)
        text(receiptId, 42f, 213f, 17f, navy, true)
        text("Payment Date", 350f, 190f, 10f, muted, true)
        text(fee.paymentDate, 350f, 213f, 12f, ink, true)
        line(235f)

        text("STUDENT DETAILS", 42f, 270f, 12f, navy, true)
        text("Student Name", 42f, 305f, 10f, muted)
        text(student.name, 42f, 326f, 13f, ink, true)
        text("Payment Mode", 350f, 305f, 10f, muted)
        text(fee.paymentMode.ifBlank { "CASH" }, 350f, 326f, 13f, ink, true)
        text("Class & Section", 42f, 365f, 10f, muted)
        val clsText = if (student.section.isNotBlank()) "${student.gradeClass} (Sec ${student.section})" else student.gradeClass
        text(clsText, 42f, 386f, 12f, ink, true)
        text("Roll No.", 350f, 365f, 10f, muted)
        text(student.rollNo.ifBlank { "-" }, 350f, 386f, 12f, ink, true)
        line(415f)

        text("PAYMENT DETAILS", 42f, 452f, 12f, navy, true)
        text("Fee Allocation", 42f, 488f, 10f, muted)
        val formattedMonths = FeeCalculator.formatPaidMonthsReadable(fee.feeMonth)
        val wrappedMonthLines = mutableListOf<String>()
        var currentLine = StringBuilder()
        for (part in formattedMonths.split(", ")) {
            val candidate = if (currentLine.isEmpty()) part else "$currentLine, $part"
            if (candidate.length <= 52) {
                if (currentLine.isNotEmpty()) currentLine.append(", ")
                currentLine.append(part)
            } else {
                if (currentLine.isNotEmpty()) {
                    wrappedMonthLines.add(currentLine.toString())
                    currentLine = StringBuilder()
                }
                if (part.length <= 52) {
                    currentLine.append(part)
                } else {
                    part.chunked(52).forEach { chunk -> wrappedMonthLines.add(chunk) }
                }
            }
        }
        if (currentLine.isNotEmpty()) wrappedMonthLines.add(currentLine.toString())
        val linesToDraw = wrappedMonthLines.ifEmpty { listOf("-") }.take(5)
        var monthY = 488f
        linesToDraw.forEach { lineText ->
            text(lineText, 160f, monthY, 10.5f, ink, true)
            monthY += 16f
        }

        val dividerY = maxOf(515f, monthY + 11f)
        line(dividerY)

        val baseVal = if (fee.baseAmount > 0.0) fee.baseAmount else maxOf(0.0, fee.amountPaid - fee.lateFeeAmount)
        val baseY = dividerY + 35f
        text("Base Fee Received", 42f, baseY, 12f, ink)
        text("Rs. ${FeeCalculator.formatMoney(baseVal)}", 440f, baseY, 12f, ink, true)

        val fineY = baseY + 30f
        text("Late Fine Charged", 42f, fineY, 12f, ink)
        text("Rs. ${FeeCalculator.formatMoney(fee.lateFeeAmount)}", 440f, fineY, 12f, ink, true)

        val cardTop = if (fee.waivedFineAmount > 0.0) {
            val waivedY = fineY + 30f
            text("Late Fine Concession (Waived)", 42f, waivedY, 11f, Color.rgb(220, 38, 38))
            text("- Rs. ${FeeCalculator.formatMoney(fee.waivedFineAmount)}", 440f, waivedY, 11f, Color.rgb(220, 38, 38), true)
            line(waivedY + 20f)
            waivedY + 38f
        } else {
            line(fineY + 25f)
            fineY + 45f
        }

        paint.color = 0xFFEFF6FF.toInt()
        canvas.drawRoundRect(35f, cardTop, 560f, cardTop + 70f, 12f, 12f, paint)
        text("TOTAL AMOUNT PAID", 55f, cardTop + 30f, 12f, navy, true)
        text("Rs. ${FeeCalculator.formatMoney(fee.amountPaid)}", 365f, cardTop + 42f, 20f, green, true)

        text("Payment Status: PAID", 42f, cardTop + 95f, 12f, green, true)
        text("This is an official computer-generated receipt. Please keep it safely.", 42f, cardTop + 120f, 9f, muted)
        text("Thank you for your payment.", 42f, cardTop + 140f, 10f, navy, true)

        document.finishPage(page)
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()

        openPdfFileOnAndroid(context, file, "Open Fee Receipt PDF")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "PDF Error: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

actual fun printThermalFeeReceipt(
    school: SchoolEntity?,
    student: StudentEntity,
    fee: FeeRecordEntity
) {
    val activity = AndroidPdfPrintContextHolder.activityRef?.get() ?: return
    val sName = (school?.schoolName?.ifBlank { "ADARSHA SISHU NIKETAN" } ?: "ADARSHA SISHU NIKETAN").uppercase()
    val sAddr = school?.address?.ifBlank { "Ranirhat, Cooch Behar" } ?: "Ranirhat, Cooch Behar"
    val receiptId = fee.receiptNo.ifBlank { "REC-${fee.id}" }
    val baseVal = if (fee.baseAmount > 0.0) fee.baseAmount else maxOf(0.0, fee.amountPaid - fee.lateFeeAmount)
    val months = FeeCalculator.formatPaidMonthsReadable(fee.feeMonth)
    val waiverLine = if (fee.waivedFineAmount > 0.0) "Fine Concession: -Rs. ${FeeCalculator.formatMoney(fee.waivedFineAmount)}\n" else ""

    val receiptText = """$sName
$sAddr
FEE PAYMENT RECEIPT
--------------------------------
Receipt No: $receiptId
Date: ${fee.paymentDate}
Student: ${student.name}
Class: ${student.gradeClass} | Roll: ${student.rollNo}
Paid For: $months
--------------------------------
Base Fee Paid: Rs. ${FeeCalculator.formatMoney(baseVal)}
Late Fine Paid: Rs. ${FeeCalculator.formatMoney(fee.lateFeeAmount)}
$waiverLine--------------------------------
TOTAL PAID: Rs. ${FeeCalculator.formatMoney(fee.amountPaid)}
--------------------------------
Payment Status: PAID
Thank you for your payment.
""".trimIndent()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        ActivityCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
    ) {
        Toast.makeText(activity, "Allow Nearby devices permission, then tap Thermal Printer again.", Toast.LENGTH_LONG).show()
        ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 7301)
        return
    }
    val adapter = BluetoothAdapter.getDefaultAdapter()
    if (adapter == null || !adapter.isEnabled) {
        Toast.makeText(activity, "Please turn on Bluetooth and pair your thermal printer first.", Toast.LENGTH_LONG).show()
        return
    }
    val devices = try { adapter.bondedDevices?.toList().orEmpty() } catch (_: SecurityException) { emptyList() }
    if (devices.isEmpty()) {
        Toast.makeText(activity, "No paired Bluetooth thermal printer found in Android Settings.", Toast.LENGTH_LONG).show()
        return
    }
    val labels = devices.map { "${it.name ?: "Bluetooth Printer"}\n${it.address}" }.toTypedArray()
    AlertDialog.Builder(activity)
        .setTitle("Select Thermal Printer")
        .setItems(labels) { _, which ->
            val device: BluetoothDevice = devices[which]
            CoroutineScope(Dispatchers.IO).launch {
                var socket: BluetoothSocket? = null
                try {
                    val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                    socket = device.createRfcommSocketToServiceRecord(sppUuid)
                    adapter.cancelDiscovery()
                    socket.connect()
                    socket.outputStream.use { output ->
                        val out = ByteArrayOutputStream()
                        out.write(byteArrayOf(0x1B, 0x40))
                        receiptText.lineSequence().forEach { line ->
                            out.write(line.toByteArray(Charsets.US_ASCII))
                            out.write(byteArrayOf(10))
                        }
                        out.write(byteArrayOf(10, 10, 10, 0x1D, 0x56, 0x41, 0x10))
                        output.write(out.toByteArray())
                        output.flush()
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(activity, "Receipt printed on ${device.name ?: "printer"}!", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(activity, "Printing failed: ${e.localizedMessage ?: "Check printer"}", Toast.LENGTH_LONG).show()
                    }
                } finally {
                    try { socket?.close() } catch (_: Exception) {}
                }
            }
        }
        .setNegativeButton("Cancel", null)
        .show()
}

actual fun generateAndOpenMarksheetPdf(
    school: SchoolEntity?,
    student: StudentEntity,
    examName: String,
    results: List<ExamResultEntity>,
    componentsByResult: Map<Long, List<ExamResultComponentEntity>>
) {
    val context = AndroidPdfPrintContextHolder.activityRef?.get() ?: AndroidPdfPrintContextHolder.appContext ?: return
    try {
        val dir = File(context.cacheDir, "report_cards").apply { mkdirs() }
        val file = File(dir, "Report_${student.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf")
        val document = PdfDocument()

        val p1 = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        drawBiFoldPageOne(p1.canvas, school, student, examName)
        document.finishPage(p1)

        val p2 = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 2).create())
        drawBiFoldPageTwo(p2.canvas, student, results, componentsByResult)
        document.finishPage(p2)

        FileOutputStream(file).use { document.writeTo(it) }
        document.close()

        openPdfFileOnAndroid(context, file, "Open Report Card PDF")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Marksheet PDF error: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

actual fun generateAndOpenClassMarksheetsPdf(
    school: SchoolEntity?,
    students: List<StudentEntity>,
    examName: String,
    resultsByStudent: Map<Long, List<ExamResultEntity>>,
    componentsByStudent: Map<Long, Map<Long, List<ExamResultComponentEntity>>>
) {
    val context = AndroidPdfPrintContextHolder.activityRef?.get() ?: AndroidPdfPrintContextHolder.appContext ?: return
    try {
        val dir = File(context.cacheDir, "report_cards").apply { mkdirs() }
        val file = File(dir, "Class_${examName.replace(Regex("[^A-Za-z0-9_-]"), "_")}_Marksheets.pdf")
        val document = PdfDocument()
        var pageNum = 1

        for (student in students) {
            val res = resultsByStudent[student.id].orEmpty()
            if (res.isEmpty()) continue

            val p1 = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum++).create())
            drawBiFoldPageOne(p1.canvas, school, student, examName)
            document.finishPage(p1)

            val p2 = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum++).create())
            drawBiFoldPageTwo(p2.canvas, student, res, componentsByStudent[student.id].orEmpty())
            document.finishPage(p2)
        }

        if (pageNum == 1) {
            document.close()
            Toast.makeText(context, "No approved marksheets found for this class and exam.", Toast.LENGTH_LONG).show()
            return
        }

        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        openPdfFileOnAndroid(context, file, "Open Class Marksheets PDF")
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Class PDF error: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

private fun drawBiFoldPageOne(canvas: Canvas, school: SchoolEntity?, student: StudentEntity, examName: String) {
    val a4Width = 595
    val a4Height = 842
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val navy = Color.parseColor("#123B65")
    val gold = Color.parseColor("#D69A28")
    val pale = Color.parseColor("#F3F7FC")
    val center = a4Width / 2f

    val schoolName = school?.schoolName?.ifBlank { "Adarsha Sishu Niketan" } ?: "Adarsha Sishu Niketan"
    val address = school?.address?.ifBlank { "Ranirhat, Mekhliganj, Cooch Behar - 735301" } ?: "Ranirhat, Mekhliganj, Cooch Behar - 735301"
    val contact = school?.phone ?: ""
    val email = school?.email ?: ""

    canvas.drawColor(Color.WHITE)
    p.color = navy
    p.style = Paint.Style.STROKE
    p.strokeWidth = 2.5f
    canvas.drawRect(22f, 22f, (a4Width - 22).toFloat(), (a4Height - 22).toFloat(), p)

    p.style = Paint.Style.FILL
    p.color = navy
    p.textAlign = Paint.Align.CENTER
    p.textSize = 22f
    p.isFakeBoldText = true
    canvas.drawText(schoolName.uppercase().take(40), center, 55f, p)

    p.textSize = 10f
    p.isFakeBoldText = false
    p.color = Color.DKGRAY
    if (address.isNotBlank()) canvas.drawText(address.take(85), center, 74f, p)
    val contactLine = listOf(
        if (contact.isNotBlank()) "Phone: $contact" else "",
        if (email.isNotBlank()) "Email: $email" else ""
    ).filter { it.isNotBlank() }.joinToString("   |   ")
    if (contactLine.isNotBlank()) canvas.drawText(contactLine.take(95), center, 91f, p)

    p.color = gold
    p.textSize = 15f
    p.isFakeBoldText = true
    canvas.drawText(examName.uppercase().take(45), center, 116f, p)

    // Circular School Logo from Base64 or Crest Initials
    val logoBitmap = try {
        val raw = school?.photoBase64.orEmpty()
        if (raw.length > 100) {
            val clean = raw.substringAfter(",")
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } else null
    } catch (_: Exception) { null }

    if (logoBitmap != null) {
        val path = Path().apply { addCircle(center, 190f, 57f, Path.Direction.CW) }
        val save = canvas.save()
        canvas.clipPath(path)
        val side = minOf(logoBitmap.width, logoBitmap.height)
        val left = (logoBitmap.width - side) / 2
        val top = (logoBitmap.height - side) / 2
        canvas.drawBitmap(logoBitmap, Rect(left, top, left + side, top + side), RectF(center - 57f, 133f, center + 57f, 247f), p)
        canvas.restoreToCount(save)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = gold
        canvas.drawCircle(center, 190f, 59f, p)
        p.style = Paint.Style.FILL
        logoBitmap.recycle()
    } else {
        p.color = pale
        canvas.drawCircle(center, 190f, 57f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        p.color = gold
        canvas.drawCircle(center, 190f, 57f, p)
        p.style = Paint.Style.FILL
        p.color = navy
        p.textSize = 16f
        p.isFakeBoldText = true
        canvas.drawText("ASN", center, 196f, p)
    }

    p.color = navy
    p.textSize = 10f
    p.isFakeBoldText = true
    canvas.drawText("STUDENT INFORMATION", center, 268f, p)

    p.color = pale
    canvas.drawRoundRect(42f, 280f, (a4Width - 42).toFloat(), 380f, 10f, 10f, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 1f
    p.color = Color.parseColor("#C8D6E5")
    canvas.drawRoundRect(42f, 280f, (a4Width - 42).toFloat(), 380f, 10f, 10f, p)

    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.LEFT
    p.color = navy
    p.textSize = 11f
    p.isFakeBoldText = true
    canvas.drawText("Student Name", 58f, 305f, p)
    canvas.drawText("Guardian / Father", 58f, 342f, p)
    canvas.drawText("Class", 315f, 342f, p)
    canvas.drawText("Roll Number", 435f, 342f, p)

    p.color = Color.BLACK
    p.textSize = 11f
    p.isFakeBoldText = false
    canvas.drawText(student.name.take(34), 58f, 322f, p)
    canvas.drawText(student.fatherName.ifBlank { student.guardianName }.ifBlank { "-" }.take(24), 58f, 360f, p)
    val cls = if (student.section.isNotBlank()) "${student.gradeClass} (${student.section})" else student.gradeClass
    canvas.drawText(cls.take(15), 315f, 360f, p)
    canvas.drawText(student.rollNo.ifBlank { "-" }, 435f, 360f, p)

    // Fold Guide Line
    p.color = gold
    p.strokeWidth = 1.5f
    p.pathEffect = DashPathEffect(floatArrayOf(7f, 5f), 0f)
    canvas.drawLine(30f, 400f, (a4Width - 30).toFloat(), 400f, p)
    p.pathEffect = null
    p.textAlign = Paint.Align.CENTER
    p.textSize = 8f
    p.isFakeBoldText = true
    canvas.drawText("FOLD HERE", center, 395f, p)

    // Inverted 180-degree Grading & Result Guide
    canvas.save()
    canvas.translate(center, 608f)
    canvas.rotate(180f)
    canvas.translate(-255f, -185f)
    drawGradingGuide(canvas, schoolName, navy, gold, pale)
    canvas.restore()
}

private fun drawGradingGuide(canvas: Canvas, schoolName: String, navy: Int, gold: Int, pale: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val boxWidth = 510f
    val boxHeight = 370f
    val cx = boxWidth / 2f

    p.color = Color.WHITE
    canvas.drawRect(0f, 0f, boxWidth, boxHeight, p)

    p.color = navy
    p.style = Paint.Style.STROKE
    p.strokeWidth = 1.8f
    canvas.drawRect(6f, 6f, boxWidth - 6f, boxHeight - 6f, p)

    p.color = Color.parseColor("#CBD5E1")
    p.strokeWidth = 0.8f
    canvas.drawRect(10f, 10f, boxWidth - 10f, boxHeight - 10f, p)

    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.CENTER
    p.textSize = 14f
    p.isFakeBoldText = true
    p.color = navy
    canvas.drawText("GRADING & RESULT GUIDE", cx, 26f, p)

    p.textSize = 10f
    p.color = gold
    canvas.drawText(schoolName.uppercase().take(38), cx, 44f, p)

    p.style = Paint.Style.STROKE
    p.strokeWidth = 0.8f
    p.color = Color.parseColor("#E2E8F0")
    canvas.drawLine(30f, 56f, boxWidth - 30f, 56f, p)
    p.style = Paint.Style.FILL

    p.textAlign = Paint.Align.CENTER
    p.textSize = 10.5f
    p.color = navy
    p.isFakeBoldText = true
    canvas.drawText("OVERALL GRADE SCALE", 135f, 75f, p)

    val rows = listOf(
        "90% and above" to "AA",
        "80% - 89.99%" to "A+",
        "70% - 79.99%" to "A",
        "60% - 69.99%" to "B+",
        "50% - 59.99%" to "B",
        "35% - 49.99%" to "C",
        "25% - 34.99%" to "D",
        "Below 25%" to "F"
    )

    var gy = 96f
    p.textAlign = Paint.Align.LEFT
    p.textSize = 9f
    p.isFakeBoldText = false
    for ((range, grade) in rows) {
        p.color = pale
        canvas.drawRoundRect(25f, gy - 9f, 245f, gy + 7f, 4f, 4f, p)
        p.color = navy
        canvas.drawText(range, 35f, gy, p)
        p.isFakeBoldText = true
        canvas.drawText(grade, 222f, gy, p)
        p.isFakeBoldText = false
        gy += 18f
    }

    p.style = Paint.Style.STROKE
    p.strokeWidth = 0.8f
    p.color = Color.parseColor("#E2E8F0")
    canvas.drawLine(258f, 68f, 258f, 345f, p)
    p.style = Paint.Style.FILL

    val rcx = 384f
    p.textAlign = Paint.Align.CENTER
    p.color = navy
    p.textSize = 10f
    p.isFakeBoldText = true
    canvas.drawText("HOW PERCENTAGE IS CALCULATED", rcx, 78f, p)
    p.textSize = 8.5f
    p.isFakeBoldText = false
    p.color = Color.parseColor("#334155")
    canvas.drawText("(Total Marks Obtained /", rcx, 96f, p)
    canvas.drawText("Total Maximum Marks) x 100", rcx, 110f, p)

    p.style = Paint.Style.STROKE
    p.strokeWidth = 0.8f
    p.color = Color.parseColor("#E2E8F0")
    canvas.drawLine(280f, 126f, 488f, 126f, p)
    p.style = Paint.Style.FILL

    p.color = navy
    p.textSize = 10f
    p.isFakeBoldText = true
    canvas.drawText("PASSING RULE", rcx, 144f, p)
    p.textSize = 8.5f
    p.isFakeBoldText = false
    p.color = Color.parseColor("#334155")
    canvas.drawText("A student must score at least", rcx, 162f, p)
    canvas.drawText("35% in every subject.", rcx, 176f, p)

    p.color = Color.parseColor("#DC2626")
    p.isFakeBoldText = true
    canvas.drawText("Overall result is FAILED if any", rcx, 194f, p)
    canvas.drawText("subject is below 35%.", rcx, 208f, p)

    p.style = Paint.Style.STROKE
    p.strokeWidth = 0.8f
    p.color = Color.parseColor("#E2E8F0")
    canvas.drawLine(280f, 226f, 488f, 226f, p)
    p.style = Paint.Style.FILL

    p.textSize = 10f
    p.isFakeBoldText = true
    p.color = gold
    canvas.drawText("IMPORTANT GUIDELINES", rcx, 246f, p)
    p.textSize = 8f
    p.isFakeBoldText = false
    p.color = Color.DKGRAY
    canvas.drawText("Please check all details and marks carefully.", rcx, 266f, p)
    canvas.drawText("Contact school for any correction or query.", rcx, 282f, p)
}

private fun drawBiFoldPageTwo(
    canvas: Canvas,
    student: StudentEntity,
    results: List<ExamResultEntity>,
    componentsByResult: Map<Long, List<ExamResultComponentEntity>>
) {
    val a4Width = 595
    val a4Height = 842
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val tableLeft = 40f
    val tableRight = (a4Width - 40).toFloat()

    paint.color = Color.parseColor("#0F3D6E")
    paint.textSize = 18f
    paint.isFakeBoldText = true
    paint.textAlign = Paint.Align.CENTER
    canvas.drawText("ACADEMIC PROGRESS STATEMENT", a4Width / 2f, 55f, paint)

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    paint.color = Color.parseColor("#CBD5E1")
    canvas.drawRect(tableLeft, 75f, tableRight, 115f, paint)

    paint.style = Paint.Style.FILL
    paint.textSize = 10f
    paint.textAlign = Paint.Align.LEFT
    paint.color = Color.BLACK
    paint.isFakeBoldText = false
    canvas.drawText("Student: ${student.name}", tableLeft + 10f, 98f, paint)
    val cls = if (student.section.isNotBlank()) "${student.gradeClass} (${student.section})" else student.gradeClass
    canvas.drawText("Class: $cls", 250f, 98f, paint)
    canvas.drawText("Roll: ${student.rollNo}", 440f, 98f, paint)

    var currentY = 135f
    val headerHeight = 26f
    paint.color = Color.parseColor("#0F3D6E")
    canvas.drawRect(tableLeft, currentY, tableRight, currentY + headerHeight, paint)

    paint.color = Color.WHITE
    paint.isFakeBoldText = true
    paint.textSize = 9.5f
    val textHeaderY = currentY + 17f
    canvas.drawText("Subject Name", tableLeft + 10f, textHeaderY, paint)
    canvas.drawText("Components Breakdown", 190f, textHeaderY, paint)
    canvas.drawText("Full", 405f, textHeaderY, paint)
    canvas.drawText("Obtained", 450f, textHeaderY, paint)
    canvas.drawText("Grade", 508f, textHeaderY, paint)

    paint.color = Color.BLACK
    paint.isFakeBoldText = false
    var grandFull = 0
    var grandObtained = 0
    var isPassed = true

    val tableTop = currentY
    currentY += headerHeight

    for (res in results) {
        val components = componentsByResult[res.id].orEmpty().sortedBy { it.position }
        val customObtained = components.sumOf { it.obtainedMarks }
        val totalObtained = res.obtainedMarks + customObtained

        grandFull += res.fullMarks
        grandObtained += totalObtained
        if (totalObtained < (res.fullMarks * 0.35)) isPassed = false

        val compSummary = if (components.isNotEmpty()) {
            components.joinToString(" | ") { "${it.componentName}: ${it.obtainedMarks}/${it.maxMarks}" }
        } else {
            listOfNotNull(
                if (res.writtenMarks > 0) "Written: ${res.writtenMarks}" else null,
                if (res.oralMarks > 0) "Oral: ${res.oralMarks}" else null,
                if (res.practicalMarks > 0) "Practical: ${res.practicalMarks}" else null
            ).joinToString(" | ").ifBlank { "-" }
        }

        val line1 = compSummary.take(38)
        val line2 = if (compSummary.length > 38) compSummary.drop(38).take(42) else ""
        val rowHeight = if (line2.isNotEmpty()) 36f else 26f
        val baseTextY = currentY + 17f

        paint.color = Color.BLACK
        paint.textSize = 9.5f
        paint.isFakeBoldText = true
        canvas.drawText(res.subjectName.take(22), tableLeft + 10f, baseTextY, paint)
        paint.isFakeBoldText = false
        paint.textSize = 8.5f
        canvas.drawText(line1, 190f, baseTextY, paint)
        if (line2.isNotEmpty()) {
            canvas.drawText(line2, 190f, currentY + 29f, paint)
        }
        paint.textSize = 9.5f
        canvas.drawText(res.fullMarks.toString(), 405f, baseTextY, paint)
        paint.isFakeBoldText = true
        canvas.drawText(totalObtained.toString(), 455f, baseTextY, paint)
        canvas.drawText(res.grade, 512f, baseTextY, paint)
        paint.isFakeBoldText = false

        paint.color = Color.parseColor("#E2E8F0")
        paint.strokeWidth = 1f
        paint.style = Paint.Style.STROKE
        canvas.drawLine(tableLeft, currentY + rowHeight, tableRight, currentY + rowHeight, paint)
        paint.style = Paint.Style.FILL
        currentY += rowHeight
    }

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    paint.color = Color.parseColor("#CBD5E1")
    canvas.drawRect(tableLeft, tableTop, tableRight, currentY, paint)
    paint.style = Paint.Style.FILL

    currentY += 18f
    val percentage = if (grandFull > 0) (grandObtained.toDouble() / grandFull * 100.0) else 0.0
    val finalStatus = if (isPassed) "PASSED" else "FAILED"
    val overallGrade = when {
        percentage >= 90 -> "AA"
        percentage >= 80 -> "A+"
        percentage >= 70 -> "A"
        percentage >= 60 -> "B+"
        percentage >= 50 -> "B"
        percentage >= 35 -> "C"
        percentage >= 25 -> "D"
        else -> "F"
    }

    paint.color = Color.parseColor("#F1F5F9")
    canvas.drawRoundRect(tableLeft, currentY, tableRight, currentY + 54f, 6f, 6f, paint)

    paint.color = Color.parseColor("#0F3D6E")
    paint.textSize = 10.5f
    paint.isFakeBoldText = true
    canvas.drawText("Grand Total: $grandObtained / $grandFull", tableLeft + 14f, currentY + 23f, paint)
    canvas.drawText("Percentage: ${FeeCalculator.formatMoney(percentage)}%", tableLeft + 14f, currentY + 41f, paint)
    canvas.drawText("Overall Grade: $overallGrade", 240f, currentY + 32f, paint)

    paint.color = if (isPassed) Color.parseColor("#16A34A") else Color.parseColor("#DC2626")
    paint.textSize = 13f
    canvas.drawText("Result: $finalStatus", 420f, currentY + 32f, paint)

    val signY = a4Height - 90f
    paint.color = Color.GRAY
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1f
    canvas.drawLine(50f, signY, 180f, signY, paint)
    canvas.drawLine((a4Width - 180).toFloat(), signY, (a4Width - 50).toFloat(), signY, paint)

    paint.style = Paint.Style.FILL
    paint.color = Color.BLACK
    paint.textSize = 9.5f
    paint.isFakeBoldText = false
    paint.textAlign = Paint.Align.CENTER
    canvas.drawText("Class Teacher Signature", 115f, signY + 18f, paint)
    canvas.drawText("Principal / Seal", (a4Width - 115).toFloat(), signY + 18f, paint)
}
