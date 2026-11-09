package com.school.asn.core.utils

import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.*
import com.school.asn.core.utils.getSystemCurrentDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class SchoolBackupManager(private val database: AppDatabase) {

    private fun escapeJson(s: String): String {
        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }

    private fun getString(map: Map<String, Any?>, key: String, default: String = ""): String {
        val v = map[key]?.toString()?.trim()
        return if (v.isNullOrEmpty()) default else v
    }

    private fun getDouble(map: Map<String, Any?>, key: String, default: Double = 0.0): Double {
        val v = map[key]
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: default
            else -> default
        }
    }

    private fun getLong(map: Map<String, Any?>, key: String, default: Long = 0L): Long {
        val v = map[key]
        return when (v) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: default
            else -> default
        }
    }

    private fun getBoolean(map: Map<String, Any?>, key: String, default: Boolean = true): Boolean {
        val v = map[key]
        return when (v) {
            is Boolean -> v
            is String -> v.toBooleanStrictOrNull() ?: default
            else -> default
        }
    }

    suspend fun generateBackupJson(schoolCode: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val schoolObj = database.schoolDao().getSchoolByCode(schoolCode)
        val batches = database.batchDao().getBatchesBySchool(schoolCode).first()
        val students = database.studentDao().getStudentsBySchool(schoolCode).first()
        val staffList = database.staffDao().getStaffBySchool(schoolCode).first()
        val fees = database.feeDao().getFeeRecordsBySchool(schoolCode).first()
        val expenses = database.expenseDao().getExpensesBySchool(schoolCode).first()
        val attendance = database.attendanceDao().getAttendanceBySchool(schoolCode).first()

        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"version\": 1,\n")
        sb.append("  \"schoolCode\": \"${escapeJson(schoolCode)}\",\n")
        sb.append("  \"schoolLogoBase64\": \"${escapeJson(schoolObj?.photoBase64.orEmpty())}\",\n")

        // 1. Batches
        sb.append("  \"batches\": [\n")
        batches.forEachIndexed { i, b ->
            sb.append("    {\"id\": ${b.id}, \"batchName\": \"${escapeJson(b.batchName)}\", \"subjects\": \"${escapeJson(b.subjects)}\", \"sections\": \"${escapeJson(b.sections)}\", \"feeTemplateRaw\": \"${escapeJson(b.feeTemplateRaw)}\", \"defaultMonthlyTuition\": ${b.defaultMonthlyTuition}, \"collectTuitionAtAdmission\": ${b.collectTuitionAtAdmission}}")
            if (i < batches.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 2. Students
        sb.append("  \"students\": [\n")
        students.forEachIndexed { i, s ->
            sb.append("    {\"id\": ${s.id}, \"rollNo\": \"${escapeJson(s.rollNo)}\", \"name\": \"${escapeJson(s.name)}\", \"gradeClass\": \"${escapeJson(s.gradeClass)}\", \"section\": \"${escapeJson(s.section)}\", \"guardianName\": \"${escapeJson(s.guardianName)}\", \"phone\": \"${escapeJson(s.phone)}\", \"monthlyFee\": ${s.monthlyFee}, \"admissionDate\": \"${escapeJson(s.admissionDate)}\", \"fatherName\": \"${escapeJson(s.fatherName)}\", \"motherName\": \"${escapeJson(s.motherName)}\", \"dob\": \"${escapeJson(s.dob)}\", \"aadharNumber\": \"${escapeJson(s.aadharNumber)}\", \"caste\": \"${escapeJson(s.caste)}\", \"gender\": \"${escapeJson(s.gender)}\", \"whatsapp\": \"${escapeJson(s.whatsapp)}\", \"address\": \"${escapeJson(s.address)}\", \"admissionFee\": ${s.admissionFee}, \"photoBase64\": \"${escapeJson(s.photoBase64)}\"}")
            if (i < students.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 3. Staff
        sb.append("  \"staff\": [\n")
        staffList.forEachIndexed { i, st ->
            sb.append("    {\"id\": ${st.id}, \"name\": \"${escapeJson(st.name)}\", \"role\": \"${escapeJson(st.role)}\", \"phone\": \"${escapeJson(st.phone)}\", \"salary\": ${st.salary}, \"joinDate\": \"${escapeJson(st.joinDate)}\", \"gender\": \"${escapeJson(st.gender)}\", \"whatsapp\": \"${escapeJson(st.whatsapp)}\", \"address\": \"${escapeJson(st.address)}\", \"qualification\": \"${escapeJson(st.qualification)}\", \"salaryType\": \"${escapeJson(st.salaryType)}\", \"password\": \"${escapeJson(st.password)}\", \"photoBase64\": \"${escapeJson(st.photoBase64)}\"}")
            if (i < staffList.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 4. Fees
        sb.append("  \"fees\": [\n")
        fees.forEachIndexed { i, f ->
            sb.append("    {\"id\": ${f.id}, \"studentId\": ${f.studentId}, \"studentName\": \"${escapeJson(f.studentName)}\", \"gradeClass\": \"${escapeJson(f.gradeClass)}\", \"amountPaid\": ${f.amountPaid}, \"paymentDate\": \"${escapeJson(f.paymentDate)}\", \"feeMonth\": \"${escapeJson(f.feeMonth)}\", \"paymentMode\": \"${escapeJson(f.paymentMode)}\", \"remarks\": \"${escapeJson(f.remarks)}\"}")
            if (i < fees.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 5. Expenses
        sb.append("  \"expenses\": [\n")
        expenses.forEachIndexed { i, e ->
            sb.append("    {\"id\": ${e.id}, \"title\": \"${escapeJson(e.title)}\", \"category\": \"${escapeJson(e.category)}\", \"amount\": ${e.amount}, \"date\": \"${escapeJson(e.date)}\", \"notes\": \"${escapeJson(e.notes)}\"}")
            if (i < expenses.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 6. Attendance
        sb.append("  \"attendance\": [\n")
        attendance.forEachIndexed { i, a ->
            sb.append("    {\"id\": ${a.id}, \"studentId\": ${a.studentId}, \"studentName\": \"${escapeJson(a.studentName)}\", \"gradeClass\": \"${escapeJson(a.gradeClass)}\", \"staffId\": ${a.staffId}, \"userType\": \"${escapeJson(a.userType)}\", \"date\": \"${escapeJson(a.date)}\", \"status\": \"${escapeJson(a.status)}\"}")
            if (i < attendance.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}")

        val summary = "✓ Exported: ${students.size} Students, ${staffList.size} Staff, ${batches.size} Classes, ${fees.size} Fee Records, ${expenses.size} Expenses, ${attendance.size} Attendance entries."
        Pair(sb.toString(), summary)
    }

    suspend fun restoreBackupJson(schoolCode: String, jsonString: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val parser = MiniJsonParser(jsonString)
            val root = parser.parse() as? Map<String, Any?>
                ?: return@withContext Result.failure(Exception("Invalid JSON backup format"))

            val targetCode = getString(root, "schoolCode", schoolCode)
            val backedUpLogo = getString(root, "schoolLogoBase64")
            if (backedUpLogo.isNotEmpty()) {
                val existingSchool = database.schoolDao().getSchoolByCode(targetCode)
                if (existingSchool != null) {
                    database.schoolDao().insertSchool(existingSchool.copy(photoBase64 = backedUpLogo))
                }
            }

            // Restore Batches
            val batches = (root["batches"] as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
            batches.forEach { b ->
                database.batchDao().insertBatch(
                    BatchEntity(
                        id = getLong(b, "id", 0L),
                        schoolCode = targetCode,
                        batchName = getString(b, "batchName"),
                        subjects = getString(b, "subjects"),
                        sections = getString(b, "sections"),
                        feeTemplateRaw = getString(b, "feeTemplateRaw"),
                        defaultMonthlyTuition = getDouble(b, "defaultMonthlyTuition", 0.0),
                        collectTuitionAtAdmission = getBoolean(b, "collectTuitionAtAdmission", true)
                    )
                )
            }

            // Restore Students
            val students = (root["students"] as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
            students.forEach { s ->
                database.studentDao().insertStudent(
                    StudentEntity(
                        id = getLong(s, "id", 0L),
                        schoolCode = targetCode,
                        rollNo = getString(s, "rollNo"),
                        name = getString(s, "name"),
                        gradeClass = getString(s, "gradeClass"),
                        section = getString(s, "section"),
                        guardianName = getString(s, "guardianName"),
                        phone = getString(s, "phone"),
                        monthlyFee = getDouble(s, "monthlyFee", 0.0),
                        admissionDate = getString(s, "admissionDate", "02/10/2026"),
                        fatherName = getString(s, "fatherName"),
                        motherName = getString(s, "motherName"),
                        dob = getString(s, "dob"),
                        aadharNumber = getString(s, "aadharNumber"),
                        caste = getString(s, "caste"),
                        gender = getString(s, "gender", "Male"),
                        whatsapp = getString(s, "whatsapp"),
                        address = getString(s, "address"),
                        admissionFee = getDouble(s, "admissionFee", 0.0),
                        photoBase64 = getString(s, "photoBase64")
                    )
                )
            }

            // Restore Staff
            val staff = (root["staff"] as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
            staff.forEach { st ->
                database.staffDao().insertStaff(
                    StaffEntity(
                        id = getLong(st, "id", 0L),
                        schoolCode = targetCode,
                        name = getString(st, "name"),
                        role = getString(st, "role", "Teacher"),
                        phone = getString(st, "phone"),
                        salary = getDouble(st, "salary", 0.0),
                        joinDate = getString(st, "joinDate", "02/10/2026"),
                        gender = getString(st, "gender", "Male"),
                        whatsapp = getString(st, "whatsapp"),
                        address = getString(st, "address"),
                        qualification = getString(st, "qualification"),
                        salaryType = getString(st, "salaryType", "Monthly"),
                        password = getString(st, "password"),
                        photoBase64 = getString(st, "photoBase64")
                    )
                )
            }

            // Restore Fees
            val fees = (root["fees"] as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
            fees.forEach { f ->
                database.feeDao().insertFeeRecord(
                    FeeRecordEntity(
                        id = getLong(f, "id", 0L),
                        schoolCode = targetCode,
                        studentId = getLong(f, "studentId", 0L),
                        studentName = getString(f, "studentName"),
                        gradeClass = getString(f, "gradeClass"),
                        amountPaid = getDouble(f, "amountPaid", 0.0),
                        paymentDate = getString(f, "paymentDate"),
                        feeMonth = getString(f, "feeMonth"),
                        paymentMode = getString(f, "paymentMode", "CASH"),
                        remarks = getString(f, "remarks")
                    )
                )
            }

            // Restore Expenses
            val expenses = (root["expenses"] as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
            expenses.forEach { e ->
                database.expenseDao().insertExpense(
                    ExpenseEntity(
                        id = getLong(e, "id", 0L),
                        schoolCode = targetCode,
                        title = getString(e, "title"),
                        category = getString(e, "category"),
                        amount = getDouble(e, "amount", 0.0),
                        date = getString(e, "date"),
                        notes = getString(e, "notes")
                    )
                )
            }

            // Restore Attendance
            val attendance = (root["attendance"] as? List<*>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList()
            if (attendance.isNotEmpty()) {
                val attEntities = attendance.map { a ->
                    AttendanceEntity(
                        id = getLong(a, "id", 0L),
                        schoolCode = targetCode,
                        studentId = getLong(a, "studentId", 0L),
                        studentName = getString(a, "studentName"),
                        gradeClass = getString(a, "gradeClass"),
                        staffId = getLong(a, "staffId", 0L),
                        userType = getString(a, "userType", "STUDENT"),
                        date = getString(a, "date"),
                        status = getString(a, "status", "PRESENT")
                    )
                }
                database.attendanceDao().insertAll(attEntities)
            }

            Result.success("Restored successfully: ${students.size} Students, ${staff.size} Staff, ${batches.size} Classes, ${fees.size} Fee Records, and ${expenses.size} Expenses.")
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    fun parseXlsxBytes(bytes: ByteArray): String = parseXlsxBytesStandalone(bytes)

    private fun splitCsvOrTsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '\"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '\"') {
                    sb.append('\"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == delimiter && !inQuotes) {
                result.add(sb.toString().trim())
                sb.clear()
            } else {
                sb.append(c)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }

    suspend fun importStudentsFromExcelCsv(
        schoolCode: String,
        rawText: String,
        settlePastMonthsAutomatically: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanText = rawText.replace("\uFEFF", "").trim()
            val lines = cleanText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) {
                return@withContext Result.failure(Exception("Excel/CSV data is empty!"))
            }

            val firstLine = lines.first()
            val delimiter = when {
                firstLine.contains('\t') -> '\t'
                firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
                else -> ','
            }

            val firstCells = splitCsvOrTsvLine(firstLine, delimiter).map { it.lowercase().trim() }
            val hasHeader = firstCells.any {
                it.contains("name") || it.contains("roll") || it.contains("class") ||
                it.contains("phone") || it.contains("mobile") || it.contains("fee")
            }

            var idxRoll = 0
            var idxName = 1
            var idxClass = 2
            var idxSection = -1
            var idxFather = 3
            var idxMother = 4
            var idxPhone = 5
            var idxWhatsapp = -1
            var idxMonthlyFee = -1
            var idxPendingDue = 6
            var idxGender = 7
            var idxAdmissionDate = 8
            var idxDob = 9
            var idxCaste = 10
            var idxAddress = 11

            if (hasHeader) {
                idxRoll = -1
                idxName = -1
                idxClass = -1
                idxSection = -1
                idxFather = -1
                idxMother = -1
                idxPhone = -1
                idxWhatsapp = -1
                idxMonthlyFee = -1
                idxPendingDue = -1
                idxGender = -1
                idxAdmissionDate = -1
                idxDob = -1
                idxCaste = -1
                idxAddress = -1
                firstCells.forEachIndexed { index, col ->
                    when {
                        col.contains("roll") -> idxRoll = index
                        col.contains("student") || col == "name" || col.contains("full name") -> idxName = index
                        col.contains("class") || col.contains("grade") || col.contains("batch") || col.contains("std") -> idxClass = index
                        col.contains("sec") -> idxSection = index
                        col.contains("father") || col.contains("guardian") || col.contains("parent") -> idxFather = index
                        col.contains("mother") -> idxMother = index
                        col.contains("whatsapp") -> idxWhatsapp = index
                        col.contains("phone") || col.contains("mobile") || col.contains("contact") -> idxPhone = index
                        col.contains("monthly") || col.contains("tuition") -> idxMonthlyFee = index
                        col.contains("due") || col.contains("admission fee") || col.contains("balance") || col.contains("arrears") -> idxPendingDue = index
                        col.contains("gender") || col.contains("sex") -> idxGender = index
                        col.contains("admission date") || col.contains("join") || col == "date" -> idxAdmissionDate = index
                        col.contains("dob") || col.contains("birth") -> idxDob = index
                        col.contains("caste") || col.contains("category") -> idxCaste = index
                        col.contains("address") || col.contains("village") || col.contains("city") -> idxAddress = index
                    }
                }
            }

            val dataRows = if (hasHeader) lines.drop(1) else lines
            val initialBatchesList = database.batchDao().getBatchesBySchool(schoolCode).first()
            if (initialBatchesList.isEmpty()) {
                return@withContext Result.failure(Exception("No classes found in school! Please add classes first before importing students."))
            }
            val existingStudents = database.studentDao().getStudentsBySchool(schoolCode).first().toMutableList()

            fun findMatchingBatch(inputClass: String): com.school.asn.core.database.entity.BatchEntity? {
                val trimmed = inputClass.trim()
                if (trimmed.isEmpty()) return null
                return initialBatchesList.find { b ->
                    b.batchName.trim().equals(trimmed, ignoreCase = true)
                } ?: initialBatchesList.find { b ->
                    val cleanB = b.batchName.replace(Regex("[^A-Za-z0-9]"), "")
                    val cleanG = trimmed.replace(Regex("[^A-Za-z0-9]"), "")
                    cleanB.isNotEmpty() && cleanB.equals(cleanG, ignoreCase = true)
                } ?: initialBatchesList.find { b ->
                    val bDigits = b.batchName.filter { it.isDigit() }
                    val gDigits = trimmed.filter { it.isDigit() }
                    bDigits.isNotEmpty() && bDigits == gDigits
                }
            }

            val classMaxRollMap = mutableMapOf<String, Int>()
            existingStudents.forEach { st ->
                val key = st.gradeClass.ifEmpty { "General" }.lowercase()
                val rNum = st.rollNo.filter { it.isDigit() }.toIntOrNull() ?: 0
                val curMax = classMaxRollMap[key] ?: 0
                if (rNum > curMax) classMaxRollMap[key] = rNum
            }

            val sysDateObj = getSystemCurrentDate()
            val currentYear = sysDateObj.year
            val currentMonthIndex = sysDateObj.monthIndex
            val currentDatestr = "01/${(currentMonthIndex + 1).toString().padStart(2, '0')}/$currentYear"

            var importedCount = 0
            var updatedCount = 0
            var newClassesCount = 0

            for (row in dataRows) {
                val cols = splitCsvOrTsvLine(row, delimiter)
                if (cols.all { it.isBlank() }) continue

                val studentName = cols.getOrNull(idxName)?.trim().orEmpty()
                if (studentName.isEmpty()) continue

                val rawClass = cols.getOrNull(idxClass)?.trim().orEmpty()
                val matchedBatch = findMatchingBatch(rawClass)
                if (matchedBatch == null) {
                    // NEVER create any class; skip row if it does not match school classes
                    newClassesCount++ // reused as skipped counter
                    continue
                }
                val gradeClass = matchedBatch.batchName
                val classKey = gradeClass.lowercase()
                val rawRoll = cols.getOrNull(idxRoll)?.trim().orEmpty()

                val section = if (idxSection >= 0) cols.getOrNull(idxSection)?.trim().orEmpty() else ""
                val father = if (idxFather >= 0) cols.getOrNull(idxFather)?.trim().orEmpty() else ""
                val mother = if (idxMother >= 0) cols.getOrNull(idxMother)?.trim().orEmpty() else ""
                val phone = if (idxPhone >= 0) cols.getOrNull(idxPhone)?.trim().orEmpty() else ""
                val whatsapp = if (idxWhatsapp >= 0) cols.getOrNull(idxWhatsapp)?.trim().orEmpty().ifEmpty { phone } else phone
                val monthlyFee = cols.getOrNull(idxMonthlyFee)?.replace("₹", "")?.replace(",", "")?.trim()?.toDoubleOrNull() ?: 0.0
                val pendingDue = cols.getOrNull(idxPendingDue)?.replace("₹", "")?.replace(",", "")?.trim()?.toDoubleOrNull() ?: 0.0
                val gender = if (idxGender >= 0) cols.getOrNull(idxGender)?.trim().orEmpty().ifEmpty { "Male" } else "Male"
                val rawAdmDate = if (idxAdmissionDate >= 0) cols.getOrNull(idxAdmissionDate)?.trim().orEmpty() else ""
                val admDate: String = if (rawAdmDate.isNotEmpty()) {
                    val p = rawAdmDate.split("/", "-", ".")
                    val d = p.getOrNull(0)?.toIntOrNull()?.let { it.coerceIn(1, 31).toString().padStart(2, '0') } ?: "01"
                    val m = p.getOrNull(1)?.toIntOrNull()?.let { it.coerceIn(1, 12).toString().padStart(2, '0') } ?: (currentMonthIndex + 1).toString().padStart(2, '0')
                    // Start due month strictly from admission month in current session (not 2 or 3 years ago)
                    "$d/$m/$currentYear"
                } else {
                    currentDatestr
                }
                val dob = if (idxDob >= 0) cols.getOrNull(idxDob)?.trim().orEmpty() else ""
                val caste = if (idxCaste >= 0) cols.getOrNull(idxCaste)?.trim().orEmpty() else ""
                val address = if (idxAddress >= 0) cols.getOrNull(idxAddress)?.trim().orEmpty() else ""

                val duplicate = existingStudents.find {
                    it.name.equals(studentName, ignoreCase = true) &&
                    it.gradeClass.equals(gradeClass, ignoreCase = true)
                }

                val finalRoll = when {
                    rawRoll.isNotEmpty() -> {
                        val parsedNum = rawRoll.filter { it.isDigit() }.toIntOrNull() ?: 0
                        val curMax = classMaxRollMap[classKey] ?: 0
                        if (parsedNum > curMax) classMaxRollMap[classKey] = parsedNum
                        rawRoll
                    }
                    duplicate != null && duplicate.rollNo.isNotBlank() -> duplicate.rollNo
                    else -> {
                        val nextRoll = (classMaxRollMap[classKey] ?: 0) + 1
                        classMaxRollMap[classKey] = nextRoll
                        nextRoll.toString()
                    }
                }

                val classDefaultFee = matchedBatch.defaultMonthlyTuition
                val effectiveMonthlyFee = when {
                    monthlyFee > 0.0 -> monthlyFee
                    duplicate != null && duplicate.monthlyFee > 0.0 -> duplicate.monthlyFee
                    else -> classDefaultFee
                }

                val studentToSave = StudentEntity(
                    id = duplicate?.id ?: 0L,
                    schoolCode = schoolCode,
                    rollNo = finalRoll,
                    name = studentName,
                    gradeClass = gradeClass,
                    section = section.ifEmpty { duplicate?.section.orEmpty().ifEmpty { "A" } },
                    guardianName = father.ifEmpty { duplicate?.guardianName.orEmpty() },
                    fatherName = father.ifEmpty { duplicate?.fatherName.orEmpty() },
                    motherName = mother.ifEmpty { duplicate?.motherName.orEmpty() },
                    phone = phone.ifEmpty { duplicate?.phone.orEmpty() },
                    whatsapp = whatsapp.ifEmpty { duplicate?.whatsapp.orEmpty() },
                    monthlyFee = effectiveMonthlyFee,
                    admissionFee = pendingDue,
                    admissionDate = admDate,
                    dob = dob.ifEmpty { duplicate?.dob.orEmpty() },
                    caste = caste.ifEmpty { duplicate?.caste.orEmpty() },
                    gender = gender,
                    address = address.ifEmpty { duplicate?.address.orEmpty() },
                    photoBase64 = duplicate?.photoBase64.orEmpty()
                )

                val savedId = database.studentDao().insertStudent(studentToSave)
                val effectiveStudentId = if (duplicate != null && duplicate.id != 0L) duplicate.id else savedId

                val finalStudentToPush = studentToSave.copy(id = effectiveStudentId)
                try {
                    com.school.asn.core.firebase.FirestoreSyncService(database).pushStudentRecord(schoolCode, finalStudentToPush)
                } catch (_: Exception) {}

// Dues strictly start from admission month; no fake past payment records generated

                if (duplicate != null) {
                    updatedCount++
                } else {
                    importedCount++
                }
            }

            if (importedCount == 0 && updatedCount == 0) {
                Result.failure(Exception("No valid student rows found. Please check your Excel columns."))
            } else {
                val summaryParts = mutableListOf<String>()
                if (importedCount > 0) summaryParts.add("$importedCount students imported")
                if (updatedCount > 0) summaryParts.add("$updatedCount updated")
                if (newClassesCount > 0) summaryParts.add("$newClassesCount skipped (class not matched)")
                Result.success("✓ Import Complete: " + summaryParts.joinToString(", ") + "!")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

fun parseXlsxBytesStandalone(bytes: ByteArray): String {
    try {
        val sharedStrings = mutableListOf<String>()
        val sheetXmlList = mutableListOf<String>()

        val zis = java.util.zip.ZipInputStream(bytes.inputStream())
        var entry = zis.nextEntry
        while (entry != null) {
            val name = entry.name
            if (name == "xl/sharedStrings.xml") {
                val xml = zis.bufferedReader().readText()
                val tRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
                tRegex.findAll(xml).forEach { m ->
                    sharedStrings.add(
                        m.groupValues[1]
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace("&apos;", "'")
                    )
                }
            } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                sheetXmlList.add(zis.bufferedReader().readText())
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }

        val sheetContent = sheetXmlList.firstOrNull() ?: return ""
        val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex("<c([^>]*)>(.*?)</c>", RegexOption.DOT_MATCHES_ALL)
        val vRegex = Regex("<v[^>]*>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
        val tRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
        val refRegex = Regex("r=\"([A-Z]+)[0-9]+\"")

        val csvLines = mutableListOf<String>()
        rowRegex.findAll(sheetContent).forEach { rowMatch ->
            val rowBody = rowMatch.groupValues[1]
            val rowCells = mutableMapOf<String, String>()
            cellRegex.findAll(rowBody).forEach { cellMatch ->
                val cellAttr = cellMatch.groupValues[1]
                val cellBody = cellMatch.groupValues[2]
                val colLetter = refRegex.find(cellAttr)?.groupValues?.get(1) ?: "A"

                val rawVal = when {
                    cellAttr.contains("t=\"s\"") -> {
                        val idx = vRegex.find(cellBody)?.groupValues?.get(1)?.trim()?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    cellAttr.contains("t=\"inlineStr\"") || cellAttr.contains("t=\"str\"") -> {
                        tRegex.find(cellBody)?.groupValues?.get(1) ?: ""
                    }
                    else -> {
                        vRegex.find(cellBody)?.groupValues?.get(1)
                            ?: tRegex.find(cellBody)?.groupValues?.get(1)
                            ?: ""
                    }
                }

                val cleanVal = rawVal
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&apos;", "'")
                    .trim()

                rowCells[colLetter] = cleanVal
            }

            if (rowCells.isNotEmpty()) {
                val rowValues = mutableListOf<String>()
                var colChar = 'A'
                while (colChar <= 'N') {
                    val cellText = rowCells[colChar.toString()].orEmpty().replace("\"", "\"\"")
                    rowValues.add("\"$cellText\"")
                    colChar++
                }
                csvLines.add(rowValues.joinToString(","))
            }
        }
        return csvLines.joinToString("\n")
    } catch (e: Exception) {
        e.printStackTrace()
        return ""
    }
}

class MiniJsonParser(private val json: String) {
    private var i = 0

    private fun skip() {
        while (i < json.length && json[i].isWhitespace()) i++
    }

    fun parse(): Any? {
        skip()
        if (i >= json.length) return null
        return when (json[i]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        i++ // consume '{'
        skip()
        if (i < json.length && json[i] == '}') {
            i++
            return map
        }
        while (i < json.length) {
            skip()
            val key = parseString()
            skip()
            if (i < json.length && json[i] == ':') i++
            skip()
            val value = parse()
            map[key] = value
            skip()
            if (i < json.length && json[i] == ',') {
                i++
            } else if (i < json.length && json[i] == '}') {
                i++
                break
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        val list = mutableListOf<Any?>()
        i++ // consume '['
        skip()
        if (i < json.length && json[i] == ']') {
            i++
            return list
        }
        while (i < json.length) {
            val item = parse()
            list.add(item)
            skip()
            if (i < json.length && json[i] == ',') {
                i++
            } else if (i < json.length && json[i] == ']') {
                i++
                break
            }
        }
        return list
    }

    private fun parseString(): String {
        i++ // consume '"'
        val sb = StringBuilder()
        while (i < json.length) {
            val c = json[i++]
            if (c == '"') break
            if (c == '\\' && i < json.length) {
                when (val esc = json[i++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '/' -> sb.append('/')
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun parseBoolean(): Boolean {
        if (json.startsWith("true", i)) {
            i += 4
            return true
        }
        if (json.startsWith("false", i)) {
            i += 5
            return false
        }
        return false
    }

    private fun parseNull(): Any? {
        if (json.startsWith("null", i)) i += 4
        return null
    }

    private fun parseNumber(): Number {
        val start = i
        if (i < json.length && (json[i] == '-' || json[i] == '+')) i++
        while (i < json.length && (json[i].isDigit() || json[i] == '.' || json[i] == 'e' || json[i] == 'E')) i++
        val numStr = json.substring(start, i)
        return if (numStr.contains('.')) {
            numStr.toDoubleOrNull() ?: 0.0
        } else {
            numStr.toLongOrNull() ?: 0L
        }
    }
}
