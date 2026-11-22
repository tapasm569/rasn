package com.school.asn.core.firebase

import com.school.asn.core.utils.getCurrentEpochMillis

import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.*
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.database.DataSnapshot
import dev.gitlive.firebase.database.database
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FirestoreSyncService(private val database: AppDatabase) {

    companion object {
        private const val RTDB_URL = "https://asnapp-704d3-default-rtdb.asia-southeast1.firebasedatabase.app"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val syncJobsMutex = Mutex()
        private val syncJobs = mutableMapOf<String, Job>()

        fun stopAllSync() {
            scope.launch {
                syncJobsMutex.withLock {
                    syncJobs.values.forEach { it.cancel() }
                    syncJobs.clear()
                }
            }
        }
        private val tombstoneMutex = Mutex()
        private val tombstoneCache = mutableMapOf<String, MutableMap<String, MutableSet<Long>>>()
    }
    private val rtdb get() = Firebase.database(RTDB_URL)

    private suspend fun resolveSchoolCode(code: String): String {
        if (code.isNotBlank()) return code
        return try {
            database.sessionDao().getActiveSession()?.schoolCode ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    
    suspend fun pruneExpiredAssignments(schoolCode: String) {
        val sCode = resolveSchoolCode(schoolCode)
        if (sCode.isBlank()) return
        val cutoff = getCurrentEpochMillis() - (48L * 60 * 60 * 1000)

        try {
            // 1. Prune expired Homework
            val hwList = database.homeworkDao().getHomeworkBySchool(sCode).first()
            for (hw in hwList) {
                if (hw.createdAt > 0L && hw.createdAt < cutoff) {
                    database.homeworkDao().deleteHomework(hw)
                    deleteModuleRecord(sCode, "homework", hw.id)
                }
            }

            // 2. Prune expired Classwork
            val cwList = database.classworkDao().getClassworkBySchool(sCode).first()
            for (cw in cwList) {
                if (cw.createdAt > 0L && cw.createdAt < cutoff) {
                    database.classworkDao().deleteClasswork(cw)
                    deleteModuleRecord(sCode, "classwork", cw.id)
                }
            }
            // 3. Study materials (question_bank) are kept permanent and not auto-pruned.
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun pushAllLocalDataToCloud(schoolCode: String) {
        val sCode = resolveSchoolCode(schoolCode)
        if (sCode.isBlank()) return

        try {
            // Push local changes first (respecting cloud tombstones) so unsynced local edits are not overwritten
            pruneExpiredAssignments(sCode)

            val delBatches = fetchTombstonedIds(sCode, "batches")
            purgeLocalTombstonedRecords(sCode, "batches", delBatches)
            database.batchDao().getBatchesBySchool(sCode).first().filter { it.id !in delBatches }.forEach { pushBatch(sCode, it) }

            val delStudents = fetchTombstonedIds(sCode, "students")
            purgeLocalTombstonedRecords(sCode, "students", delStudents)
            database.studentDao().getStudentsBySchool(sCode).first().filter { it.id !in delStudents }.forEach { pushStudentRecord(sCode, it) }

            val delStaff = fetchTombstonedIds(sCode, "staff")
            purgeLocalTombstonedRecords(sCode, "staff", delStaff)
            database.staffDao().getStaffBySchool(sCode).first().filter { it.id !in delStaff }.forEach { pushStaff(sCode, it) }

            val delFees = fetchTombstonedIds(sCode, "fees") + fetchTombstonedIds(sCode, "fee_records")
            purgeLocalTombstonedRecords(sCode, "fees", delFees)
            database.feeDao().getFeeRecordsBySchool(sCode).first().filter { it.id !in delFees }.forEach { pushFeeRecord(sCode, it) }

            val delExpenses = fetchTombstonedIds(sCode, "expenses")
            purgeLocalTombstonedRecords(sCode, "expenses", delExpenses)
            database.expenseDao().getExpensesBySchool(sCode).first().filter { it.id !in delExpenses }.forEach { pushExpense(sCode, it) }

            database.attendanceDao().getAttendanceBySchool(sCode).first().forEach { pushAttendance(sCode, it) }

            val delExams = fetchTombstonedIds(sCode, "exams")
            purgeLocalTombstonedRecords(sCode, "exams", delExams)
            database.examDao().getExamsList(sCode).filter { it.id !in delExams }.forEach { pushExam(sCode, it) }

            val delHomework = fetchTombstonedIds(sCode, "homework")
            purgeLocalTombstonedRecords(sCode, "homework", delHomework)
            database.homeworkDao().getHomeworkBySchool(sCode).first().filter { it.id !in delHomework }.forEach { pushHomework(sCode, it) }

            val delClasswork = fetchTombstonedIds(sCode, "classwork")
            purgeLocalTombstonedRecords(sCode, "classwork", delClasswork)
            database.classworkDao().getClassworkBySchool(sCode).first().filter { it.id !in delClasswork }.forEach { pushClasswork(sCode, it) }

            val delEnquiries = fetchTombstonedIds(sCode, "enquiries")
            purgeLocalTombstonedRecords(sCode, "enquiries", delEnquiries)
            database.enquiryDao().getEnquiriesBySchool(sCode).first().filter { it.id !in delEnquiries }.forEach { pushEnquiry(sCode, it) }

            val delStaffLogs = fetchTombstonedIds(sCode, "staff_logs")
            purgeLocalTombstonedRecords(sCode, "staff_logs", delStaffLogs)
            database.staffLogDao().getStaffLogsBySchool(sCode).first().filter { it.id !in delStaffLogs }.forEach { pushStaffLog(sCode, it) }

            val delAnnouncements = fetchTombstonedIds(sCode, "announcements")
            purgeLocalTombstonedRecords(sCode, "announcements", delAnnouncements)
            database.announcementDao().getAnnouncementsBySchool(sCode).first().filter { it.id !in delAnnouncements }.forEach { pushAnnouncement(sCode, it) }

            val delLeaves = fetchTombstonedIds(sCode, "leave_requests")
            purgeLocalTombstonedRecords(sCode, "leave_requests", delLeaves)
            database.leaveDao().getLeavesBySchool(sCode).first().filter { it.id !in delLeaves }.forEach { pushLeaveRequest(sCode, it) }

            val delTimetables = fetchTombstonedIds(sCode, "timetables")
            purgeLocalTombstonedRecords(sCode, "timetables", delTimetables)
            database.timetableDao().getTimetableBySchool(sCode).first().filter { it.id !in delTimetables }.forEach { pushTimetable(sCode, it) }

            val delOnline = fetchTombstonedIds(sCode, "online_classes")
            purgeLocalTombstonedRecords(sCode, "online_classes", delOnline)
            database.onlineClassDao().getOnlineClassesBySchool(sCode).first().filter { it.id !in delOnline }.forEach { pushOnlineClass(sCode, it) }

            val delQuestions = fetchTombstonedIds(sCode, "question_bank")
            purgeLocalTombstonedRecords(sCode, "question_bank", delQuestions)
            database.questionBankDao().getQuestionsBySchool(sCode).first().filter { it.id !in delQuestions }.forEach { pushQuestion(sCode, it) }

            val delExamDefs = fetchTombstonedIds(sCode, "exam_definitions")
            purgeLocalTombstonedRecords(sCode, "exam_definitions", delExamDefs)
            database.examDao().getExamDefinitionsList(sCode).filter { it.id !in delExamDefs }.forEach { pushExamDefinition(sCode, it.id) }

            val delExamResults = fetchTombstonedIds(sCode, "exam_results")
            purgeLocalTombstonedRecords(sCode, "exam_results", delExamResults)
            database.examDao().getAllExamResultsList(sCode).filter { it.id !in delExamResults }.forEach { pushExamResult(sCode, it.id) }
            val localRules = database.feeDao().getLateFeeRulesList(sCode)
            if (localRules.isNotEmpty()) pushLateFeeRules(sCode, localRules)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun restoreAllFromCloud(schoolCode: String) {
        val sCode = resolveSchoolCode(schoolCode)
        if (sCode.isBlank()) return
        try {
            val snapshot = rtdb.reference("schools").child(sCode).valueEvents.first()
            if (!snapshot.exists) return

            val delRootSnap = snapshot.child("deleted_records")
            if (delRootSnap.exists) {
                for (colSnap in delRootSnap.children) {
                    val colName = colSnap.key ?: continue
                    val ids = colSnap.children.mapNotNull { item ->
                        val flag = (item.value as? Boolean) ?: (item.value?.toString()?.toBooleanStrictOrNull() ?: false)
                        if (flag) item.key?.toLongOrNull() else null
                    }.toSet()
                    setCachedTombstones(sCode, colName, ids)
                    if (ids.isNotEmpty()) {
                        purgeLocalTombstonedRecords(sCode, colName, ids)
                    }
                }
            }

            val infoMap = snapshot.child("info").value as? Map<*, *>
            val profileMap = snapshot.child("profile").value as? Map<*, *>
            if (infoMap != null || profileMap != null) {
                val sc = infoMap?.get("schoolCode")?.toString() ?: profileMap?.get("schoolCode")?.toString() ?: sCode
                val sName = infoMap?.get("schoolName")?.toString() ?: profileMap?.get("schoolName")?.toString() ?: "Adarsha Sishu Niketan"
                val pass = infoMap?.get("password")?.toString().orEmpty()
                val ph = infoMap?.get("phone")?.toString() ?: ""
                val em = infoMap?.get("email")?.toString() ?: ""
                val addr = infoMap?.get("address")?.toString() ?: ""
                val p64 = infoMap?.get("photoBase64")?.toString() ?: ""
                val mSubj = infoMap?.get("masterSubjects")?.toString()?.takeIf { it.isNotBlank() }
                    ?: profileMap?.get("masterSubjects")?.toString().orEmpty()

                database.schoolDao().registerSchool(
                    SchoolEntity(
                        schoolCode = sc,
                        schoolName = sName,
                        password = pass,
                        phone = ph,
                        email = em,
                        address = addr,
                        masterSubjects = mSubj,
                        photoBase64 = p64
                    )
                )
            }

            val allCollections = listOf(
                "batches", "students", "staff", "fees", "fee_records", "expenses", "attendance",
                "exams", "exam_definitions", "exam_results", "late_fee_rules",
                "homework", "classwork", "enquiries", "staff_logs",
                "announcements", "leave_requests", "timetables", "online_classes", "question_bank"
            )
            for (col in allCollections) {
                syncCollectionFromSnapshot(sCode, col, snapshot.child(col))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    suspend fun restoreSchoolFromCloud(schoolCode: String): SchoolEntity? {
        val sCode = resolveSchoolCode(schoolCode)
        if (sCode.isBlank()) return null
        return try {
            val snapshot = rtdb.reference("schools").child(sCode).child("info").valueEvents.first()
            if (!snapshot.exists) return null
            val map = snapshot.value as? Map<*, *> ?: return null
            val sc = map["schoolCode"]?.toString() ?: sCode
            val sName = map["schoolName"]?.toString() ?: ""
            val pass = map["password"]?.toString() ?: ""
            val ph = map["phone"]?.toString() ?: ""
            val em = map["email"]?.toString() ?: ""
            val addr = map["address"]?.toString() ?: ""
            val p64 = map["photoBase64"]?.toString() ?: ""

            val school = SchoolEntity(
                schoolCode = sc,
                schoolName = sName,
                password = pass,
                phone = ph,
                email = em,
                address = addr,
                photoBase64 = p64
            )
            database.schoolDao().registerSchool(school)
            school
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun saveSchoolToCloud(school: SchoolEntity) {
        scope.launch {
            val sCode = resolveSchoolCode(school.schoolCode)
            if (sCode.isBlank()) return@launch
            try {
                rtdb.reference("schools").child(sCode).child("info").setValue(
                    mapOf(
                        "schoolCode" to sCode,
                        "schoolName" to school.schoolName,
                        "password" to school.password,
                        "phone" to school.phone,
                        "email" to school.email,
                        "address" to school.address,
                        "masterSubjects" to school.masterSubjects,
                        "photoBase64" to school.photoBase64
                    )
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun pushSchoolProfile(schoolCode: String, schoolName: String, masterSubjects: String) {
        scope.launch {
            val sCode = resolveSchoolCode(schoolCode)
            if (sCode.isBlank()) return@launch
            try {
                val payload = mapOf(
                    "schoolCode" to sCode,
                    "schoolName" to schoolName,
                    "masterSubjects" to masterSubjects
                )
                rtdb.reference("schools").child(sCode).child("profile").updateChildren(payload)
                rtdb.reference("schools").child(sCode).child("info").updateChildren(payload)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun pushActiveSession(schoolCode: String, session: String) {
        val sCode = resolveSchoolCode(schoolCode)
        if (sCode.isBlank() || session.isBlank()) return
        try {
            rtdb.reference("schools").child(sCode).child("profile").child("activeSession").setValue(session)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getActiveSession(schoolCode: String): String? {
        val sCode = resolveSchoolCode(schoolCode)
        if (sCode.isBlank()) return null
        return try {
            val snapshot = rtdb.reference("schools").child(sCode).child("profile").child("activeSession").valueEvents.first()
            if (!snapshot.exists) return null
            snapshot.value?.toString()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun deleteBatchRecord(schoolCode: String, batch: BatchEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { batch.schoolCode })
        database.batchDao().deleteBatch(batch)
        if (targetSchool.isNotBlank() && batch.id > 0L) {
            recordDeletionTombstone(targetSchool, "batches", batch.id)
            try {
                rtdb.reference("schools").child(targetSchool).child("batches").child(batch.id.toString()).removeValue()
            } catch (_: Exception) {}
        }
    }

    suspend fun deleteStudentRecord(schoolCode: String, student: StudentEntity): Boolean {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { student.schoolCode })
        database.studentDao().deleteStudent(student)
        if (targetSchool.isNotBlank() && student.id > 0L) {
            recordDeletionTombstone(targetSchool, "students", student.id)
            try {
                rtdb.reference("schools").child(targetSchool).child("students").child(student.id.toString()).removeValue()
            } catch (_: Exception) {}
        }
        return true
    }

    suspend fun deleteStaffRecord(schoolCode: String, staff: StaffEntity): Boolean {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { staff.schoolCode })
        database.staffDao().deleteStaff(staff)
        if (targetSchool.isNotBlank() && staff.id > 0L) {
            recordDeletionTombstone(targetSchool, "staff", staff.id)
            try {
                rtdb.reference("schools").child(targetSchool).child("staff").child(staff.id.toString()).removeValue()
            } catch (_: Exception) {}
        }
        return true
    }

    
    suspend fun deleteFeeRecord(schoolCode: String, fee: FeeRecordEntity) {
        val sCode = resolveSchoolCode(schoolCode.ifBlank { fee.schoolCode })
        database.feeDao().deleteFeeRecord(fee)
        if (sCode.isNotBlank() && fee.id > 0L) {
            recordDeletionTombstone(sCode, "fees", fee.id)
            recordDeletionTombstone(sCode, "fee_records", fee.id)
            try {
                rtdb.reference("schools").child(sCode).child("fees").child(fee.id.toString()).removeValue()
                rtdb.reference("schools").child(sCode).child("fee_records").child(fee.id.toString()).removeValue()
            } catch (_: Exception) {}
        }
    }


    private suspend fun addCachedTombstone(schoolCode: String, collection: String, id: Long) {
        tombstoneMutex.withLock {
            tombstoneCache.getOrPut(schoolCode) { mutableMapOf() }
                .getOrPut(collection) { mutableSetOf() }
                .add(id)
        }
    }

    private suspend fun removeCachedTombstone(schoolCode: String, collection: String, id: Long) {
        tombstoneMutex.withLock {
            tombstoneCache[schoolCode]?.get(collection)?.remove(id)
        }
    }

    private suspend fun setCachedTombstones(schoolCode: String, collection: String, ids: Set<Long>) {
        tombstoneMutex.withLock {
            tombstoneCache.getOrPut(schoolCode) { mutableMapOf() }[collection] = ids.toMutableSet()
        }
    }

    private suspend fun getCachedTombstones(schoolCode: String, collection: String): Set<Long> {
        return tombstoneMutex.withLock {
            val schoolMap = tombstoneCache[schoolCode] ?: return@withLock emptySet()
            if (collection == "fees" || collection == "fee_records") {
                val merged = mutableSetOf<Long>()
                schoolMap["fees"]?.let { merged.addAll(it) }
                schoolMap["fee_records"]?.let { merged.addAll(it) }
                merged
            } else {
                schoolMap[collection]?.toSet() ?: emptySet()
            }
        }
    }

    private suspend fun recordDeletionTombstone(schoolCode: String, collection: String, id: Long) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank() || id <= 0L) return
        addCachedTombstone(targetSchool, collection, id)
        try {
            rtdb.reference("schools").child(targetSchool).child("deleted_records")
                .child(collection).child(id.toString()).setValue(true)
        } catch (_: Exception) {}
    }

    private suspend fun clearDeletionTombstone(schoolCode: String, collection: String, id: Long) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank() || id <= 0L) return
        removeCachedTombstone(targetSchool, collection, id)
        try {
            rtdb.reference("schools").child(targetSchool).child("deleted_records")
                .child(collection).child(id.toString()).removeValue()
        } catch (_: Exception) {}
    }

    private suspend fun fetchTombstonedIds(schoolCode: String, collection: String): Set<Long> {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank()) return emptySet()
        return try {
            val snap = rtdb.reference("schools").child(targetSchool).child("deleted_records")
                .child(collection).valueEvents.first()
            val ids = if (!snap.exists) {
                emptySet()
            } else {
                snap.children.mapNotNull { child ->
                    val isDeleted = (child.value as? Boolean) ?: (child.value?.toString()?.toBooleanStrictOrNull() ?: false)
                    if (isDeleted) child.key?.toLongOrNull() else null
                }.toSet()
            }
            setCachedTombstones(targetSchool, collection, ids)
            ids
        } catch (_: Exception) {
            getCachedTombstones(targetSchool, collection)
        }
    }

    private suspend fun purgeLocalTombstonedRecords(schoolCode: String, collection: String, tombstonedIds: Set<Long>) {
        if (tombstonedIds.isEmpty()) return
        try {
            when (collection) {
                "batches" -> {
                    database.batchDao().getBatchesBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.batchDao().deleteBatch(it) }
                }
                "students" -> {
                    database.studentDao().getStudentsBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.studentDao().deleteStudent(it) }
                }
                "staff" -> {
                    database.staffDao().getStaffBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.staffDao().deleteStaff(it) }
                }
                "fees", "fee_records" -> {
                    database.feeDao().getFeeRecordsBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.feeDao().deleteFeeRecord(it) }
                }
                "expenses" -> {
                    database.expenseDao().getExpensesBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.expenseDao().deleteExpense(it) }
                }
                "exams" -> {
                    database.examDao().getExamsList(schoolCode)
                        .filter { it.id in tombstonedIds }
                        .forEach { database.examDao().deleteExam(it) }
                }
                "exam_results" -> {
                    database.examDao().getAllExamResultsList(schoolCode)
                        .filter { it.id in tombstonedIds }
                        .forEach { res ->
                            database.examDao().deleteExamResultComponents(res.id)
                            database.examDao().deleteExamResultById(res.id)
                        }
                }
                "exam_definitions" -> {
                    database.examDao().getExamDefinitionsList(schoolCode)
                        .filter { it.id in tombstonedIds }
                        .forEach { ex ->
                            database.examDao().deleteComponentsForExam(ex.id)
                            database.examDao().deleteExamSubjects(ex.id)
                            database.examDao().deleteExamDefinition(ex)
                        }
                }
                "homework" -> {
                    database.homeworkDao().getHomeworkBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.homeworkDao().deleteHomework(it) }
                }
                "classwork" -> {
                    database.classworkDao().getClassworkBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.classworkDao().deleteClasswork(it) }
                }
                "enquiries" -> {
                    database.enquiryDao().getEnquiriesBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.enquiryDao().deleteEnquiry(it) }
                }
                "staff_logs" -> {
                    database.staffLogDao().getStaffLogsBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.staffLogDao().deleteStaffLog(it) }
                }
                "announcements" -> {
                    database.announcementDao().getAnnouncementsBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.announcementDao().deleteAnnouncement(it) }
                }
                "leave_requests" -> {
                    database.leaveDao().getLeavesBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.leaveDao().deleteLeave(it) }
                }
                "timetables" -> {
                    database.timetableDao().getTimetableBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.timetableDao().deleteTimetable(it) }
                }
                "online_classes" -> {
                    database.onlineClassDao().getOnlineClassesBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.onlineClassDao().deleteOnlineClass(it) }
                }
                "question_bank" -> {
                    database.questionBankDao().getQuestionsBySchool(schoolCode).first()
                        .filter { it.id in tombstonedIds }
                        .forEach { database.questionBankDao().deleteQuestion(it) }
                }
            }
        } catch (_: Exception) {}
    }

    suspend fun deleteExpenseRecord(schoolCode: String, expense: ExpenseEntity) {
        val sCode = resolveSchoolCode(schoolCode.ifBlank { expense.schoolCode })
        database.expenseDao().deleteExpense(expense)
        if (sCode.isNotBlank() && expense.id > 0L) {
            recordDeletionTombstone(sCode, "expenses", expense.id)
            try {
                rtdb.reference("schools").child(sCode).child("expenses").child(expense.id.toString()).removeValue()
            } catch (_: Exception) {}
        }
    }

    suspend fun deleteModuleRecord(schoolCode: String, collection: String, id: Long) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank() || id <= 0L) return
        recordDeletionTombstone(targetSchool, collection, id)
        try {
            rtdb.reference("schools").child(targetSchool).child(collection).child(id.toString()).removeValue()
        } catch (_: Exception) {}
    }

    fun pushBatch(schoolCode: String, batch: BatchEntity) {
        scope.launch {
            try {
                val targetSchool = resolveSchoolCode(schoolCode.ifBlank { batch.schoolCode })
                if (targetSchool.isBlank() || batch.id <= 0L || batch.batchName.isBlank()) return@launch

                rtdb.reference("schools")
                    .child(targetSchool)
                    .child("batches")
                    .child(batch.id.toString())
                    .setValue(
                        mapOf(
                            "id" to batch.id.toString(),
                            "schoolCode" to targetSchool,
                            "batchName" to batch.batchName,
                            "subjects" to batch.subjects,
                            "sections" to batch.sections,
                            "feeTemplateRaw" to batch.feeTemplateRaw,
                            "defaultMonthlyTuition" to batch.defaultMonthlyTuition.toString(),
                            "collectTuitionAtAdmission" to batch.collectTuitionAtAdmission.toString()
                        )
                    )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun pushStudent(schoolCode: String, student: StudentEntity) {
        scope.launch {
            try {
                pushStudentRecord(schoolCode, student)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun pushStudentRecord(schoolCode: String, student: StudentEntity) {
        scope.launch {
            try {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { student.schoolCode })
        if (targetSchool.isBlank() || student.id <= 0L) return@launch

        rtdb.reference("schools")
            .child(targetSchool)
            .child("students")
            .child(student.id.toString())
            .setValue(
                mapOf(
                    "id" to student.id.toString(),
                    "schoolCode" to targetSchool,
                    "rollNo" to student.rollNo,
                    "name" to student.name,
                    "gradeClass" to student.gradeClass,
                    "section" to student.section,
                    "guardianName" to student.guardianName,
                    "fatherName" to student.fatherName,
                    "motherName" to student.motherName,
                    "phone" to student.phone,
                    "whatsapp" to student.whatsapp,
                    "address" to student.address,
                    "dob" to student.dob,
                    "gender" to student.gender,
                    "caste" to student.caste,
                    "admissionDate" to student.admissionDate,
                    "monthlyFee" to student.monthlyFee.toString(),
                    "admissionFee" to student.admissionFee.toString(),
                    "aadharNumber" to student.aadharNumber,
                    "photoBase64" to student.photoBase64
                )
            )
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    fun pushStaff(schoolCode: String, staff: StaffEntity) {
        scope.launch {
            try {
                val targetSchool = resolveSchoolCode(schoolCode.ifBlank { staff.schoolCode })
                if (targetSchool.isBlank() || staff.id <= 0L) return@launch
                rtdb.reference("schools")
                    .child(targetSchool)
                    .child("staff")
                    .child(staff.id.toString())
                    .setValue(
                        mapOf(
                            "id" to staff.id.toString(),
                            "schoolCode" to targetSchool,
                            "name" to staff.name,
                            "role" to staff.role,
                            "phone" to staff.phone,
                            "whatsapp" to staff.whatsapp,
                            "salary" to staff.salary.toString(),
                            "salaryType" to staff.salaryType,
                            "password" to staff.password,
                            "qualification" to staff.qualification,
                            "joinDate" to staff.joinDate,
                            "gender" to staff.gender,
                            "address" to staff.address,
                            "photoBase64" to staff.photoBase64
                        )
                    )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun pushFeeRecord(schoolCode: String, fee: FeeRecordEntity) {
        scope.launch {
            try {
                val targetSchool = resolveSchoolCode(schoolCode.ifBlank { fee.schoolCode })
                if (targetSchool.isBlank() || fee.id <= 0L) return@launch

        val payload = mapOf(
            "id" to fee.id.toString(),
            "schoolCode" to targetSchool,
            "studentId" to fee.studentId.toString(),
            "studentName" to fee.studentName,
            "gradeClass" to fee.gradeClass,
            "amountPaid" to fee.amountPaid.toString(),
            "paymentDate" to fee.paymentDate,
            "feeMonth" to fee.feeMonth,
            "paymentMode" to fee.paymentMode,
            "remarks" to fee.remarks,
            "receiptNo" to fee.receiptNo,
            "baseAmount" to fee.baseAmount.toString(),
            "lateFeeAmount" to fee.lateFeeAmount.toString(),
            "waivedFineAmount" to fee.waivedFineAmount.toString()
        )
                clearDeletionTombstone(targetSchool, "fees", fee.id)
                clearDeletionTombstone(targetSchool, "fee_records", fee.id)
                rtdb.reference("schools").child(targetSchool).child("fees").child(fee.id.toString()).setValue(payload)
                rtdb.reference("schools").child(targetSchool).child("fee_records").child(fee.id.toString()).setValue(payload)
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    suspend fun pushExpense(schoolCode: String, exp: ExpenseEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { exp.schoolCode })
        if (targetSchool.isBlank() || exp.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("expenses").child(exp.id.toString()).setValue(
            mapOf(
                "id" to exp.id.toString(), "schoolCode" to targetSchool, "title" to exp.title,
                "category" to exp.category, "amount" to exp.amount.toString(),
                "date" to exp.date, "notes" to exp.notes
            )
        )
    }

    suspend fun pushAttendance(schoolCode: String, att: AttendanceEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { att.schoolCode })
        if (targetSchool.isBlank() || att.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("attendance").child(att.id.toString()).setValue(
            mapOf(
                "id" to att.id.toString(), "schoolCode" to targetSchool,
                "studentId" to att.studentId.toString(), "studentName" to att.studentName,
                "gradeClass" to att.gradeClass, "staffId" to att.staffId.toString(),
                "userType" to att.userType, "date" to att.date, "status" to att.status
            )
        )
    }

    suspend fun pushExam(schoolCode: String, exam: ExamEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { exam.schoolCode })
        if (targetSchool.isBlank() || exam.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("exams").child(exam.id.toString()).setValue(
            mapOf(
                "id" to exam.id.toString(), "schoolCode" to targetSchool, "title" to exam.title,
                "gradeClass" to exam.gradeClass, "subject" to exam.subject,
                "examDate" to exam.examDate, "maxMarks" to exam.maxMarks.toString()
            )
        )
    }

    suspend fun pushHomework(schoolCode: String, hw: HomeworkEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { hw.schoolCode })
        if (targetSchool.isBlank() || hw.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("homework").child(hw.id.toString()).setValue(
            mapOf(
                "id" to hw.id.toString(), "schoolCode" to targetSchool, "title" to hw.title,
                "description" to hw.description, "gradeClass" to hw.gradeClass,
                "subject" to hw.subject, "assignedDate" to hw.assignedDate, "dueDate" to hw.dueDate, "attachmentUrl" to hw.attachmentUrl, "attachmentType" to hw.attachmentType, "attachmentName" to hw.attachmentName, "assignedBy" to hw.assignedBy, "createdAt" to hw.createdAt.toString()
            )
        )
    }

    suspend fun pushClasswork(schoolCode: String, cw: ClassworkEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { cw.schoolCode })
        if (targetSchool.isBlank() || cw.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("classwork").child(cw.id.toString()).setValue(
            mapOf(
                "id" to cw.id.toString(), "schoolCode" to targetSchool, "topicTitle" to cw.topicTitle,
                "summary" to cw.summary, "gradeClass" to cw.gradeClass,
                "subject" to cw.subject, "date" to cw.date, "attachmentUrl" to cw.attachmentUrl, "attachmentType" to cw.attachmentType, "attachmentName" to cw.attachmentName, "assignedBy" to cw.assignedBy, "createdAt" to cw.createdAt.toString()
            )
        )
    }

    suspend fun pushEnquiry(schoolCode: String, enq: EnquiryEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { enq.schoolCode })
        if (targetSchool.isBlank() || enq.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("enquiries").child(enq.id.toString()).setValue(
            mapOf(
                "id" to enq.id.toString(), "schoolCode" to targetSchool, "studentName" to enq.studentName,
                "parentName" to enq.parentName, "phone" to enq.phone, "gradeClass" to enq.gradeClass,
                "date" to enq.date, "status" to enq.status, "notes" to enq.notes
            )
        )
    }

    suspend fun pushStaffLog(schoolCode: String, log: StaffLogEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { log.schoolCode })
        if (targetSchool.isBlank() || log.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("staff_logs").child(log.id.toString()).setValue(
            mapOf(
                "id" to log.id.toString(), "schoolCode" to targetSchool, "staffName" to log.staffName,
                "staffId" to log.staffId.toString(), "date" to log.date, "checkIn" to log.checkIn,
                "checkOut" to log.checkOut, "activityNote" to log.activityNote, "status" to log.status
            )
        )
    }

    suspend fun pushAnnouncement(schoolCode: String, ann: AnnouncementEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { ann.schoolCode })
        if (targetSchool.isBlank() || ann.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("announcements").child(ann.id.toString()).setValue(
            mapOf(
                "id" to ann.id.toString(), "schoolCode" to targetSchool, "title" to ann.title,
                "message" to ann.message, "targetAudience" to ann.targetAudience,
                "date" to ann.date, "priority" to ann.priority
            )
        )
    }

    suspend fun pushLeaveRequest(schoolCode: String, lr: LeaveRequestEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { lr.schoolCode })
        if (targetSchool.isBlank() || lr.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("leave_requests").child(lr.id.toString()).setValue(
            mapOf(
                "id" to lr.id.toString(), "schoolCode" to targetSchool, "applicantName" to lr.applicantName,
                "applicantType" to lr.applicantType, "startDate" to lr.startDate,
                "endDate" to lr.endDate, "reason" to lr.reason, "status" to lr.status
            )
        )
    }

    suspend fun pushTimetable(schoolCode: String, tt: TimetableEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { tt.schoolCode })
        if (targetSchool.isBlank() || tt.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("timetables").child(tt.id.toString()).setValue(
            mapOf(
                "id" to tt.id.toString(), "schoolCode" to targetSchool, "gradeClass" to tt.gradeClass,
                "dayOfWeek" to tt.dayOfWeek, "periodNo" to tt.periodNo.toString(),
                "timeSlot" to tt.timeSlot, "subject" to tt.subject, "teacherName" to tt.teacherName
            )
        )
    }

    suspend fun pushOnlineClass(schoolCode: String, oc: OnlineClassEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { oc.schoolCode })
        if (targetSchool.isBlank() || oc.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("online_classes").child(oc.id.toString()).setValue(
            mapOf(
                "id" to oc.id.toString(), "schoolCode" to targetSchool, "title" to oc.title,
                "gradeClass" to oc.gradeClass, "subject" to oc.subject,
                "meetingUrl" to oc.meetingUrl, "classDate" to oc.classDate, "classTime" to oc.classTime
            )
        )
    }

    suspend fun pushQuestion(schoolCode: String, qb: QuestionBankEntity) {
        val targetSchool = resolveSchoolCode(schoolCode.ifBlank { qb.schoolCode })
        if (targetSchool.isBlank() || qb.id <= 0L) return
        rtdb.reference("schools").child(targetSchool).child("question_bank").child(qb.id.toString()).setValue(
            mapOf(
                "id" to qb.id.toString(), "schoolCode" to targetSchool, "gradeClass" to qb.gradeClass,
                "subject" to qb.subject, "chapterTopic" to qb.chapterTopic,
                "questionText" to qb.questionText, "answerKey" to qb.answerKey, "questionType" to qb.questionType, "attachmentUrl" to qb.attachmentUrl, "attachmentType" to qb.attachmentType, "attachmentName" to qb.attachmentName, "assignedBy" to qb.assignedBy, "createdAt" to qb.createdAt.toString()
            )
        )
    }


    suspend fun pushExamDefinition(schoolCode: String, examId: Long) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank() || examId <= 0L) return
        try {
            val dao = database.examDao()
            val def = dao.getExamDefinitionById(examId) ?: return
            val subjects = dao.getSubjectsForExam(examId)
            val subjectsMap = mutableMapOf<String, Any>()
            subjects.forEachIndexed { sIdx, sub ->
                val comps = dao.getExamSubjectComponents(sub.id)
                val compsMap = mutableMapOf<String, Any>()
                comps.forEachIndexed { cIdx, comp ->
                    compsMap[cIdx.toString()] = mapOf(
                        "id" to comp.id.toString(),
                        "componentName" to comp.componentName,
                        "maxMarks" to comp.maxMarks.toString(),
                        "position" to comp.position.toString()
                    )
                }
                subjectsMap[sIdx.toString()] = mapOf(
                    "id" to sub.id.toString(),
                    "subjectName" to sub.subjectName,
                    "fullMarks" to sub.fullMarks.toString(),
                    "hasWritten" to sub.hasWritten.toString(),
                    "maxWritten" to sub.maxWritten.toString(),
                    "hasOral" to sub.hasOral.toString(),
                    "maxOral" to sub.maxOral.toString(),
                    "hasPractical" to sub.hasPractical.toString(),
                    "maxPractical" to sub.maxPractical.toString(),
                    "components" to compsMap
                )
            }
            rtdb.reference("schools").child(targetSchool).child("exam_definitions").child(examId.toString()).setValue(
                mapOf(
                    "id" to def.id.toString(),
                    "schoolCode" to targetSchool,
                    "examName" to def.examName,
                    "targetClass" to def.targetClass,
                    "examDate" to def.examDate,
                    "academicYear" to def.academicYear.toString(),
                    "subjects" to subjectsMap
                )
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun deleteExamDefinitionCloud(schoolCode: String, examId: Long) {
        deleteModuleRecord(schoolCode, "exam_definitions", examId)
    }

    suspend fun pushExamResult(schoolCode: String, resultId: Long) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank() || resultId <= 0L) return
        try {
            val dao = database.examDao()
            val res = dao.getExamResultById(resultId) ?: return
            val comps = dao.getExamResultComponents(resultId)
            val compsMap = mutableMapOf<String, Any>()
            comps.forEachIndexed { idx, c ->
                compsMap[idx.toString()] = mapOf(
                    "id" to c.id.toString(),
                    "componentName" to c.componentName,
                    "maxMarks" to c.maxMarks.toString(),
                    "obtainedMarks" to c.obtainedMarks.toString(),
                    "position" to c.position.toString()
                )
            }
            rtdb.reference("schools").child(targetSchool).child("exam_results").child(resultId.toString()).setValue(
                mapOf(
                    "id" to res.id.toString(),
                    "schoolCode" to targetSchool,
                    "studentId" to res.studentId.toString(),
                    "examName" to res.examName,
                    "academicYear" to res.academicYear.toString(),
                    "subjectName" to res.subjectName,
                    "fullMarks" to res.fullMarks.toString(),
                    "writtenMarks" to res.writtenMarks.toString(),
                    "oralMarks" to res.oralMarks.toString(),
                    "practicalMarks" to res.practicalMarks.toString(),
                    "grade" to res.grade,
                    "submittedByTeacher" to res.submittedByTeacher,
                    "approvalStatus" to res.approvalStatus,
                    "components" to compsMap
                )
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun pushExamResultStatus(schoolCode: String, resultId: Long, status: String) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank() || resultId <= 0L) return
        try {
            rtdb.reference("schools").child(targetSchool).child("exam_results").child(resultId.toString())
                .child("approvalStatus").setValue(status)
            pushExamResult(targetSchool, resultId)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun pushLateFeeRules(schoolCode: String, rules: List<LateFeeRuleEntity>) {
        val targetSchool = resolveSchoolCode(schoolCode)
        if (targetSchool.isBlank()) return
        try {
            val rulesMap = mutableMapOf<String, Any>()
            rules.forEachIndexed { idx, r ->
                rulesMap[idx.toString()] = mapOf(
                    "dayFrom" to r.dayFrom.toString(),
                    "dayTo" to r.dayTo.toString(),
                    "fineAmount" to r.fineAmount.toString()
                )
            }
            rtdb.reference("schools").child(targetSchool).child("late_fee_rules").setValue(rulesMap)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private suspend fun syncCollectionFromSnapshot(
        schoolCode: String,
        collection: String,
        snapshot: DataSnapshot
    ) {
        val tombstoned = getCachedTombstones(schoolCode, collection)
        val rawChildren = if (snapshot.exists) snapshot.children.toList() else emptyList()
        val children = if (tombstoned.isEmpty()) rawChildren else rawChildren.filter { child ->
            val map = child.value as? Map<*, *>
            val cid = map?.get("id")?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull()
            cid == null || cid !in tombstoned
        }

        when (collection) {
            "batches" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    val name = map["batchName"]?.toString() ?: ""
                    if (id <= 0L || name.isBlank()) continue
                    cloudIds.add(id)

                    database.batchDao().insertBatch(
                        BatchEntity(
                            id = id,
                            schoolCode = schoolCode,
                            batchName = name,
                            subjects = map["subjects"]?.toString() ?: "",
                            sections = map["sections"]?.toString() ?: "",
                            feeTemplateRaw = map["feeTemplateRaw"]?.toString() ?: "",
                            defaultMonthlyTuition = map["defaultMonthlyTuition"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            collectTuitionAtAdmission = map["collectTuitionAtAdmission"]?.toString()?.toBooleanStrictOrNull() ?: true
                        )
                    )
                }
                // Local batches protected from cloud deletion
            }

            "students" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)

                    database.studentDao().insertStudent(
                        StudentEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            rollNo = map["rollNo"]?.toString() ?: "",
                            name = map["name"]?.toString() ?: "",
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            section = map["section"]?.toString() ?: "",
                            guardianName = map["guardianName"]?.toString() ?: "",
                            fatherName = map["fatherName"]?.toString() ?: "",
                            motherName = map["motherName"]?.toString() ?: "",
                            phone = map["phone"]?.toString() ?: "",
                            monthlyFee = map["monthlyFee"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            admissionFee = map["admissionFee"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            aadharNumber = map["aadharNumber"]?.toString() ?: "",
                            whatsapp = map["whatsapp"]?.toString() ?: "",
                            address = map["address"]?.toString() ?: "",
                            dob = map["dob"]?.toString() ?: "",
                            gender = map["gender"]?.toString() ?: "",
                            caste = map["caste"]?.toString() ?: "",
                            admissionDate = map["admissionDate"]?.toString() ?: "",
                            photoBase64 = map["photoBase64"]?.toString() ?: ""
                        )
                    )
                }
                // Local students protected from cloud deletion
            }

            "staff" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)

                    database.staffDao().insertStaff(
                        StaffEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            name = map["name"]?.toString() ?: "",
                            role = map["role"]?.toString() ?: "",
                            phone = map["phone"]?.toString() ?: "",
                            whatsapp = map["whatsapp"]?.toString() ?: "",
                            salary = map["salary"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            salaryType = map["salaryType"]?.toString() ?: "Monthly",
                            password = map["password"]?.toString() ?: "",
                            qualification = map["qualification"]?.toString() ?: "",
                            joinDate = map["joinDate"]?.toString() ?: "",
                            gender = map["gender"]?.toString() ?: "",
                            address = map["address"]?.toString() ?: "",
                            photoBase64 = map["photoBase64"]?.toString() ?: ""
                        )
                    )
                }
                // Local staff protected from cloud deletion
            }

            "fees", "fee_records" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)

                    database.feeDao().insertFeeRecord(
                        FeeRecordEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            studentId = map["studentId"]?.toString()?.toLongOrNull() ?: 0L,
                            studentName = map["studentName"]?.toString() ?: "",
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            amountPaid = map["amountPaid"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            paymentDate = map["paymentDate"]?.toString() ?: "",
                            feeMonth = map["feeMonth"]?.toString() ?: "",
                            paymentMode = map["paymentMode"]?.toString() ?: "",
                            remarks = map["remarks"]?.toString() ?: "",
                            receiptNo = map["receiptNo"]?.toString() ?: "",
                            baseAmount = map["baseAmount"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            lateFeeAmount = map["lateFeeAmount"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            waivedFineAmount = map["waivedFineAmount"]?.toString()?.toDoubleOrNull() ?: 0.0
                        )
                    )
                }
                // Local fees protected
            }

            "expenses" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.expenseDao().insertExpense(
                        ExpenseEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            title = map["title"]?.toString() ?: "",
                            category = map["category"]?.toString() ?: "General",
                            amount = map["amount"]?.toString()?.toDoubleOrNull() ?: 0.0,
                            date = map["date"]?.toString() ?: "",
                            notes = map["notes"]?.toString() ?: ""
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "attendance" -> {
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    database.attendanceDao().markAttendance(
                        AttendanceEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            studentId = map["studentId"]?.toString()?.toLongOrNull() ?: 0L,
                            studentName = map["studentName"]?.toString() ?: "",
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            staffId = map["staffId"]?.toString()?.toLongOrNull() ?: 0L,
                            userType = map["userType"]?.toString() ?: "STUDENT",
                            date = map["date"]?.toString() ?: "",
                            status = map["status"]?.toString() ?: "PRESENT"
                        )
                    )
                }
            }

            "exam_definitions" -> {
                val dao = database.examDao()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    val examName = map["examName"]?.toString() ?: continue
                    val targetClass = map["targetClass"]?.toString() ?: ""
                    if (id <= 0L || examName.isBlank()) continue

                    dao.insertExamDefinition(
                        ExamDefinitionEntity(
                            id = id,
                            schoolCode = schoolCode,
                            examName = examName,
                            targetClass = targetClass,
                            examDate = map["examDate"]?.toString() ?: "",
                            academicYear = map["academicYear"]?.toString()?.toIntOrNull() ?: 2026
                        )
                    )

                    val rawSubs = map["subjects"]
                    val subMaps: List<Map<*, *>> = when (rawSubs) {
                        is List<*> -> rawSubs.filterIsInstance<Map<*, *>>()
                        is Map<*, *> -> rawSubs.values.filterIsInstance<Map<*, *>>()
                        else -> emptyList()
                    }
                    if (subMaps.isNotEmpty()) {
                        dao.deleteComponentsForExam(id)
                        dao.deleteExamSubjects(id)
                        val subEntities = subMaps.map { sm ->
                            ExamSubjectEntity(
                                examId = id,
                                subjectName = sm["subjectName"]?.toString() ?: "",
                                fullMarks = sm["fullMarks"]?.toString()?.toIntOrNull() ?: 0,
                                hasWritten = sm["hasWritten"]?.toString()?.toBooleanStrictOrNull() ?: false,
                                maxWritten = sm["maxWritten"]?.toString()?.toIntOrNull() ?: 0,
                                hasOral = sm["hasOral"]?.toString()?.toBooleanStrictOrNull() ?: false,
                                maxOral = sm["maxOral"]?.toString()?.toIntOrNull() ?: 0,
                                hasPractical = sm["hasPractical"]?.toString()?.toBooleanStrictOrNull() ?: false,
                                maxPractical = sm["maxPractical"]?.toString()?.toIntOrNull() ?: 0
                            )
                        }
                        val insertedSubIds = dao.insertExamSubjects(subEntities)
                        val compEntities = mutableListOf<ExamSubjectComponentEntity>()
                        subMaps.forEachIndexed { idx, sm ->
                            val sid = insertedSubIds.getOrNull(idx) ?: return@forEachIndexed
                            val rawComps = sm["components"]
                            val compMaps: List<Map<*, *>> = when (rawComps) {
                                is List<*> -> rawComps.filterIsInstance<Map<*, *>>()
                                is Map<*, *> -> rawComps.values.filterIsInstance<Map<*, *>>()
                                else -> emptyList()
                            }
                            compMaps.forEachIndexed { cPos, cm ->
                                val cName = cm["componentName"]?.toString() ?: ""
                                if (cName.isNotBlank()) {
                                    compEntities.add(
                                        ExamSubjectComponentEntity(
                                            examSubjectId = sid,
                                            componentName = cName,
                                            maxMarks = cm["maxMarks"]?.toString()?.toIntOrNull() ?: 0,
                                            position = cm["position"]?.toString()?.toIntOrNull() ?: cPos
                                        )
                                    )
                                }
                            }
                        }
                        if (compEntities.isNotEmpty()) {
                            dao.insertExamSubjectComponents(compEntities)
                        }
                    }
                }
            }

            "exam_results" -> {
                val dao = database.examDao()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    val studentId = map["studentId"]?.toString()?.toLongOrNull() ?: 0L
                    val examName = map["examName"]?.toString() ?: ""
                    val subjectName = map["subjectName"]?.toString() ?: ""
                    val academicYear = map["academicYear"]?.toString()?.toIntOrNull() ?: 2026
                    if (id <= 0L || studentId <= 0L || examName.isBlank() || subjectName.isBlank()) continue

                    val dup = dao.getExistingExamResult(schoolCode, studentId, examName, academicYear, subjectName)
                    if (dup != null && dup.id != id) {
                        dao.deleteExamResultComponents(dup.id)
                        dao.deleteExamResultById(dup.id)
                    }

                    dao.insertExamResult(
                        ExamResultEntity(
                            id = id,
                            schoolCode = schoolCode,
                            studentId = studentId,
                            examName = examName,
                            academicYear = academicYear,
                            subjectName = subjectName,
                            fullMarks = map["fullMarks"]?.toString()?.toIntOrNull() ?: 100,
                            writtenMarks = map["writtenMarks"]?.toString()?.toIntOrNull() ?: 0,
                            oralMarks = map["oralMarks"]?.toString()?.toIntOrNull() ?: 0,
                            practicalMarks = map["practicalMarks"]?.toString()?.toIntOrNull() ?: 0,
                            grade = map["grade"]?.toString() ?: "",
                            submittedByTeacher = map["submittedByTeacher"]?.toString() ?: "Admin",
                            approvalStatus = map["approvalStatus"]?.toString() ?: "APPROVED"
                        )
                    )

                    val rawComps = map["components"]
                    val compMaps: List<Map<*, *>> = when (rawComps) {
                        is List<*> -> rawComps.filterIsInstance<Map<*, *>>()
                        is Map<*, *> -> rawComps.values.filterIsInstance<Map<*, *>>()
                        else -> emptyList()
                    }
                    dao.deleteExamResultComponents(id)
                    val compEntities = compMaps.mapIndexedNotNull { cPos, cm ->
                        val cName = cm["componentName"]?.toString() ?: return@mapIndexedNotNull null
                        if (cName.isBlank()) return@mapIndexedNotNull null
                        ExamResultComponentEntity(
                            examResultId = id,
                            componentName = cName,
                            maxMarks = cm["maxMarks"]?.toString()?.toIntOrNull() ?: 0,
                            obtainedMarks = cm["obtainedMarks"]?.toString()?.toIntOrNull() ?: 0,
                            position = cm["position"]?.toString()?.toIntOrNull() ?: cPos
                        )
                    }
                    if (compEntities.isNotEmpty()) {
                        dao.insertExamResultComponents(compEntities)
                    }
                }
            }

            "late_fee_rules" -> {
                val parsed = children.mapNotNull { child ->
                    val map = child.value as? Map<*, *> ?: return@mapNotNull null
                    val f = map["dayFrom"]?.toString()?.toIntOrNull() ?: return@mapNotNull null
                    val t = map["dayTo"]?.toString()?.toIntOrNull() ?: 9999
                    val amt = map["fineAmount"]?.toString()?.toDoubleOrNull() ?: 0.0
                    LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = f, dayTo = t, fineAmount = amt)
                }
                if (parsed.isNotEmpty()) {
                    database.feeDao().replaceAllLateFeeRules(schoolCode, parsed)
                }
            }

            "exams" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.examDao().insertExam(
                        ExamEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            title = map["title"]?.toString() ?: "",
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            subject = map["subject"]?.toString() ?: "",
                            examDate = map["examDate"]?.toString() ?: "",
                            maxMarks = map["maxMarks"]?.toString()?.toDoubleOrNull() ?: 100.0
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "homework" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.homeworkDao().insertHomework(
                        HomeworkEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            subject = map["subject"]?.toString() ?: "",
                            title = map["title"]?.toString() ?: "",
                            description = map["description"]?.toString() ?: "",
                            assignedDate = map["assignedDate"]?.toString() ?: "",
                            dueDate = map["dueDate"]?.toString() ?: "",
                            attachmentUrl = map["attachmentUrl"]?.toString() ?: "",
                            attachmentType = map["attachmentType"]?.toString() ?: "NONE",
                            attachmentName = map["attachmentName"]?.toString() ?: "",
                            assignedBy = map["assignedBy"]?.toString() ?: "",
                            createdAt = map["createdAt"]?.toString()?.toLongOrNull() ?: id
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "classwork" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.classworkDao().insertClasswork(
                        ClassworkEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            subject = map["subject"]?.toString() ?: "",
                            topicTitle = map["topicTitle"]?.toString() ?: "",
                            summary = map["summary"]?.toString() ?: "",
                            date = map["date"]?.toString() ?: "",
                            attachmentUrl = map["attachmentUrl"]?.toString() ?: "",
                            attachmentType = map["attachmentType"]?.toString() ?: "NONE",
                            attachmentName = map["attachmentName"]?.toString() ?: "",
                            assignedBy = map["assignedBy"]?.toString() ?: "",
                            createdAt = map["createdAt"]?.toString()?.toLongOrNull() ?: id
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "enquiries" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.enquiryDao().insertEnquiry(
                        EnquiryEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            studentName = map["studentName"]?.toString() ?: "",
                            parentName = map["parentName"]?.toString() ?: "",
                            phone = map["phone"]?.toString() ?: "",
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            date = map["date"]?.toString() ?: "",
                            status = map["status"]?.toString() ?: "NEW",
                            notes = map["notes"]?.toString() ?: ""
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "staff_logs" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.staffLogDao().insertStaffLog(
                        StaffLogEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            staffId = map["staffId"]?.toString()?.toLongOrNull() ?: 0L,
                            staffName = map["staffName"]?.toString() ?: "",
                            date = map["date"]?.toString() ?: "",
                            checkIn = map["checkIn"]?.toString() ?: "",
                            checkOut = map["checkOut"]?.toString() ?: "",
                            activityNote = map["activityNote"]?.toString() ?: "",
                            status = map["status"]?.toString() ?: "ON_TIME"
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "announcements" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.announcementDao().insertAnnouncement(
                        AnnouncementEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            title = map["title"]?.toString() ?: "",
                            message = map["message"]?.toString() ?: "",
                            targetAudience = map["targetAudience"]?.toString() ?: "ALL",
                            priority = map["priority"]?.toString() ?: "NORMAL",
                            date = map["date"]?.toString() ?: ""
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "leave_requests" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.leaveDao().insertLeave(
                        LeaveRequestEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            applicantName = map["applicantName"]?.toString() ?: "",
                            applicantType = map["applicantType"]?.toString() ?: "STUDENT",
                            startDate = map["startDate"]?.toString() ?: "",
                            endDate = map["endDate"]?.toString() ?: "",
                            reason = map["reason"]?.toString() ?: "",
                            status = map["status"]?.toString() ?: "PENDING"
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "timetables" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.timetableDao().insertTimetable(
                        TimetableEntity(
                            id = id,
                            schoolCode = schoolCode,
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            dayOfWeek = map["dayOfWeek"]?.toString() ?: "Monday",
                            periodNo = map["periodNo"]?.toString()?.toIntOrNull() ?: 1,
                            timeSlot = map["timeSlot"]?.toString() ?: "",
                            subject = map["subject"]?.toString() ?: "",
                            teacherName = map["teacherName"]?.toString() ?: ""
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "online_classes" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.onlineClassDao().insertOnlineClass(
                        OnlineClassEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            subject = map["subject"]?.toString() ?: "",
                            title = map["title"]?.toString() ?: "",
                            meetingUrl = map["meetingUrl"]?.toString() ?: "",
                            classDate = map["classDate"]?.toString() ?: "",
                            classTime = map["classTime"]?.toString() ?: ""
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }

            "question_bank" -> {
                val cloudIds = mutableSetOf<Long>()
                for (child in children) {
                    val map = child.value as? Map<*, *> ?: continue
                    val id = map["id"]?.toString()?.toLongOrNull() ?: child.key?.toLongOrNull() ?: continue
                    if (id <= 0L) continue
                    cloudIds.add(id)
                    database.questionBankDao().insertQuestion(
                        QuestionBankEntity(
                            id = id,
                            schoolCode = map["schoolCode"]?.toString() ?: schoolCode,
                            gradeClass = map["gradeClass"]?.toString() ?: "",
                            subject = map["subject"]?.toString() ?: "",
                            chapterTopic = map["chapterTopic"]?.toString() ?: "",
                            questionText = map["questionText"]?.toString() ?: "",
                            answerKey = map["answerKey"]?.toString() ?: "",
                            questionType = map["questionType"]?.toString() ?: "SHORT",
                            attachmentUrl = map["attachmentUrl"]?.toString() ?: "",
                            attachmentType = map["attachmentType"]?.toString() ?: "NONE",
                            attachmentName = map["attachmentName"]?.toString() ?: "",
                            assignedBy = map["assignedBy"]?.toString() ?: "",
                            createdAt = map["createdAt"]?.toString()?.toLongOrNull() ?: id
                        )
                    )
                }
                // Local records protected from empty cloud pruning
            }
        }
    }

    fun startSync(schoolCode: String) {
        scope.launch {
            val sCode = resolveSchoolCode(schoolCode)
            if (sCode.isBlank()) return@launch
            val alreadyActive = syncJobsMutex.withLock { syncJobs[sCode]?.isActive == true }
            if (alreadyActive) return@launch

            try {
                val localSchool = database.schoolDao().getSchoolByCode(sCode)
                if (localSchool != null) saveSchoolToCloud(localSchool)
                pushAllLocalDataToCloud(sCode)
            } catch (e: Exception) { e.printStackTrace() }

            val newJob = launch {
                val schoolRef = rtdb.reference("schools").child(sCode)
                val collections = listOf(
                    "batches", "students", "staff", "fees", "fee_records", "expenses", "attendance",
                    "exams", "exam_definitions", "exam_results", "late_fee_rules",
                    "homework", "classwork", "enquiries", "staff_logs",
                    "announcements", "leave_requests", "timetables", "online_classes", "question_bank"
                )

                launch {
                    try {
                        schoolRef.child("deleted_records").valueEvents.collect { delSnap ->
                            if (delSnap.exists) {
                                for (colSnap in delSnap.children) {
                                    val colName = colSnap.key ?: continue
                                    val ids = colSnap.children.mapNotNull { item ->
                                        val flag = (item.value as? Boolean) ?: (item.value?.toString()?.toBooleanStrictOrNull() ?: false)
                                        if (flag) item.key?.toLongOrNull() else null
                                    }.toSet()
                                    setCachedTombstones(sCode, colName, ids)
                                    if (ids.isNotEmpty()) {
                                        purgeLocalTombstonedRecords(sCode, colName, ids)
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                for (collection in collections) {
                    launch {
                        try {
                            schoolRef.child(collection).valueEvents.collect { snapshot ->
                                try {
                                    syncCollectionFromSnapshot(sCode, collection, snapshot)
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
            syncJobsMutex.withLock {
                syncJobs[sCode]?.cancel()
                syncJobs[sCode] = newJob
            }
        }
    }
}
