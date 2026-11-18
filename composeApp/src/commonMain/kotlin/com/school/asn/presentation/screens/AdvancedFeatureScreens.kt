package com.school.asn.presentation.screens
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.draw.clip
import com.school.asn.core.utils.getCurrentEpochMillis
import com.school.asn.core.utils.decodeBase64ToImageBitmap
import com.school.asn.core.utils.openPdfAttachment
import com.school.asn.core.utils.rememberPdfPickerLauncher
import com.school.asn.core.utils.rememberCameraCaptureLauncher
import com.school.asn.core.utils.rememberPhotoPickerLauncher

import androidx.compose.foundation.clickable
import com.school.asn.core.utils.getSystemCurrentDate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.*
import com.school.asn.presentation.theme.LocalSchoolColors
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveManagementScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val leaves by database.leaveDao().getLeavesBySchool(schoolCode).collectAsState(initial = emptyList())

    var selectedStatusFilter by remember { mutableStateOf("ALL") }
    var selectedRoleFilter by remember { mutableStateOf("ALL") }

    val pendingCount = leaves.count { it.status == "PENDING" }
    val filtered = leaves.filter { lv ->
        (selectedStatusFilter == "ALL" || lv.status.equals(selectedStatusFilter, ignoreCase = true)) &&
        (selectedRoleFilter == "ALL" || lv.applicantType.equals(selectedRoleFilter, ignoreCase = true))
    }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Leave Verification (${leaves.size})", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("Verify Student & Teacher leave applications", fontSize = 11.sp, color = colors.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (pendingCount > 0) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
                    border = BorderStroke(1.dp, if (pendingCount > 0) Color(0xFFF59E0B) else Color(0xFF22C55E)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (pendingCount > 0) "⏳ $pendingCount Pending Leave Applications" else "✓ All Leave Requests Verified",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = if (pendingCount > 0) Color(0xFF92400E) else Color(0xFF166534)
                            )
                            Text(
                                text = "Students and Teachers submit leave from their portals for Admin verification.",
                                fontSize = 11.sp,
                                color = if (pendingCount > 0) Color(0xFF78350F) else Color(0xFF15803D)
                            )
                        }
                    }
                }
            }

            // Role Filter: ALL / STUDENT / STAFF
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "All Roles", "STUDENT" to "🎓 Students", "STAFF" to "👨‍🏫 Teachers").forEach { (roleKey, label) ->
                        Surface(
                            onClick = { selectedRoleFilter = roleKey },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selectedRoleFilter == roleKey) colors.brandPrimary else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (selectedRoleFilter == roleKey) colors.brandPrimary else colors.borderCard)
                        ) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (selectedRoleFilter == roleKey) Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }

            // Status Filter: ALL / PENDING / APPROVED / REJECTED
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "PENDING", "APPROVED", "REJECTED").forEach { st ->
                        Surface(
                            onClick = { selectedStatusFilter = st },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selectedStatusFilter == st) colors.brandPrimary.copy(alpha = 0.16f) else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (selectedStatusFilter == st) colors.brandPrimary else colors.borderCard)
                        ) {
                            Text(st, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (selectedStatusFilter == st) colors.brandPrimary else colors.textSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No leave applications in this category.", color = colors.textSecondary)
                    }
                }
            } else {
                items(filtered) { lv ->
                    val statusColor = when (lv.status) {
                        "APPROVED" -> colors.success
                        "REJECTED" -> colors.error
                        else -> Color(0xFFF59E0B)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(lv.applicantName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                                    Text(
                                        text = if (lv.applicantType.equals("STAFF", ignoreCase = true)) "👨‍🏫 Teacher / Staff" else "🎓 Student",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.brandPrimary
                                    )
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.15f)) {
                                    Text(lv.status, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("📅 Duration: " + lv.startDate + " to " + lv.endDate, fontSize = 12.sp, color = colors.brandPrimary, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Reason: " + lv.reason, fontSize = 12.sp, color = colors.textPrimary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (lv.status != "APPROVED") {
                                        Button(
                                            onClick = { scope.launch { run { val _ent = lv.copy(status = "APPROVED"); val _id = database.leaveDao().insertLeave(_ent); val _final = if (_id > 0L) _ent.copy(id = _id) else _ent; try { com.school.asn.core.firebase.FirestoreSyncService(database).pushLeaveRequest(schoolCode, _final) } catch (_: Exception) {}; _id } } },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.success, contentColor = Color.White),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) { Text("✓ Approve", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    }
                                    if (lv.status != "REJECTED") {
                                        Button(
                                            onClick = { scope.launch { run { val _ent = lv.copy(status = "REJECTED"); val _id = database.leaveDao().insertLeave(_ent); val _final = if (_id > 0L) _ent.copy(id = _id) else _ent; try { com.school.asn.core.firebase.FirestoreSyncService(database).pushLeaveRequest(schoolCode, _final) } catch (_: Exception) {}; _id } } },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = Color.White),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) { Text("✕ Reject", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                                TextButton(onClick = { scope.launch { run { val _ent = lv; database.leaveDao().deleteLeave(_ent); try { com.school.asn.core.firebase.FirestoreSyncService(database).deleteModuleRecord(schoolCode, "leave_requests", _ent.id) } catch (_: Exception) {} } } }) {
                                    Text("Delete", color = colors.error, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }

        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionBankScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val questions by database.questionBankDao().getQuestionsBySchool(schoolCode).collectAsState(initial = emptyList())
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())
    var showQbClassMenu by remember { mutableStateOf(false) }

    var showAddDialog by remember { mutableStateOf(false) }
    var selectedClassFilter by remember { mutableStateOf("ALL") }

    var gradeClass by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var chapter by remember { mutableStateOf("") }
    var questionText by remember { mutableStateOf("") }
    var answerKey by remember { mutableStateOf("") }
    var qType by remember { mutableStateOf("SHORT") }
    var attachmentUrl by remember { mutableStateOf("") }
    var attachmentType by remember { mutableStateOf("NONE") }
    var attachmentName by remember { mutableStateOf("") }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }

    val allSchools by database.schoolDao().getAllSchools().collectAsState(initial = emptyList())
    val currentSchoolName = allSchools.find { it.schoolCode == schoolCode }?.schoolName.orEmpty().ifBlank { "Admin" }
    var assignedByLabel by remember { mutableStateOf("$currentSchoolName (Admin)") }
    LaunchedEffect(schoolCode, currentSchoolName) {
        val sess = database.sessionDao().getActiveSession()
        assignedByLabel = if (sess != null && sess.role == "STAFF" && sess.staffId > 0L) {
            val tName = database.staffDao().getStaffById(sess.staffId)?.name ?: "Teacher"
            "$tName (Teacher)"
        } else {
            "$currentSchoolName (Admin)"
        }
    }

    val photoPickerLauncher = rememberPhotoPickerLauncher { base64 ->
        attachmentUrl = base64; attachmentType = "IMAGE"; attachmentName = "question_${getCurrentEpochMillis()}.jpg"
    }
    val cameraLauncher = rememberCameraCaptureLauncher { base64 ->
        attachmentUrl = base64; attachmentType = "IMAGE"; attachmentName = "camera_${getCurrentEpochMillis()}.jpg"
    }
    val pdfPickerLauncher = rememberPdfPickerLauncher { base64, fName ->
        attachmentUrl = base64; attachmentType = "PDF"; attachmentName = fName
    }

    val filtered = if (selectedClassFilter == "ALL") questions else questions.filter { it.gradeClass.equals(selectedClassFilter, ignoreCase = true) }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Study Material (" + questions.size + ")", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = colors.brandPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) { Text("+", fontSize = 28.sp) }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            if (filtered.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No study materials saved yet. Tap + to publish notes & materials.", color = colors.textSecondary)
                    }
                }
            } else {
                items(filtered) { q ->
                    var showAnswer by remember(q.id) { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Surface(shape = RoundedCornerShape(6.dp), color = colors.brandPrimary.copy(alpha = 0.15f)) {
                                    Text(q.gradeClass + " • " + q.subject, color = colors.brandPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
                                    Text(q.questionType, color = Color(0xFFB45309), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Topic: " + q.chapterTopic, fontSize = 12.sp, color = colors.textSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Q: " + q.questionText, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.textPrimary)

                            if (showAnswer && q.answerKey.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.bgCardHover,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Answer / Solution:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                        Text(q.answerKey, fontSize = 12.sp, color = colors.textPrimary)
                                    }
                                }
                            }

                            if (q.assignedBy.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(shape = RoundedCornerShape(6.dp), color = colors.brandPrimary.copy(alpha = 0.08f)) {
                                    Text("👤 Assigned by: " + q.assignedBy, color = colors.brandPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }

                            if (q.attachmentType == "IMAGE" && q.attachmentUrl.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val bmp = remember(q.attachmentUrl) { com.school.asn.core.utils.decodeBase64ToImageBitmap(q.attachmentUrl) }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Question Attachment",
                                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp)).clickable { fullScreenImage = q.attachmentUrl },
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            } else if (q.attachmentType == "PDF" && q.attachmentUrl.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { openPdfAttachment(q.attachmentUrl, q.attachmentName.ifBlank { "study_material.pdf" }) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary.copy(alpha = 0.12f), contentColor = colors.brandPrimary)
                                ) {
                                    Text("📄 View / Open PDF: " + q.attachmentName.ifBlank { "Document.pdf" }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { showAnswer = !showAnswer }) {
                                    Text(if (showAnswer) "Hide Solution" else "Show Solution", color = colors.brandPrimary, fontSize = 12.sp)
                                }
                                TextButton(onClick = { scope.launch { run { val _ent = q; database.questionBankDao().deleteQuestion(_ent); try { com.school.asn.core.firebase.FirestoreSyncService(database).deleteModuleRecord(schoolCode, "question_bank", _ent.id) } catch (_: Exception) {} } } }) {
                                    Text("Delete", color = colors.error, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }

                if (fullScreenImage != null) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { fullScreenImage = null }) {
                Surface(shape = RoundedCornerShape(16.dp), color = Color.Black) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val bmp = remember(fullScreenImage) { decodeBase64ToImageBitmap(fullScreenImage!!) }
                        if (bmp != null) {
                            androidx.compose.foundation.Image(
                                bitmap = bmp,
                                contentDescription = "Full Attachment",
                                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).clip(RoundedCornerShape(8.dp)),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { fullScreenImage = null },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                        ) {
                            Text("Close", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                containerColor = colors.bgCard,
                title = { Text("Publish Study Material", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box {
                            DropdownTriggerInput(
                                label = "Select Class",
                                value = if (gradeClass.isEmpty()) "SELECT CLASS" else gradeClass,
                                onClick = { showQbClassMenu = true }
                            )
                            DropdownMenu(expanded = showQbClassMenu, onDismissRequest = { showQbClassMenu = false }) {
                                val classList = if (batches.isEmpty()) listOf("Nursery", "LKG", "UKG", "Class 1", "Class 2", "Class 3", "Class 4") else batches.map { it.batchName }
                                classList.forEach { bName ->
                                    DropdownMenuItem(
                                        text = { Text(bName, fontWeight = FontWeight.SemiBold) },
                                        onClick = { gradeClass = bName; showQbClassMenu = false }
                                    )
                                }
                            }
                        }
                        SubjectDropdownSelector(
                            selectedClass = gradeClass,
                            selectedSubject = subject,
                            batches = batches,
                            onSubjectSelected = { subject = it }
                        )
                        CustomRoundedInput(value = chapter, onValueChange = { chapter = it }, placeholder = "Chapter / Topic")
                        CustomRoundedInput(value = questionText, onValueChange = { questionText = it }, placeholder = "Material Title / Chapter Topic (e.g. Chapter 4 Notes)")
                        CustomRoundedInput(value = answerKey, onValueChange = { answerKey = it }, placeholder = "Study Notes / Summary / Content details")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("SHORT", "MCQ", "ESSAY").forEach { tp ->
                                Surface(
                                    onClick = { qType = tp },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (qType == tp) colors.brandPrimary else colors.bgCardHover
                                ) {
                                    Text(tp, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (qType == tp) Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("📎 Attach Diagram / Worksheet / PDF (Optional)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = cameraLauncher, colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary), shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(2.dp)) {
                                Text("📷 Camera", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(onClick = photoPickerLauncher, colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary), shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(2.dp)) {
                                Text("🖼️ Photo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(onClick = pdfPickerLauncher, colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary), shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(2.dp)) {
                                Text("📄 PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (attachmentType != "NONE" && attachmentUrl.isNotBlank()) {
                            Surface(color = colors.brandPrimary.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("✓ " + (if (attachmentType == "PDF") "📄 " else "🖼️ ") + attachmentName.ifBlank { "Attached file" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.brandPrimary)
                                    Text("✕ Remove", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.error, modifier = Modifier.clickable { attachmentUrl = ""; attachmentType = "NONE"; attachmentName = "" })
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        onClick = {
                            if (questionText.isNotBlank() && gradeClass.isNotBlank()) {
                                scope.launch {
                                    run { val _ent = QuestionBankEntity(
                                            schoolCode = schoolCode,
                                            gradeClass = gradeClass.trim(),
                                            subject = subject.trim(),
                                            chapterTopic = chapter.trim(),
                                            questionText = questionText.trim(),
                                            answerKey = answerKey.trim(),
                                            questionType = "NOTES",
                                            attachmentUrl = attachmentUrl,
                                            attachmentType = attachmentType,
                                            attachmentName = attachmentName,
                                            assignedBy = assignedByLabel,
                                            createdAt = getCurrentEpochMillis()
                                        ); val _id = database.questionBankDao().insertQuestion(_ent); val _final = if (_id > 0L) _ent.copy(id = _id) else _ent; try { com.school.asn.core.firebase.FirestoreSyncService(database).pushQuestion(schoolCode, _final) } catch (_: Exception) {}; _id }
                                    questionText = ""
                                    answerKey = ""
                                    chapter = ""
                                    subject = ""
                                    attachmentUrl = ""; attachmentType = "NONE"; attachmentName = ""
                                    showAddDialog = false
                                }
                            }
                        }
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val timetables by database.timetableDao().getTimetableBySchool(schoolCode).collectAsState(initial = emptyList())
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())

    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    var selectedDay by remember { mutableStateOf("Monday") }
    var selectedClassFilter by remember { mutableStateOf("ALL") }

    var showAddDialog by remember { mutableStateOf(false) }
    var showClassMenu by remember { mutableStateOf(false) }
    var showDayMenu by remember { mutableStateOf(false) }

    var gradeClass by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableStateOf("Monday") }
    var periodNoText by remember { mutableStateOf("1") }
    var timeSlot by remember { mutableStateOf("09:00 AM - 09:45 AM") }
    var subject by remember { mutableStateOf("") }
    var teacherName by remember { mutableStateOf("") }

    val filtered = timetables.filter { tt ->
        tt.dayOfWeek.equals(selectedDay, ignoreCase = true) &&
        (selectedClassFilter == "ALL" || tt.gradeClass.equals(selectedClassFilter, ignoreCase = true))
    }.sortedBy { it.periodNo }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Class Timetable (${timetables.size})", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("Manage daily class & period schedules", fontSize = 11.sp, color = colors.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    dayOfWeek = selectedDay
                    val nextPeriod = timetables.count {
                        it.dayOfWeek.equals(selectedDay, ignoreCase = true) &&
                        (selectedClassFilter == "ALL" || it.gradeClass.equals(selectedClassFilter, ignoreCase = true))
                    } + 1
                    periodNoText = nextPeriod.toString()
                    showAddDialog = true
                },
                containerColor = colors.brandPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) { Text("+", fontSize = 28.sp) }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(days) { day ->
                        val active = selectedDay.equals(day, ignoreCase = true)
                        Surface(
                            onClick = { selectedDay = day },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) colors.brandPrimary else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (active) colors.brandPrimary else colors.borderCard)
                        ) {
                            Text(
                                text = day.take(3),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (batches.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            val active = selectedClassFilter == "ALL"
                            Surface(
                                onClick = { selectedClassFilter = "ALL" },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.brandPrimary.copy(alpha = 0.16f) else colors.bgCardHover,
                                border = BorderStroke(1.dp, if (active) colors.brandPrimary else colors.borderCard)
                            ) {
                                Text("All Classes", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) colors.brandPrimary else colors.textSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                        items(batches) { b ->
                            val active = selectedClassFilter.equals(b.batchName, ignoreCase = true)
                            Surface(
                                onClick = { selectedClassFilter = b.batchName },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.brandPrimary.copy(alpha = 0.16f) else colors.bgCardHover,
                                border = BorderStroke(1.dp, if (active) colors.brandPrimary else colors.borderCard)
                            ) {
                                Text(b.batchName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) colors.brandPrimary else colors.textSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No periods scheduled for $selectedDay. Tap + to add.", color = colors.textSecondary)
                    }
                }
            } else {
                items(filtered) { tt ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = colors.brandPrimary.copy(alpha = 0.15f)) {
                                        Text("Period ${tt.periodNo}", color = colors.brandPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                    }
                                    if (tt.gradeClass.isNotBlank()) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
                                            Text(tt.gradeClass, color = Color(0xFFB45309), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                        }
                                    }
                                }
                                Text(tt.timeSlot, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(tt.subject, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Teacher: ${tt.teacherName.ifBlank { "TBA" }}",
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                                TextButton(onClick = {
                                    scope.launch {
                                        database.timetableDao().deleteTimetable(tt)
                                        try {
                                            com.school.asn.core.firebase.FirestoreSyncService(database)
                                                .deleteModuleRecord(schoolCode, "timetables", tt.id)
                                        } catch (_: Exception) {}
                                    }
                                }) {
                                    Text("Delete", color = colors.error, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }

        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                containerColor = colors.bgCard,
                title = { Text("Add Timetable Period", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box {
                            DropdownTriggerInput(
                                label = "Day of Week",
                                value = dayOfWeek,
                                onClick = { showDayMenu = true }
                            )
                            DropdownMenu(expanded = showDayMenu, onDismissRequest = { showDayMenu = false }) {
                                days.forEach { d ->
                                    DropdownMenuItem(
                                        text = { Text(d, fontWeight = FontWeight.SemiBold) },
                                        onClick = { dayOfWeek = d; showDayMenu = false }
                                    )
                                }
                            }
                        }
                        Box {
                            DropdownTriggerInput(
                                label = "Select Class",
                                value = if (gradeClass.isEmpty()) "SELECT CLASS" else gradeClass,
                                onClick = { showClassMenu = true }
                            )
                            DropdownMenu(expanded = showClassMenu, onDismissRequest = { showClassMenu = false }) {
                                val classList = if (batches.isEmpty()) {
                                    listOf("Nursery", "LKG", "UKG", "Class 1", "Class 2", "Class 3", "Class 4")
                                } else {
                                    batches.map { it.batchName }
                                }
                                classList.forEach { bName ->
                                    DropdownMenuItem(
                                        text = { Text(bName, fontWeight = FontWeight.SemiBold) },
                                        onClick = { gradeClass = bName; showClassMenu = false }
                                    )
                                }
                            }
                        }
                        SubjectDropdownSelector(
                            selectedClass = gradeClass,
                            selectedSubject = subject,
                            batches = batches,
                            onSubjectSelected = { subject = it }
                        )
                        CustomRoundedInput(value = periodNoText, onValueChange = { periodNoText = it }, placeholder = "Period Number (e.g. 1)")
                        CustomRoundedInput(value = timeSlot, onValueChange = { timeSlot = it }, placeholder = "Time Slot (e.g. 09:00 AM - 09:45 AM)")
                        CustomRoundedInput(value = teacherName, onValueChange = { teacherName = it }, placeholder = "Teacher Name")
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        onClick = {
                            if (subject.isNotBlank() && gradeClass.isNotBlank()) {
                                scope.launch {
                                    val ent = TimetableEntity(
                                        schoolCode = schoolCode,
                                        gradeClass = gradeClass.trim(),
                                        dayOfWeek = dayOfWeek,
                                        periodNo = periodNoText.trim().toIntOrNull() ?: 1,
                                        timeSlot = timeSlot.trim().ifBlank { "09:00 AM - 09:45 AM" },
                                        subject = subject.trim(),
                                        teacherName = teacherName.trim()
                                    )
                                    val newId = database.timetableDao().insertTimetable(ent)
                                    val finalEnt = if (newId > 0L) ent.copy(id = newId) else ent
                                    try {
                                        com.school.asn.core.firebase.FirestoreSyncService(database)
                                            .pushTimetable(schoolCode, finalEnt)
                                    } catch (_: Exception) {}
                                    selectedDay = dayOfWeek
                                    subject = ""
                                    teacherName = ""
                                    showAddDialog = false
                                }
                            }
                        }
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineClassesScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val onlineClasses by database.onlineClassDao().getOnlineClassesBySchool(schoolCode).collectAsState(initial = emptyList())
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())

    var selectedClassFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showClassMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    var gradeClass by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var meetingUrl by remember { mutableStateOf("") }
    var classDate by remember { mutableStateOf(getSystemCurrentDate()) }
    var classTime by remember { mutableStateOf("10:00 AM") }

    val filtered = if (selectedClassFilter == "ALL") {
        onlineClasses
    } else {
        onlineClasses.filter { it.gradeClass.equals(selectedClassFilter, ignoreCase = true) }
    }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Online Classes (${onlineClasses.size})", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("Schedule & share live class meeting links", fontSize = 11.sp, color = colors.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = colors.brandPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) { Text("+", fontSize = 28.sp) }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            if (batches.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            val active = selectedClassFilter == "ALL"
                            Surface(
                                onClick = { selectedClassFilter = "ALL" },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.brandPrimary else colors.bgCardHover,
                                border = BorderStroke(1.dp, if (active) colors.brandPrimary else colors.borderCard)
                            ) {
                                Text("All Classes", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                        items(batches) { b ->
                            val active = selectedClassFilter.equals(b.batchName, ignoreCase = true)
                            Surface(
                                onClick = { selectedClassFilter = b.batchName },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.brandPrimary else colors.bgCardHover,
                                border = BorderStroke(1.dp, if (active) colors.brandPrimary else colors.borderCard)
                            ) {
                                Text(b.batchName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No online classes scheduled yet. Tap + to schedule.", color = colors.textSecondary)
                    }
                }
            } else {
                items(filtered) { oc ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = colors.brandPrimary.copy(alpha = 0.15f)) {
                                    Text("${oc.gradeClass} • ${oc.subject}", color = colors.brandPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                }
                                Text("📅 ${oc.classDate} • ${oc.classTime}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(oc.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                            if (oc.meetingUrl.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(oc.meetingUrl, fontSize = 11.sp, color = colors.brandPrimary)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (oc.meetingUrl.isNotBlank()) {
                                    Button(
                                        onClick = {
                                            try {
                                                val url = if (oc.meetingUrl.startsWith("http://") || oc.meetingUrl.startsWith("https://")) {
                                                    oc.meetingUrl
                                                } else {
                                                    "https://${oc.meetingUrl}"
                                                }
                                                uriHandler.openUri(url)
                                            } catch (_: Exception) {}
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("Join Live Class", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        database.onlineClassDao().deleteOnlineClass(oc)
                                        try {
                                            com.school.asn.core.firebase.FirestoreSyncService(database)
                                                .deleteModuleRecord(schoolCode, "online_classes", oc.id)
                                        } catch (_: Exception) {}
                                    }
                                }) {
                                    Text("Delete", color = colors.error, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }

        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                containerColor = colors.bgCard,
                title = { Text("Schedule Online Class", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box {
                            DropdownTriggerInput(
                                label = "Select Class",
                                value = if (gradeClass.isEmpty()) "SELECT CLASS" else gradeClass,
                                onClick = { showClassMenu = true }
                            )
                            DropdownMenu(expanded = showClassMenu, onDismissRequest = { showClassMenu = false }) {
                                val classList = if (batches.isEmpty()) {
                                    listOf("Nursery", "LKG", "UKG", "Class 1", "Class 2", "Class 3", "Class 4")
                                } else {
                                    batches.map { it.batchName }
                                }
                                classList.forEach { bName ->
                                    DropdownMenuItem(
                                        text = { Text(bName, fontWeight = FontWeight.SemiBold) },
                                        onClick = { gradeClass = bName; showClassMenu = false }
                                    )
                                }
                            }
                        }
                        SubjectDropdownSelector(
                            selectedClass = gradeClass,
                            selectedSubject = subject,
                            batches = batches,
                            onSubjectSelected = { subject = it }
                        )
                        CustomRoundedInput(value = title, onValueChange = { title = it }, placeholder = "Class Topic / Title")
                        DropdownTriggerInput(
                            label = "Class Date",
                            value = classDate,
                            onClick = { showDatePicker = true }
                        )
                        CustomRoundedInput(value = classTime, onValueChange = { classTime = it }, placeholder = "Class Time (e.g. 10:00 AM)")
                        CustomRoundedInput(value = meetingUrl, onValueChange = { meetingUrl = it }, placeholder = "Meeting URL (Google Meet / Zoom)")
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        onClick = {
                            if (title.isNotBlank() && gradeClass.isNotBlank()) {
                                scope.launch {
                                    val ent = OnlineClassEntity(
                                        schoolCode = schoolCode,
                                        gradeClass = gradeClass.trim(),
                                        subject = subject.trim(),
                                        title = title.trim(),
                                        meetingUrl = meetingUrl.trim(),
                                        classDate = classDate.trim(),
                                        classTime = classTime.trim().ifBlank { "10:00 AM" }
                                    )
                                    val newId = database.onlineClassDao().insertOnlineClass(ent)
                                    val finalEnt = if (newId > 0L) ent.copy(id = newId) else ent
                                    try {
                                        com.school.asn.core.firebase.FirestoreSyncService(database)
                                            .pushOnlineClass(schoolCode, finalEnt)
                                    } catch (_: Exception) {}
                                    title = ""
                                    subject = ""
                                    meetingUrl = ""
                                    showAddDialog = false
                                }
                            }
                        }
                    ) { Text("Schedule") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }

        if (showDatePicker) {
            ModernDatePickerDialog(
                currentDate = classDate,
                onDateSelected = { classDate = it },
                onDismiss = { showDatePicker = false }
            )
        }
    }
}
