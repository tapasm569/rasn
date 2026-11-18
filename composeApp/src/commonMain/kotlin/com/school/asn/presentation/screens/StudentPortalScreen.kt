package com.school.asn.presentation.screens
import androidx.compose.ui.window.Dialog
import com.school.asn.core.utils.getCurrentEpochMillis
import com.school.asn.core.utils.rememberPdfPickerLauncher
import com.school.asn.core.utils.rememberCameraCaptureLauncher

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.LeaveRequestEntity
import com.school.asn.core.database.entity.SchoolEntity
import com.school.asn.core.database.entity.StudentEntity
import com.school.asn.core.utils.ProfileAvatar
import com.school.asn.core.utils.openPdfAttachment
import com.school.asn.core.utils.decodeBase64ToImageBitmap
import com.school.asn.core.utils.rememberPhotoPickerLauncher
import com.school.asn.core.firebase.FirestoreSyncService
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentPortalScreen(
    database: AppDatabase,
    studentId: Long,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit
) {
    var showResultDialog by remember { mutableStateOf(false) }

val primaryColor = MaterialTheme.colorScheme.primary
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var student by remember { mutableStateOf<StudentEntity?>(null) }
    val photoPicker = rememberPhotoPickerLauncher { base64 ->
        val currentStudent = student
        if (currentStudent != null && base64.isNotBlank()) {
            scope.launch {
                val updated = currentStudent.copy(photoBase64 = base64)
                database.studentDao().insertStudent(updated)
                student = updated
                try {
                    FirestoreSyncService(database).pushStudentRecord(currentStudent.schoolCode, updated)
                } catch (_: Exception) {}
            }
        }
    }
    var school by remember { mutableStateOf<SchoolEntity?>(null) }

    val attendanceList by database.attendanceDao().getAttendanceByStudent(studentId).collectAsState(initial = emptyList())
    val feeRecords by database.feeDao().getFeeRecordsByStudent(studentId).collectAsState(initial = emptyList())

    LaunchedEffect(studentId) {
        val s = database.studentDao().getStudentById(studentId)
        student = s
        if (s != null) {
            school = database.schoolDao().getSchoolByCode(s.schoolCode)
        }
    }

    val schoolCode = student?.schoolCode ?: ""
    val studentClass = student?.gradeClass ?: ""
    val studentName = student?.name ?: "Student"

    val sysDate = remember { com.school.asn.core.utils.getSystemCurrentDate() }
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())
    val rawPenaltyRules by database.feeDao().getLateFeeRulesBySchool(schoolCode).collectAsState(initial = emptyList())
    val effectiveRules = remember(rawPenaltyRules, schoolCode) {
        com.school.asn.core.utils.FeeCalculator.effectiveRules(rawPenaltyRules, schoolCode)
    }

    // Dynamic data flows for student's class
    val homeworkList by database.homeworkDao().getHomeworkBySchool(schoolCode).collectAsState(initial = emptyList())
    val classworkList by database.classworkDao().getClassworkBySchool(schoolCode).collectAsState(initial = emptyList())
    val questionBankList by database.questionBankDao().getQuestionsBySchool(schoolCode).collectAsState(initial = emptyList())
    val examList by database.examDao().getExamsBySchool(schoolCode).collectAsState(initial = emptyList())
    val examDefList by database.examDao().getExamDefinitionsBySchool(schoolCode).collectAsState(initial = emptyList())
    val timetableList by database.timetableDao().getTimetableBySchool(schoolCode).collectAsState(initial = emptyList())
    val onlineClasses by database.onlineClassDao().getOnlineClassesBySchool(schoolCode).collectAsState(initial = emptyList())
    val leaves by database.leaveDao().getLeavesBySchool(schoolCode).collectAsState(initial = emptyList())
    val allAnnouncements by database.announcementDao().getAnnouncementsBySchool(schoolCode).collectAsState(initial = emptyList())
    val studentAnnouncements = remember(allAnnouncements) {
        allAnnouncements.filter {
            it.targetAudience.uppercase() in listOf("ALL", "BOTH", "STUDENT", "STUDENTS")
        }
    }

    // Filter by student class
    val studentHomework = homeworkList.filter { it.gradeClass.equals(studentClass, ignoreCase = true) || it.gradeClass.isBlank() }
    val studentClasswork = classworkList.filter { it.gradeClass.equals(studentClass, ignoreCase = true) || it.gradeClass.isBlank() }
    val studentQuestionBank = questionBankList.filter { it.gradeClass.equals(studentClass, ignoreCase = true) }
    val studentExams = examList.filter { it.gradeClass.equals(studentClass, ignoreCase = true) || it.gradeClass.isBlank() }
    val studentExamDefs = examDefList.filter { it.targetClass.equals(studentClass, ignoreCase = true) || it.targetClass.isBlank() }
    val studentTimetable = timetableList.filter { it.gradeClass.equals(studentClass, ignoreCase = true) }
    val studentOnlineClasses = onlineClasses.filter { it.gradeClass.equals(studentClass, ignoreCase = true) || it.gradeClass.isBlank() }
    val myLeaves = leaves.filter {
        it.applicantName.trim().equals(studentName.trim(), ignoreCase = true) &&
        it.applicantType.equals("STUDENT", ignoreCase = true)
    }

    // Active bottom-sheet / modal state
    var activeModal by remember { mutableStateOf<String?>(null) }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }

    // Leave form state
    var leaveStartDate by remember { mutableStateOf(sysDate.formatted) }
    var leaveEndDate by remember { mutableStateOf(sysDate.formatted) }
    var showLeaveStartPicker by remember { mutableStateOf(false) }
    var showLeaveEndPicker by remember { mutableStateOf(false) }
    var leaveReason by remember { mutableStateOf("") }
    var leaveSubmittedMsg by remember { mutableStateOf("") }

    val totalPaid = feeRecords.sumOf { it.amountPaid }.toInt()
    val batchRate = batches.find { it.batchName.equals(studentClass, ignoreCase = true) }?.defaultMonthlyTuition ?: 0.0
    val effectiveMonthlyRate = if ((student?.monthlyFee ?: 0.0) > 0.0) student!!.monthlyFee else batchRate
    val dueStatuses = remember(student, feeRecords, effectiveRules, effectiveMonthlyRate, sysDate) {
        val st = student ?: return@remember emptyList()
        com.school.asn.core.utils.FeeCalculator.calculateDueMonthsWithAmounts(
            st, feeRecords, effectiveRules, effectiveMonthlyRate, sysDate
        ).filter { it.isDue && !it.isPaid }
    }
    val dueAmount = (dueStatuses.sumOf { it.baseFee + it.lateFee }).toInt()
    val totalFee = totalPaid + dueAmount

    val presentDays = attendanceList.count { it.status.equals("PRESENT", ignoreCase = true) }
    val absentDays = attendanceList.count { it.status.equals("ABSENT", ignoreCase = true) }
    val leaveDays = attendanceList.count { it.status.equals("LEAVE", ignoreCase = true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            studentName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.White
                        )
                        Text(
                            "Class: $studentClass  •  ID: #$studentId",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onLogout) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = onLogout) {
                        Text("🚪", fontSize = 18.sp, color = Color(0xFFFFCDD2))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = primaryColor)
            )
        },
        containerColor = Color(0xFFF8FAFC)
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            // 1. Profile Banner Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(primaryColor, primaryColor.copy(alpha = 0.82f))
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clickable { photoPicker() },
                                    contentAlignment = Alignment.BottomEnd
                                ) {
                                    ProfileAvatar(
                                        name = studentName,
                                        photoBase64 = student?.photoBase64 ?: "",
                                        size = 58.dp
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White,
                                        shadowElevation = 3.dp,
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("📷", fontSize = 11.sp)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        studentName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = Color.White
                                    )
                                    Text(
                                        school?.schoolName ?: schoolCode,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF22C55E).copy(alpha = 0.9f)
                            ) {
                                Text(
                                    "Active",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 1B. Student Announcements Banner (Filtered for Students or Both)
            val latestStudentNotice = studentAnnouncements.firstOrNull()
            if (latestStudentNotice != null) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeModal = "ANNOUNCEMENTS" },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📢", fontSize = 22.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    latestStudentNotice.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF92400E)
                                )
                                Text(
                                    latestStudentNotice.message,
                                    fontSize = 12.sp,
                                    color = Color(0xFF78350F),
                                    maxLines = 2
                                )
                            }
                            Text("›", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                        }
                    }
                }
            }

            // 2. Action Grid (6 Fully Functional Options)
            item {
                Text(
                    "STUDENT DASHBOARD",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B),
                    letterSpacing = 0.8.sp
                )
            }

            // Responsive 3x3 Action Grid (Auto-adjusts to all Android screen sizes)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudentModernActionTile(
                            title = "Result",
                            icon = "📊",
                            badgeColor = Color(0xFFEFF6FF),
                            modifier = Modifier.weight(1f),
                            onClick = { showResultDialog = true }
                        )
                        StudentModernActionTile(
                            title = "Fees",
                            icon = "💰",
                            badgeColor = Color(0xFFDCFCE7),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "FEES" }
                        )
                        StudentModernActionTile(
                            title = "Exams",
                            icon = "📝",
                            badgeColor = Color(0xFFE0F2FE),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "EXAMS" }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudentModernActionTile(
                            title = "Classwork",
                            icon = "🖥️",
                            badgeColor = Color(0xFFFEF3C7),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "CLASSWORK" }
                        )
                        StudentModernActionTile(
                            title = "Homework",
                            icon = "📖",
                            badgeColor = Color(0xFFFFE4E6),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "HOMEWORK" }
                        )
                        StudentModernActionTile(
                            title = "Study Material",
                            icon = "📑",
                            badgeColor = Color(0xFFE0E7FF),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "QUESTION_BANK" }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudentModernActionTile(
                            title = "Timetable",
                            icon = "🗓️",
                            badgeColor = Color(0xFFDBEAFE),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "TIMETABLE" }
                        )
                        StudentModernActionTile(
                            title = "Live Class",
                            icon = "⏱️",
                            badgeColor = Color(0xFFFFEDD5),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "LIVE" }
                        )
                        StudentModernActionTile(
                            title = "Leave",
                            icon = "➖",
                            badgeColor = Color(0xFFFEF9C3),
                            modifier = Modifier.weight(1f),
                            onClick = { activeModal = "LEAVE" }
                        )
                    }
                }
            }

            // 3. Batch Information Card
            item {
                Text(
                    "BATCH INFORMATION",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B),
                    letterSpacing = 0.8.sp
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(primaryColor.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("👥", fontSize = 22.sp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Class: $studentClass", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF1E293B))
                                Text("Monthly Tuition & Academic Batch", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }

                        HorizontalDivider(color = Color(0xFFF1F5F9))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Joined", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                Text(student?.admissionDate ?: "Active", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF334155))
                            }
                            Column {
                                Text("Status", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                Text("Active", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF16A34A))
                            }
                            Column {
                                Text("Paid", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                Text("₹$totalPaid", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF16A34A))
                            }
                            Column {
                                Text("Due", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                Text("₹$dueAmount", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (dueAmount > 0) Color(0xFFDC2626) else Color(0xFF16A34A))
                            }
                        }
                    }
                }
            }

            // 4. Attendance Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Attendance Summary", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = primaryColor)
                            Text("Current Session", fontSize = 12.sp, color = Color(0xFF64748B))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AttendancePill(label = "Present", count = presentDays, color = Color(0xFF86EFAC), textColor = Color(0xFF166534), modifier = Modifier.weight(1f))
                            AttendancePill(label = "Absent", count = absentDays, color = Color(0xFFFCA5A5), textColor = Color(0xFF991B1B), modifier = Modifier.weight(1f))
                            AttendancePill(label = "Leave", count = leaveDays, color = Color(0xFFFDE047), textColor = Color(0xFF854D0E), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 5. School Profile Info Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFE0E7FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🏫", fontSize = 22.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(school?.schoolName ?: "SCHOOL PORTAL", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1E293B))
                            Text("Institute Code: $schoolCode", fontSize = 12.sp, color = primaryColor, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(30.dp)) }
        }

        // ================= POPUP MODALS FOR THE 6 ACTIONS =================

        // 1. FEES MODAL
        if (activeModal == "FEES") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Fee Ledger & Status", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatBox("Total Fee", "₹$totalFee", Color(0xFFF1F5F9), Color(0xFF334155))
                        StatBox("Paid", "₹$totalPaid", Color(0xFFDCFCE7), Color(0xFF166534))
                        StatBox("Due", "₹$dueAmount", Color(0xFFFEE2E2), if (dueAmount > 0) Color(0xFFDC2626) else Color(0xFF166534))
                    }
                    Text("PAYMENT RECORDS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.Gray)
                    if (feeRecords.isEmpty()) {
                        Text("No payment transactions recorded yet.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 200.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(feeRecords) { fee ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
        Text(fee.feeMonth, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text("Paid on: ${fee.paymentDate}", fontSize = 11.sp, color = Color.Gray)
                                        }
                                        Text("₹${fee.amountPaid.toInt()}", fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { activeModal = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }

        // 2. EXAMS MODAL
        if (activeModal == "EXAMS") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Scheduled Examinations", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    if (studentExamDefs.isEmpty() && studentExams.isEmpty()) {
                        Text("No examinations currently scheduled for Class $studentClass.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(studentExamDefs) { def ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(def.examName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E293B))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Class: ${def.targetClass}  •  Session: ${def.academicYear}", fontSize = 12.sp, color = Color(0xFF64748B))
                                        Text("Exam Date: ${def.examDate}", fontSize = 12.sp, color = primaryColor, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            items(studentExams) { exam ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(exam.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E293B))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Subject: ${exam.subject}  •  Max Marks: ${exam.maxMarks.toInt()}", fontSize = 12.sp, color = Color(0xFF64748B))
                                        Text("Date: ${exam.examDate}", fontSize = 12.sp, color = primaryColor, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { activeModal = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }

        // 3. CLASSWORK MODAL
        if (activeModal == "CLASSWORK") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Daily Classwork & Notes", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    if (studentClasswork.isEmpty()) {
                        Text("No classwork topics posted yet for Class $studentClass.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(studentClasswork) { cw ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(cw.topicTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E293B))
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text("Subject: ${cw.subject}  •  ${cw.date}", fontSize = 12.sp, color = Color(0xFF64748B))
                                        if (cw.summary.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(cw.summary, fontSize = 13.sp, color = Color(0xFF334155))
                                        }
                                        if (cw.assignedBy.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("👤 Assigned by: " + cw.assignedBy, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = primaryColor)
                                        }
                                        if (cw.attachmentType == "IMAGE" && cw.attachmentUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            val img = remember(cw.attachmentUrl) { decodeBase64ToImageBitmap(cw.attachmentUrl) }
                                            if (img != null) {
                                                androidx.compose.foundation.Image(
                                                    bitmap = img,
                                                    contentDescription = "Classwork Attachment",
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(160.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { fullScreenImage = cw.attachmentUrl },
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        } else if (cw.attachmentType == "PDF" && cw.attachmentUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Button(
                                                onClick = { openPdfAttachment(cw.attachmentUrl, cw.attachmentName.ifBlank { "classwork.pdf" }) },
                                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor.copy(alpha = 0.12f), contentColor = primaryColor),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth().height(36.dp)
                                            ) {
                                                Text("📄 View / Open PDF: " + cw.attachmentName.ifBlank { "document.pdf" }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { activeModal = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }

        // 4. HOMEWORK MODAL
        if (activeModal == "HOMEWORK") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Assigned Homework", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    if (studentHomework.isEmpty()) {
                        Text("No homework assignments active for Class $studentClass.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(studentHomework) { hw ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(hw.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E293B))
                                        Text("Subject: ${hw.subject}  •  Due: ${hw.dueDate}", fontSize = 12.sp, color = Color(0xFFE11D48), fontWeight = FontWeight.SemiBold)
                                        if (hw.description.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(hw.description, fontSize = 13.sp, color = Color(0xFF334155))
                                        }
                                        if (hw.assignedBy.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("👤 Assigned by: " + hw.assignedBy, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = primaryColor)
                                        }
                                        if (hw.attachmentType == "IMAGE" && hw.attachmentUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            val img = remember(hw.attachmentUrl) { decodeBase64ToImageBitmap(hw.attachmentUrl) }
                                            if (img != null) {
                                                androidx.compose.foundation.Image(
                                                    bitmap = img,
                                                    contentDescription = "Homework Attachment",
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(160.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { fullScreenImage = hw.attachmentUrl },
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            }
                                        } else if (hw.attachmentType == "PDF" && hw.attachmentUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Button(
                                                onClick = { openPdfAttachment(hw.attachmentUrl, hw.attachmentName.ifBlank { "homework.pdf" }) },
                                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor.copy(alpha = 0.12f), contentColor = primaryColor),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth().height(36.dp)
                                            ) {
                                                Text("📄 View / Open PDF: " + hw.attachmentName.ifBlank { "document.pdf" }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { activeModal = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }

        // 4b. QUESTION BANK & STUDY MATERIALS MODAL
        if (activeModal == "QUESTION_BANK") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Study Material", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEEF2FF)) {
                            Text(studentClass, color = Color(0xFF4F46E5), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }

                    if (studentQuestionBank.isEmpty()) {
                        Text("No study materials posted yet for Class $studentClass.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(studentQuestionBank) { q ->
                                var showSolution by remember(q.id) { mutableStateOf(false) }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEEF2FF)) {
                                                Text(q.subject, color = Color(0xFF4F46E5), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
                                                Text(q.questionType, color = Color(0xFFB45309), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        if (q.chapterTopic.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("Topic: " + q.chapterTopic, fontSize = 12.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text("Q: " + q.questionText, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF1E293B))

                                        if (q.assignedBy.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEEF2FF)) {
                                                Text("👤 Assigned by: " + q.assignedBy, color = Color(0xFF4F46E5), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        if (showSolution && q.answerKey.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFF0FDF4),
                                                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Text("Answer / Study Notes:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(q.answerKey, fontSize = 12.sp, color = Color(0xFF1E293B))
                                                }
                                            }
                                        }

                                        if (q.attachmentType == "IMAGE" && q.attachmentUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            val bmp = remember(q.attachmentUrl) { com.school.asn.core.utils.decodeBase64ToImageBitmap(q.attachmentUrl) }
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp,
                                                    contentDescription = "Question Image",
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(160.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { fullScreenImage = q.attachmentUrl },
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                        } else if (q.attachmentType == "PDF" && q.attachmentUrl.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Button(
                                                onClick = { openPdfAttachment(q.attachmentUrl, q.attachmentName.ifBlank { "study_notes.pdf" }) },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF), contentColor = Color(0xFF2563EB))
                                            ) {
                                                Text("📄 Download / Open PDF: " + q.attachmentName.ifBlank { "StudyMaterial.pdf" }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        if (q.answerKey.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            TextButton(onClick = { showSolution = !showSolution }) {
                                                Text(if (showSolution) "Hide Answer" else "Show Answer / Solution", color = Color(0xFF4F46E5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { activeModal = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }

        // 5. LIVE CLASS MODAL
        if (activeModal == "LIVE") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Live Online Sessions", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    if (studentOnlineClasses.isEmpty()) {
                        Text("No live classes scheduled for Class $studentClass.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(studentOnlineClasses) { live ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(live.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E293B))
                                        Text("Subject: ${live.subject}  •  ${live.classDate} at ${live.classTime}", fontSize = 12.sp, color = Color(0xFF64748B))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = {
                                                if (live.meetingUrl.isNotBlank()) {
                                                    try {
                                                        uriHandler.openUri(live.meetingUrl)
                                                    } catch (e: Exception) {
                                                        e.printStackTrace()
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                                        ) {
                                            Text("Join Live Meeting 🔗", fontSize = 12.sp, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { activeModal = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }

        if (activeModal == "ANNOUNCEMENTS") {
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Announcements & Notices", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(studentAnnouncements) { ann ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(ann.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1E293B))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(ann.message, fontSize = 13.sp, color = Color(0xFF334155))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("📅 ${ann.date}", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                    Button(onClick = { activeModal = null }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Text("Close")
                    }
                }
            }
        }



        // 5B. CLASS TIMETABLE MODAL
        if (activeModal == "TIMETABLE") {
            var selectedDay by remember { mutableStateOf("Monday") }
            val daySlots = studentTimetable.filter { it.dayOfWeek.equals(selectedDay, ignoreCase = true) }
            ModalBottomSheet(
                onDismissRequest = { activeModal = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Class Timetable ($studentClass)", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")) { d ->
                            val sel = selectedDay == d
                            Surface(
                                onClick = { selectedDay = d },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) primaryColor else Color(0xFFF1F5F9)
                            ) {
                                Text(d.take(3), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else Color(0xFF334155), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                    if (daySlots.isEmpty()) {
                        Text("No periods scheduled for $selectedDay.", color = Color.Gray, fontSize = 13.sp)
                    } else {
                        daySlots.forEach { slot ->
                            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)), shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Period ${slot.periodNo}: ${slot.subject}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F3D6E))
                                    Text("⏰ ${slot.timeSlot}  •  👨‍🏫 ${slot.teacherName}", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    }
                    Button(onClick = { activeModal = null }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                        Text("Close")
                    }
                }
            }
        }

        if (showLeaveStartPicker) {
            ModernDatePickerDialog(currentDate = leaveStartDate, onDateSelected = { leaveStartDate = it }, onDismiss = { showLeaveStartPicker = false })
        }
        if (showLeaveEndPicker) {
            ModernDatePickerDialog(currentDate = leaveEndDate, onDateSelected = { leaveEndDate = it }, onDismiss = { showLeaveEndPicker = false })
        }

        // 6. LEAVE REQUEST MODAL
        if (activeModal == "LEAVE") {
            ModalBottomSheet(
                onDismissRequest = {
                    activeModal = null
                    leaveSubmittedMsg = ""
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Apply for Leave", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E293B))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { showLeaveStartPicker = true },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("From Date 📅", fontSize = 11.sp, color = Color.Gray)
                                Text(leaveStartDate, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                            }
                        }
                        Surface(
                            onClick = { showLeaveEndPicker = true },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("To Date 📅", fontSize = 11.sp, color = Color.Gray)
                                Text(leaveEndDate, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = leaveReason,
                        onValueChange = { leaveReason = it.uppercase() },
                        label = { Text("Reason for Leave") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        shape = RoundedCornerShape(10.dp)
                    )

                    if (leaveSubmittedMsg.isNotBlank()) {
                        Text(leaveSubmittedMsg, color = Color(0xFF16A34A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            if (leaveReason.isNotBlank()) {
                                scope.launch {
                                    run { val _ent = LeaveRequestEntity(
                                            schoolCode = schoolCode,
                                            applicantName = studentName,
                                            applicantType = "STUDENT",
                                            startDate = leaveStartDate,
                                            endDate = leaveEndDate,
                                            reason = leaveReason,
                                            status = "PENDING"
                                        ); val _id = database.leaveDao().insertLeave(_ent); val _final = if (_id > 0L) _ent.copy(id = _id) else _ent; try { com.school.asn.core.firebase.FirestoreSyncService(database).pushLeaveRequest(schoolCode, _final) } catch (_: Exception) {}; _id }
                                    leaveSubmittedMsg = "✓ Leave application submitted successfully!"
                                    leaveReason = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Submit Application")
                    }

                    if (myLeaves.isNotEmpty()) {
                        Text("MY RECENT APPLICATIONS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        LazyColumn(modifier = Modifier.heightIn(max = 140.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(myLeaves) { l ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("${l.startDate} to ${l.endDate}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Text(l.reason, fontSize = 11.sp, color = Color.Gray, maxLines = 1)
                                        }
                                        Text(
                                            l.status,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when (l.status) {
                                                "APPROVED" -> Color(0xFF16A34A)
                                                "REJECTED" -> Color(0xFFDC2626)
                                                else -> Color(0xFFD97706)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ================= STUDENT RESULT / MARKSHEET DIALOG =================
    val approvedResults by database.examDao().getStudentApprovedResultsFlow(schoolCode, studentId).collectAsState(initial = emptyList())
    if (showResultDialog) {
        val compMarksByResult = remember { mutableStateMapOf<Long, Int>() }
        LaunchedEffect(approvedResults) {
            val dao = database.examDao()
            approvedResults.forEach { r ->
                compMarksByResult[r.id] = dao.getExamResultComponents(r.id).sumOf { it.obtainedMarks }
            }
        }
        val groupedByExam = approvedResults.groupBy { "${it.examName} (${it.academicYear})" }
        AlertDialog(
            onDismissRequest = { showResultDialog = false },
            containerColor = Color.White,
            title = { Text("Published Exam Results", fontWeight = FontWeight.Bold, color = Color(0xFF0F3D6E)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (groupedByExam.isEmpty()) {
                        Text("No approved marksheets published yet for $studentName.", fontSize = 13.sp, color = Color(0xFF64748B))
                    } else {
                        groupedByExam.forEach { (examLabel, subjects) ->
                            val grandFull = subjects.sumOf { it.fullMarks }
                            val grandObt = subjects.sumOf { it.obtainedMarks + (compMarksByResult[it.id] ?: 0) }
                            val pct = if (grandFull > 0) (grandObt.toDouble() / grandFull * 100.0) else 0.0
                            val passed = subjects.all { (it.obtainedMarks + (compMarksByResult[it.id] ?: 0)) >= it.fullMarks * 0.35 }

                            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF8FAFC), border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(examLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F3D6E))
                                    subjects.forEach { r ->
                                        val subObt = r.obtainedMarks + (compMarksByResult[r.id] ?: 0)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(r.subjectName, fontSize = 12.5.sp, color = Color(0xFF334155))
                                            Text("$subObt / ${r.fullMarks} (${r.grade})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        }
                                    }
                                    Surface(shape = RoundedCornerShape(8.dp), color = if (passed) Color(0xFFDCFCE7) else Color(0xFFFEE2E2), modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Total: $grandObt / $grandFull", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text("${com.school.asn.core.utils.FeeCalculator.formatMoney(pct)}% • ${if (passed) "PASSED" else "FAILED"}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (passed) Color(0xFF16A34A) else Color(0xFFDC2626))
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            val st = student ?: return@Button
                                            scope.launch {
                                                val dao = database.examDao()
                                                val compMap = subjects.associate { it.id to dao.getExamResultComponents(it.id) }
                                                com.school.asn.core.utils.generateAndOpenMarksheetPdf(school, st, subjects.first().examName, subjects, compMap)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F3D6E)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("📄 Download Official Report Card PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showResultDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E40AF))) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
fun StudentModernActionTile(
    title: String,
    icon: String,
    badgeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, fontSize = 24.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                color = Color(0xFF334155),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun AttendancePill(
    label: String,
    count: Int,
    color: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$label $count",
            color = textColor,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatBox(label: String, value: String, bgColor: Color, textColor: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, color = Color.Gray)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = textColor)
        }
    }
}
