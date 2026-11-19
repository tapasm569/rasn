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

    private fun getString(map: Map<*, *>, key: String, default: String = ""): String {
        val v = map[key]?.toString()?.trim()
        return if (v.isNullOrEmpty()) default else v
    }

    private fun getDouble(map: Map<*, *>, key: String, default: Double = 0.0): Double {
        val v = map[key]
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: default
            else -> default
        }
    }

    private fun getLong(map: Map<*, *>, key: String, default: Long = 0L): Long {
        val v = map[key]
        return when (v) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: default
            else -> default
        }
    }

    private fun getInt(map: Map<*, *>, key: String, default: Int = 0): Int {
        val v = map[key]
        return when (v) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: default
            else -> default
        }
    }

    private fun getBoolean(map: Map<*, *>, key: String, default: Boolean = true): Boolean {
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
        val lateFeeRules = database.feeDao().getLateFeeRulesList(schoolCode)
        val expenses = database.expenseDao().getExpensesBySchool(schoolCode).first()
        val attendance = database.attendanceDao().getAttendanceBySchool(schoolCode).first()
        val examDefs = database.examDao().getExamDefinitionsList(schoolCode)
        val examResults = database.examDao().getAllExamResultsList(schoolCode)
        val timetables = database.timetableDao().getTimetableBySchool(schoolCode).first()
        val enquiries = database.enquiryDao().getEnquiriesBySchool(schoolCode).first()
        val announcements = database.announcementDao().getAnnouncementsBySchool(schoolCode).first()
        val leaves = database.leaveDao().getLeavesBySchool(schoolCode).first()
        val staffLogs = database.staffLogDao().getStaffLogsBySchool(schoolCode).first()
        val onlineClasses = database.onlineClassDao().getOnlineClassesBySchool(schoolCode).first()
        val questionBank = database.questionBankDao().getQuestionsBySchool(schoolCode).first()

        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"version\": 2,\n")
        sb.append("  \"schoolCode\": \"${escapeJson(schoolCode)}\",\n")
        sb.append("  \"schoolName\": \"${escapeJson(schoolObj?.schoolName.orEmpty())}\",\n")
        sb.append("  \"schoolPhone\": \"${escapeJson(schoolObj?.phone.orEmpty())}\",\n")
        sb.append("  \"schoolEmail\": \"${escapeJson(schoolObj?.email.orEmpty())}\",\n")
        sb.append("  \"schoolAddress\": \"${escapeJson(schoolObj?.address.orEmpty())}\",\n")
        sb.append("  \"masterSubjects\": \"${escapeJson(schoolObj?.masterSubjects.orEmpty())}\",\n")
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

        // 4. Fees (with full breakdown)
        sb.append("  \"fees\": [\n")
        fees.forEachIndexed { i, f ->
            sb.append("    {\"id\": ${f.id}, \"studentId\": ${f.studentId}, \"studentName\": \"${escapeJson(f.studentName)}\", \"gradeClass\": \"${escapeJson(f.gradeClass)}\", \"amountPaid\": ${f.amountPaid}, \"paymentDate\": \"${escapeJson(f.paymentDate)}\", \"feeMonth\": \"${escapeJson(f.feeMonth)}\", \"paymentMode\": \"${escapeJson(f.paymentMode)}\", \"remarks\": \"${escapeJson(f.remarks)}\", \"receiptNo\": \"${escapeJson(f.receiptNo)}\", \"baseAmount\": ${f.baseAmount}, \"lateFeeAmount\": ${f.lateFeeAmount}, \"waivedFineAmount\": ${f.waivedFineAmount}}")
            if (i < fees.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 5. Late Fee Rules
        sb.append("  \"lateFeeRules\": [\n")
        lateFeeRules.forEachIndexed { i, r ->
            sb.append("    {\"dayFrom\": ${r.dayFrom}, \"dayTo\": ${r.dayTo}, \"fineAmount\": ${r.fineAmount}}")
            if (i < lateFeeRules.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 6. Expenses
        sb.append("  \"expenses\": [\n")
        expenses.forEachIndexed { i, e ->
            sb.append("    {\"id\": ${e.id}, \"title\": \"${escapeJson(e.title)}\", \"category\": \"${escapeJson(e.category)}\", \"amount\": ${e.amount}, \"date\": \"${escapeJson(e.date)}\", \"notes\": \"${escapeJson(e.notes)}\"}")
            if (i < expenses.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 7. Attendance
        sb.append("  \"attendance\": [\n")
        attendance.forEachIndexed { i, a ->
            sb.append("    {\"id\": ${a.id}, \"studentId\": ${a.studentId}, \"studentName\": \"${escapeJson(a.studentName)}\", \"gradeClass\": \"${escapeJson(a.gradeClass)}\", \"staffId\": ${a.staffId}, \"userType\": \"${escapeJson(a.userType)}\", \"date\": \"${escapeJson(a.date)}\", \"status\": \"${escapeJson(a.status)}\"}")
            if (i < attendance.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 8. Exam Definitions (with Subjects & Components)
        sb.append("  \"examDefinitions\": [\n")
        examDefs.forEachIndexed { i, ex ->
            val subs = database.examDao().getSubjectsForExam(ex.id)
            sb.append("    {\"id\": ${ex.id}, \"examName\": \"${escapeJson(ex.examName)}\", \"targetClass\": \"${escapeJson(ex.targetClass)}\", \"examDate\": \"${escapeJson(ex.examDate)}\", \"academicYear\": ${ex.academicYear}, \"subjects\": [")
            subs.forEachIndexed { sIdx, sub ->
                val comps = database.examDao().getExamSubjectComponents(sub.id)
                sb.append("{\"subjectName\": \"${escapeJson(sub.subjectName)}\", \"fullMarks\": ${sub.fullMarks}, \"hasWritten\": ${sub.hasWritten}, \"maxWritten\": ${sub.maxWritten}, \"hasOral\": ${sub.hasOral}, \"maxOral\": ${sub.maxOral}, \"hasPractical\": ${sub.hasPractical}, \"maxPractical\": ${sub.maxPractical}, \"components\": [")
                comps.forEachIndexed { cIdx, c ->
                    sb.append("{\"componentName\": \"${escapeJson(c.componentName)}\", \"maxMarks\": ${c.maxMarks}, \"position\": ${c.position}}")
                    if (cIdx < comps.size - 1) sb.append(", ")
                }
                sb.append("]}")
                if (sIdx < subs.size - 1) sb.append(", ")
            }
            sb.append("]}")
            if (i < examDefs.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 9. Exam Results (with Component Marks)
        sb.append("  \"examResults\": [\n")
        examResults.forEachIndexed { i, r ->
            val comps = database.examDao().getExamResultComponents(r.id)
            sb.append("    {\"id\": ${r.id}, \"studentId\": ${r.studentId}, \"examName\": \"${escapeJson(r.examName)}\", \"academicYear\": ${r.academicYear}, \"subjectName\": \"${escapeJson(r.subjectName)}\", \"fullMarks\": ${r.fullMarks}, \"writtenMarks\": ${r.writtenMarks}, \"oralMarks\": ${r.oralMarks}, \"practicalMarks\": ${r.practicalMarks}, \"grade\": \"${escapeJson(r.grade)}\", \"submittedByTeacher\": \"${escapeJson(r.submittedByTeacher)}\", \"approvalStatus\": \"${escapeJson(r.approvalStatus)}\", \"components\": [")
            comps.forEachIndexed { cIdx, c ->
                sb.append("{\"componentName\": \"${escapeJson(c.componentName)}\", \"maxMarks\": ${c.maxMarks}, \"obtainedMarks\": ${c.obtainedMarks}, \"position\": ${c.position}}")
                if (cIdx < comps.size - 1) sb.append(", ")
            }
            sb.append("]}")
            if (i < examResults.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 10. Timetables
        sb.append("  \"timetables\": [\n")
        timetables.forEachIndexed { i, t ->
            sb.append("    {\"id\": ${t.id}, \"gradeClass\": \"${escapeJson(t.gradeClass)}\", \"dayOfWeek\": \"${escapeJson(t.dayOfWeek)}\", \"periodNo\": ${t.periodNo}, \"timeSlot\": \"${escapeJson(t.timeSlot)}\", \"subject\": \"${escapeJson(t.subject)}\", \"teacherName\": \"${escapeJson(t.teacherName)}\"}")
            if (i < timetables.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 11. Enquiries
        sb.append("  \"enquiries\": [\n")
        enquiries.forEachIndexed { i, e ->
            sb.append("    {\"id\": ${e.id}, \"studentName\": \"${escapeJson(e.studentName)}\", \"parentName\": \"${escapeJson(e.parentName)}\", \"phone\": \"${escapeJson(e.phone)}\", \"gradeClass\": \"${escapeJson(e.gradeClass)}\", \"date\": \"${escapeJson(e.date)}\", \"status\": \"${escapeJson(e.status)}\", \"notes\": \"${escapeJson(e.notes)}\"}")
            if (i < enquiries.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 12. Announcements
        sb.append("  \"announcements\": [\n")
        announcements.forEachIndexed { i, a ->
            sb.append("    {\"id\": ${a.id}, \"title\": \"${escapeJson(a.title)}\", \"message\": \"${escapeJson(a.message)}\", \"targetAudience\": \"${escapeJson(a.targetAudience)}\", \"priority\": \"${escapeJson(a.priority)}\", \"date\": \"${escapeJson(a.date)}\"}")
            if (i < announcements.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 13. Leave Requests
        sb.append("  \"leaveRequests\": [\n")
        leaves.forEachIndexed { i, l ->
            sb.append("    {\"id\": ${l.id}, \"applicantName\": \"${escapeJson(l.applicantName)}\", \"applicantType\": \"${escapeJson(l.applicantType)}\", \"startDate\": \"${escapeJson(l.startDate)}\", \"endDate\": \"${escapeJson(l.endDate)}\", \"reason\": \"${escapeJson(l.reason)}\", \"status\": \"${escapeJson(l.status)}\"}")
            if (i < leaves.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 14. Staff Logs
        sb.append("  \"staffLogs\": [\n")
        staffLogs.forEachIndexed { i, sl ->
            sb.append("    {\"id\": ${sl.id}, \"staffId\": ${sl.staffId}, \"staffName\": \"${escapeJson(sl.staffName)}\", \"date\": \"${escapeJson(sl.date)}\", \"checkIn\": \"${escapeJson(sl.checkIn)}\", \"checkOut\": \"${escapeJson(sl.checkOut)}\", \"activityNote\": \"${escapeJson(sl.activityNote)}\", \"status\": \"${escapeJson(sl.status)}\"}")
            if (i < staffLogs.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 15. Online Classes
        sb.append("  \"onlineClasses\": [\n")
        onlineClasses.forEachIndexed { i, oc ->
            sb.append("    {\"id\": ${oc.id}, \"gradeClass\": \"${escapeJson(oc.gradeClass)}\", \"subject\": \"${escapeJson(oc.subject)}\", \"title\": \"${escapeJson(oc.title)}\", \"meetingUrl\": \"${escapeJson(oc.meetingUrl)}\", \"classDate\": \"${escapeJson(oc.classDate)}\", \"classTime\": \"${escapeJson(oc.classTime)}\"}")
            if (i < onlineClasses.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        // 16. Question Bank / Study Materials
        sb.append("  \"questionBank\": [\n")
        questionBank.forEachIndexed { i, qb ->
            sb.append("    {\"id\": ${qb.id}, \"gradeClass\": \"${escapeJson(qb.gradeClass)}\", \"subject\": \"${escapeJson(qb.subject)}\", \"chapterTopic\": \"${escapeJson(qb.chapterTopic)}\", \"questionText\": \"${escapeJson(qb.questionText)}\", \"answerKey\": \"${escapeJson(qb.answerKey)}\", \"questionType\": \"${escapeJson(qb.questionType)}\", \"attachmentUrl\": \"${escapeJson(qb.attachmentUrl)}\", \"attachmentType\": \"${escapeJson(qb.attachmentType)}\", \"attachmentName\": \"${escapeJson(qb.attachmentName)}\", \"assignedBy\": \"${escapeJson(qb.assignedBy)}\", \"createdAt\": ${qb.createdAt}}")
            if (i < questionBank.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}")

        val summary = "✓ Exported: ${students.size} Students, ${staffList.size} Staff, ${batches.size} Classes, ${fees.size} Fee Records, ${examDefs.size} Exams, ${examResults.size} Marks, ${expenses.size} Expenses, ${attendance.size} Attendance, ${timetables.size} Timetables, ${enquiries.size} Enquiries, ${announcements.size} Notices."
        Pair(sb.toString(), summary)
    }

    suspend fun restoreBackupJson(schoolCode: String, jsonString: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val parser = MiniJsonParser(jsonString)
            val root = parser.parse() as? Map<*, *>
                ?: return@withContext Result.failure(Exception("Invalid JSON backup format"))

            val targetCode = getString(root, "schoolCode", schoolCode)
            val backedUpLogo = getString(root, "schoolLogoBase64")
            val backedUpName = getString(root, "schoolName")
            val backedUpPhone = getString(root, "schoolPhone")
            val backedUpEmail = getString(root, "schoolEmail")
            val backedUpAddress = getString(root, "schoolAddress")
            val backedUpSubjects = getString(root, "masterSubjects")
            val existingSchool = database.schoolDao().getSchoolByCode(targetCode)
            if (existingSchool != null) {
                database.schoolDao().insertSchool(
                    existingSchool.copy(
                        schoolName = backedUpName.ifEmpty { existingSchool.schoolName },
                        phone = backedUpPhone.ifEmpty { existingSchool.phone },
                        email = backedUpEmail.ifEmpty { existingSchool.email },
                        address = backedUpAddress.ifEmpty { existingSchool.address },
                        masterSubjects = backedUpSubjects.ifEmpty { existingSchool.masterSubjects },
                        photoBase64 = backedUpLogo.ifEmpty { existingSchool.photoBase64 }
                    )
                )
            }

            // 1. Batches
            val batches = (root["batches"] as? List<*>)?.filterIsInstance>() ?: emptyList()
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

            // 2. Students
            val students = (root["students"] as? List<*>)?.filterIsInstance>() ?: emptyList()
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

            // 3. Staff
            val staff = (root["staff"] as? List<*>)?.filterIsInstance>() ?: emptyList()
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

            // 4. Fees (with full breakdown)
            val fees = (root["fees"] as? List<*>)?.filterIsInstance>() ?: emptyList()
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
                        remarks = getString(f, "remarks"),
                        receiptNo = getString(f, "receiptNo"),
                        baseAmount = getDouble(f, "baseAmount", 0.0),
                        lateFeeAmount = getDouble(f, "lateFeeAmount", 0.0),
                        waivedFineAmount = getDouble(f, "waivedFineAmount", 0.0)
                    )
                )
            }

            // 5. Late Fee Rules
            val lateFeeRules = (root["lateFeeRules"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            if (lateFeeRules.isNotEmpty()) {
                val parsedRules = lateFeeRules.map { r ->
                    LateFeeRuleEntity(
                        schoolCode = targetCode,
                        dayFrom = getInt(r, "dayFrom", 1),
                        dayTo = getInt(r, "dayTo", 9999),
                        fineAmount = getDouble(r, "fineAmount", 0.0)
                    )
                }
                database.feeDao().replaceAllLateFeeRules(targetCode, parsedRules)
            }

            // 6. Expenses
            val expenses = (root["expenses"] as? List<*>)?.filterIsInstance>() ?: emptyList()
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

            // 7. Attendance
            val attendance = (root["attendance"] as? List<*>)?.filterIsInstance>() ?: emptyList()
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

            // 8. Exam Definitions
            val examDefs = (root["examDefinitions"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            examDefs.forEach { ex ->
                val rawId = getLong(ex, "id", 0L)
                val insertedId = database.examDao().insertExamDefinition(
                    ExamDefinitionEntity(
                        id = rawId,
                        schoolCode = targetCode,
                        examName = getString(ex, "examName"),
                        targetClass = getString(ex, "targetClass"),
                        examDate = getString(ex, "examDate"),
                        academicYear = getInt(ex, "academicYear", 2026)
                    )
                )
                val examId = if (rawId > 0L) rawId else insertedId
                val subMaps = (ex["subjects"] as? List<*>)?.filterIsInstance>() ?: emptyList()
                if (subMaps.isNotEmpty()) {
                    database.examDao().deleteComponentsForExam(examId)
                    database.examDao().deleteExamSubjects(examId)
                    val subEntities = subMaps.map { sm ->
                        ExamSubjectEntity(
                            examId = examId,
                            subjectName = getString(sm, "subjectName"),
                            fullMarks = getInt(sm, "fullMarks", 100),
                            hasWritten = getBoolean(sm, "hasWritten", false),
                            maxWritten = getInt(sm, "maxWritten", 0),
                            hasOral = getBoolean(sm, "hasOral", false),
                            maxOral = getInt(sm, "maxOral", 0),
                            hasPractical = getBoolean(sm, "hasPractical", false),
                            maxPractical = getInt(sm, "maxPractical", 0)
                        )
                    }
                    val subIds = database.examDao().insertExamSubjects(subEntities)
                    val compEntities = mutableListOf<ExamSubjectComponentEntity>()
                    subMaps.forEachIndexed { sIdx, sm ->
                        val sid = subIds.getOrNull(sIdx) ?: return@forEachIndexed
                        val compMaps = (sm["components"] as? List<*>)?.filterIsInstance>() ?: emptyList()
                        compMaps.forEachIndexed { cPos, cm ->
                            val cName = getString(cm, "componentName")
                            if (cName.isNotBlank()) {
                                compEntities.add(
                                    ExamSubjectComponentEntity(
                                        examSubjectId = sid,
                                        componentName = cName,
                                        maxMarks = getInt(cm, "maxMarks", 0),
                                        position = getInt(cm, "position", cPos)
                                    )
                                )
                            }
                        }
                    }
                    if (compEntities.isNotEmpty()) {
                        database.examDao().insertExamSubjectComponents(compEntities)
                    }
                }
            }

            // 9. Exam Results
            val examResults = (root["examResults"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            examResults.forEach { r ->
                val rawId = getLong(r, "id", 0L)
                val insertedId = database.examDao().insertExamResult(
                    ExamResultEntity(
                        id = rawId,
                        schoolCode = targetCode,
                        studentId = getLong(r, "studentId", 0L),
                        examName = getString(r, "examName"),
                        academicYear = getInt(r, "academicYear", 2026),
                        subjectName = getString(r, "subjectName"),
                        fullMarks = getInt(r, "fullMarks", 100),
                        writtenMarks = getInt(r, "writtenMarks", 0),
                        oralMarks = getInt(r, "oralMarks", 0),
                        practicalMarks = getInt(r, "practicalMarks", 0),
                        grade = getString(r, "grade"),
                        submittedByTeacher = getString(r, "submittedByTeacher", "Admin"),
                        approvalStatus = getString(r, "approvalStatus", "APPROVED")
                    )
                )
                val resId = if (rawId > 0L) rawId else insertedId
                val compMaps = (r["components"] as? List<*>)?.filterIsInstance>() ?: emptyList()
                database.examDao().deleteExamResultComponents(resId)
                val compEntities = compMaps.mapIndexedNotNull { cPos, cm ->
                    val cName = getString(cm, "componentName")
                    if (cName.isBlank()) return@mapIndexedNotNull null
                    ExamResultComponentEntity(
                        examResultId = resId,
                        componentName = cName,
                        maxMarks = getInt(cm, "maxMarks", 0),
                        obtainedMarks = getInt(cm, "obtainedMarks", 0),
                        position = getInt(cm, "position", cPos)
                    )
                }
                if (compEntities.isNotEmpty()) {
                    database.examDao().insertExamResultComponents(compEntities)
                }
            }

            // 10. Timetables
            val timetables = (root["timetables"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            timetables.forEach { t ->
                database.timetableDao().insertTimetable(
                    TimetableEntity(
                        id = getLong(t, "id", 0L),
                        schoolCode = targetCode,
                        gradeClass = getString(t, "gradeClass"),
                        dayOfWeek = getString(t, "dayOfWeek", "Monday"),
                        periodNo = getInt(t, "periodNo", 1),
                        timeSlot = getString(t, "timeSlot"),
                        subject = getString(t, "subject"),
                        teacherName = getString(t, "teacherName")
                    )
                )
            }

            // 11. Enquiries
            val enquiries = (root["enquiries"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            enquiries.forEach { e ->
                database.enquiryDao().insertEnquiry(
                    EnquiryEntity(
                        id = getLong(e, "id", 0L),
                        schoolCode = targetCode,
                        studentName = getString(e, "studentName"),
                        parentName = getString(e, "parentName"),
                        phone = getString(e, "phone"),
                        gradeClass = getString(e, "gradeClass"),
                        date = getString(e, "date"),
                        status = getString(e, "status", "NEW"),
                        notes = getString(e, "notes")
                    )
                )
            }

            // 12. Announcements
            val announcements = (root["announcements"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            announcements.forEach { a ->
                database.announcementDao().insertAnnouncement(
                    AnnouncementEntity(
                        id = getLong(a, "id", 0L),
                        schoolCode = targetCode,
                        title = getString(a, "title"),
                        message = getString(a, "message"),
                        targetAudience = getString(a, "targetAudience", "ALL"),
                        priority = getString(a, "priority", "NORMAL"),
                        date = getString(a, "date")
                    )
                )
            }

            // 13. Leave Requests
            val leaves = (root["leaveRequests"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            leaves.forEach { l ->
                database.leaveDao().insertLeave(
                    LeaveRequestEntity(
                        id = getLong(l, "id", 0L),
                        schoolCode = targetCode,
                        applicantName = getString(l, "applicantName"),
                        applicantType = getString(l, "applicantType", "STUDENT"),
                        startDate = getString(l, "startDate"),
                        endDate = getString(l, "endDate"),
                        reason = getString(l, "reason"),
                        status = getString(l, "status", "PENDING")
                    )
                )
            }

            // 14. Staff Logs
            val staffLogs = (root["staffLogs"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            staffLogs.forEach { sl ->
                database.staffLogDao().insertStaffLog(
                    StaffLogEntity(
                        id = getLong(sl, "id", 0L),
                        schoolCode = targetCode,
                        staffId = getLong(sl, "staffId", 0L),
                        staffName = getString(sl, "staffName"),
                        date = getString(sl, "date"),
                        checkIn = getString(sl, "checkIn"),
                        checkOut = getString(sl, "checkOut"),
                        activityNote = getString(sl, "activityNote"),
                        status = getString(sl, "status", "ON_TIME")
                    )
                )
            }

            // 15. Online Classes
            val onlineClasses = (root["onlineClasses"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            onlineClasses.forEach { oc ->
                database.onlineClassDao().insertOnlineClass(
                    OnlineClassEntity(
                        id = getLong(oc, "id", 0L),
                        schoolCode = targetCode,
                        gradeClass = getString(oc, "gradeClass"),
                        subject = getString(oc, "subject"),
                        title = getString(oc, "title"),
                        meetingUrl = getString(oc, "meetingUrl"),
                        classDate = getString(oc, "classDate"),
                        classTime = getString(oc, "classTime")
                    )
                )
            }

            // 16. Question Bank / Study Materials
            val questionBank = (root["questionBank"] as? List<*>)?.filterIsInstance>() ?: emptyList()
            questionBank.forEach { qb ->
                database.questionBankDao().insertQuestion(
                    QuestionBankEntity(
                        id = getLong(qb, "id", 0L),
                        schoolCode = targetCode,
                        gradeClass = getString(qb, "gradeClass"),
                        subject = getString(qb, "subject"),
                        chapterTopic = getString(qb, "chapterTopic"),
                        questionText = getString(qb, "questionText"),
                        answerKey = getString(qb, "answerKey"),
                        questionType = getString(qb, "questionType", "SHORT"),
                        attachmentUrl = getString(qb, "attachmentUrl"),
                        attachmentType = getString(qb, "attachmentType", "NONE"),
                        attachmentName = getString(qb, "attachmentName"),
                        assignedBy = getString(qb, "assignedBy"),
                        createdAt = getLong(qb, "createdAt", 0L)
                    )
                )
            }

            Result.success("Restored successfully: ${students.size} Students, ${staff.size} Staff, ${batches.size} Classes, ${fees.size} Fee Records, ${examDefs.size} Exams, ${examResults.size} Marks, ${expenses.size} Expenses, ${timetables.size} Timetables, ${enquiries.size} Enquiries, and ${announcements.size} Notices.")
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
