package com.school.asn.presentation.screens
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.school.asn.core.utils.generateAndOpenMarksheetPdf
import com.school.asn.core.utils.generateAndOpenClassMarksheetsPdf
import androidx.compose.ui.window.Dialog

import com.school.asn.core.utils.getCurrentEpochMillis
import androidx.compose.ui.draw.clip
import com.school.asn.core.firebase.FirestoreSyncService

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
import com.school.asn.core.utils.getSystemCurrentDate
import com.school.asn.core.utils.rememberPhotoPickerLauncher
import com.school.asn.core.utils.rememberCameraCaptureLauncher
import com.school.asn.core.utils.rememberPdfPickerLauncher
import com.school.asn.core.utils.openPdfAttachment
import com.school.asn.core.utils.decodeBase64ToImageBitmap
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.*
import com.school.asn.presentation.theme.LocalSchoolColors
import kotlinx.coroutines.launch

// 1. EXAMS & MARKS SCREEN (MANUAL COMPONENTS, PUBLISH RESULTS, APPROVE & BI-FOLD PDF)
private class CustomCompUi(
    initialName: String = "",
    initialMaxMarks: String = ""
) {
    var name by mutableStateOf(initialName)
    var maxMarks by mutableStateOf(initialMaxMarks)
}

private class SubjectConfigUi(
    initialName: String
) {
    var name by mutableStateOf(initialName)
    val customComponents = mutableStateListOf<CustomCompUi>()

    val fullMarks: Int
        get() = customComponents.sumOf { it.maxMarks.toIntOrNull() ?: 0 }
}

private class PublishCompUi(
    val name: String,
    val maxMarks: Int,
    initialObtained: String = "0",
    val position: Int = 0
) {
    var obtained by mutableStateOf(initialObtained)
}

private class PublishRowUi(
    val subjectName: String,
    val fullMarks: Int
) {
    val components = mutableStateListOf<PublishCompUi>()

    val totalObtained: Int
        get() = components.sumOf { (it.obtained.toIntOrNull() ?: 0).coerceIn(0, it.maxMarks) }

    val grade: String
        get() {
            val pct = if (fullMarks > 0) (totalObtained.toDouble() / fullMarks * 100.0) else 0.0
            return when {
                pct >= 90 -> "AA"
                pct >= 80 -> "A+"
                pct >= 70 -> "A"
                pct >= 60 -> "B+"
                pct >= 50 -> "B"
                pct >= 35 -> "C"
                pct >= 25 -> "D"
                else -> "F"
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamsScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val sysDate = remember { getSystemCurrentDate() }

    val examDefs by database.examDao().getExamDefinitionsBySchool(schoolCode).collectAsState(initial = emptyList())
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())
    val students by database.studentDao().getStudentsBySchool(schoolCode).collectAsState(initial = emptyList())
    val pendingMarks by database.examDao().getPendingMarksheetsFlow(schoolCode).collectAsState(initial = emptyList())
    val allSchools by database.schoolDao().getAllSchools().collectAsState(initial = emptyList())
    val currentSchool = remember(allSchools, schoolCode) { allSchools.find { it.schoolCode.equals(schoolCode, ignoreCase = true) } }

    var activeSessionRole by remember { mutableStateOf("ADMIN") }
    var activeTeacherName by remember { mutableStateOf("Admin") }
    LaunchedEffect(Unit) {
        val sess = database.sessionDao().getActiveSession()
        if (sess != null) {
            activeSessionRole = sess.role
            if (sess.role == "STAFF" && sess.staffId > 0L) {
                activeTeacherName = database.staffDao().getStaffById(sess.staffId)?.name ?: "Teacher"
            }
        }
    }

    var selectedTab by remember { mutableStateOf(0) } // 0: Set Exams, 1: Publish Marks, 2: Approve Marks
    var statusBanner by remember { mutableStateOf("") }
    var isErrorBanner by remember { mutableStateOf(false) }

    // --- TAB 0 STATE: SET EXAMS ---
    var editingExam by remember { mutableStateOf<ExamDefinitionEntity?>(null) }
    var examToDelete by remember { mutableStateOf<ExamDefinitionEntity?>(null) }
    var examTitle by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf("") }
    var examDate by remember { mutableStateOf(sysDate.formatted) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showClassMenu by remember { mutableStateOf(false) }
    val subjectConfigs = remember { mutableStateListOf<SubjectConfigUi>() }

    fun loadClassSubjects(clsName: String) {
        val b = batches.find { it.batchName.equals(clsName, ignoreCase = true) }
        val names = b?.subjects?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        subjectConfigs.clear()
        if (names.isNotEmpty()) {
            names.forEach { subjectConfigs.add(SubjectConfigUi(initialName = it)) }
        } else {
            listOf("Bengali", "English", "Mathematics", "General Science", "History", "Geography").forEach {
                subjectConfigs.add(SubjectConfigUi(initialName = it))
            }
        }
    }

    LaunchedEffect(batches) {
        if (selectedClass.isBlank() && batches.isNotEmpty()) {
            selectedClass = batches.first().batchName
            loadClassSubjects(selectedClass)
        }
    }

    // --- TAB 1 STATE: PUBLISH MARKS ---
    var selectedExamForMarks by remember { mutableStateOf<ExamDefinitionEntity?>(null) }
    var showExamDropdown by remember { mutableStateOf(false) }
    var currentStudentIndex by remember { mutableStateOf(0) }
    var showStudentDropdown by remember { mutableStateOf(false) }
    var marksReloadTrigger by remember { mutableStateOf(0) }
    val publishRows = remember { mutableStateListOf<PublishRowUi>() }

    val classStudents = remember(students, selectedExamForMarks) {
        val target = selectedExamForMarks?.targetClass ?: return@remember emptyList()
        students.filter { it.gradeClass.equals(target, ignoreCase = true) }
    }

    LaunchedEffect(examDefs) {
        if (examDefs.isEmpty()) {
            selectedExamForMarks = null
        } else if (selectedExamForMarks == null || examDefs.none { it.id == selectedExamForMarks?.id }) {
            selectedExamForMarks = examDefs.first()
        } else {
            selectedExamForMarks = examDefs.find { it.id == selectedExamForMarks?.id }
        }
    }

    LaunchedEffect(selectedExamForMarks, currentStudentIndex, classStudents, marksReloadTrigger) {
        val ex = selectedExamForMarks ?: run {
            publishRows.clear()
            return@LaunchedEffect
        }
        val subs = database.examDao().getSubjectsForExam(ex.id)
        val st = classStudents.getOrNull(currentStudentIndex)
        publishRows.clear()
        for (s in subs) {
            val comps = database.examDao().getExamSubjectComponents(s.id)
            val existing = if (st != null) {
                database.examDao().getExistingExamResult(schoolCode, st.id, ex.examName, ex.academicYear, s.subjectName)
            } else null
            val savedComps = if (existing != null) database.examDao().getExamResultComponents(existing.id) else emptyList()

            val row = PublishRowUi(
                subjectName = s.subjectName,
                fullMarks = s.fullMarks
            )
            if (comps.isNotEmpty()) {
                comps.forEachIndexed { idx, c ->
                    val sc = savedComps.find { it.componentName.equals(c.componentName, ignoreCase = true) }
                    row.components.add(
                        PublishCompUi(
                            name = c.componentName,
                            maxMarks = c.maxMarks,
                            initialObtained = (sc?.obtainedMarks ?: 0).toString(),
                            position = idx
                        )
                    )
                }
            } else {
                // Backward-compatibility fallback for any older legacy exam
                if (s.hasWritten && s.maxWritten > 0) {
                    row.components.add(PublishCompUi("Written", s.maxWritten, (existing?.writtenMarks ?: 0).toString(), 0))
                }
                if (s.hasOral && s.maxOral > 0) {
                    row.components.add(PublishCompUi("Oral", s.maxOral, (existing?.oralMarks ?: 0).toString(), 1))
                }
                if (s.hasPractical && s.maxPractical > 0) {
                    row.components.add(PublishCompUi("Practical", s.maxPractical, (existing?.practicalMarks ?: 0).toString(), 2))
                }
            }
            publishRows.add(row)
        }
    }

    suspend fun saveCurrentStudentResult() {
        val ex = selectedExamForMarks ?: return
        val st = classStudents.getOrNull(currentStudentIndex) ?: return
        val dao = database.examDao()
        val approval = if (activeSessionRole == "ADMIN") "APPROVED" else "PENDING"

        for (row in publishRows) {
            val existing = dao.getExistingExamResult(schoolCode, st.id, ex.examName, ex.academicYear, row.subjectName)

            val entity = ExamResultEntity(
                id = existing?.id ?: 0L,
                schoolCode = schoolCode,
                studentId = st.id,
                examName = ex.examName,
                academicYear = ex.academicYear,
                subjectName = row.subjectName,
                fullMarks = row.fullMarks,
                writtenMarks = 0,
                oralMarks = 0,
                practicalMarks = 0,
                grade = row.grade,
                submittedByTeacher = activeTeacherName,
                approvalStatus = if (activeSessionRole == "ADMIN") "APPROVED" else (existing?.approvalStatus ?: approval)
            )
            val resId = if (existing != null) {
                dao.updateExamResult(entity)
                existing.id
            } else {
                dao.insertExamResult(entity)
            }
            dao.deleteExamResultComponents(resId)
            val compEntities = row.components.mapIndexed { idx, c ->
                ExamResultComponentEntity(
                    examResultId = resId,
                    componentName = c.name,
                    maxMarks = c.maxMarks,
                    obtainedMarks = (c.obtained.toIntOrNull() ?: 0).coerceIn(0, c.maxMarks),
                    position = idx
                )
            }
            if (compEntities.isNotEmpty()) dao.insertExamResultComponents(compEntities)
            try {
                FirestoreSyncService(database).pushExamResult(schoolCode, resId)
            } catch (_: Exception) {}
        }
    }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Examinations & Marksheets", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            // Top Mode Tabs
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = if (activeSessionRole == "ADMIN") {
                    listOf("📋 Set Exams", "✍️ Publish Marks", "✅ Approve (${pendingMarks.size})")
                } else {
                    listOf("📋 Set Exams", "✍️ Enter Marks")
                }
                tabs.forEachIndexed { idx, label ->
                    val sel = selectedTab == idx
                    Surface(
                        onClick = {
                            selectedTab = idx
                            statusBanner = ""
                            isErrorBanner = false
                            if (idx == 1) marksReloadTrigger++
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) Color(0xFF0F3D6E) else colors.bgCard,
                        border = BorderStroke(1.dp, if (sel) Color(0xFF0F3D6E) else colors.borderCard),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)) {
                            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else colors.textPrimary, maxLines = 1)
                        }
                    }
                }
            }

            if (statusBanner.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isErrorBanner) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Text(
                        text = statusBanner,
                        color = if (isErrorBanner) Color(0xFFDC2626) else Color(0xFF166534),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // =====================================================
            // TAB 0: SET & CONFIGURE EXAMS (MANUAL COMPONENTS ONLY)
            // =====================================================
            if (selectedTab == 0) {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = colors.bgCard, border = BorderStroke(1.dp, colors.borderCard), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (editingExam != null) "Edit Exam: ${editingExam!!.examName}" else "Configure New Exam",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color(0xFF0F3D6E)
                                    )
                                    if (editingExam != null) {
                                        TextButton(onClick = {
                                            editingExam = null
                                            examTitle = ""
                                            if (selectedClass.isNotBlank()) loadClassSubjects(selectedClass)
                                            statusBanner = ""
                                            isErrorBanner = false
                                        }) {
                                            Text("✕ Cancel Edit", color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                Box {
                                    DropdownTriggerInput(
                                        label = "Target Class",
                                        value = selectedClass.ifBlank { "Select Class" },
                                        onClick = { showClassMenu = true }
                                    )
                                    DropdownMenu(expanded = showClassMenu, onDismissRequest = { showClassMenu = false }) {
                                        val opts = if (batches.isEmpty()) listOf("Nursery", "LKG", "UKG", "Class 1", "Class 2", "Class 3", "Class 4", "Class 5") else batches.map { it.batchName }
                                        opts.forEach { bName ->
                                            DropdownMenuItem(text = { Text(bName) }, onClick = {
                                                selectedClass = bName
                                                if (editingExam == null) loadClassSubjects(bName)
                                                showClassMenu = false
                                            })
                                        }
                                    }
                                }

                                CustomRoundedInput(value = examTitle, onValueChange = { examTitle = it }, placeholder = "Exam Name (e.g. 1st Summative Evaluation)")

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.inputBg,
                                    border = BorderStroke(1.dp, colors.inputBorder),
                                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }
                                ) {
                                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Exam Date: $examDate", fontSize = 13.sp, color = colors.textPrimary)
                                        Text("📅", fontSize = 16.sp)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Subjects & Manual Components", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.textPrimary)
                                    TextButton(onClick = { subjectConfigs.add(SubjectConfigUi(initialName = "")) }) {
                                        Text("+ Add Subject", fontWeight = FontWeight.Bold, color = Color(0xFF0F3D6E))
                                    }
                                }

                                subjectConfigs.forEachIndexed { sIdx, sub ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF8FAFC), border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedTextField(
                                                    value = sub.name,
                                                    onValueChange = { sub.name = it },
                                                    label = { Text("Subject Name") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFEFF6FF)) {
                                                    Text("Full: ${sub.fullMarks}", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF0F3D6E), modifier = Modifier.padding(8.dp))
                                                }
                                                IconButton(onClick = { subjectConfigs.removeAt(sIdx) }) {
                                                    Text("🗑", fontSize = 16.sp)
                                                }
                                            }

                                            if (sub.customComponents.isEmpty()) {
                                                Text(
                                                    "No components added yet. Tap '+ Add Component' below to add Written, Oral, Project, etc.",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF64748B)
                                                )
                                            }

                                            // Manual Components List (Editable Name, Editable Max Marks, Delete Button)
                                            sub.customComponents.forEachIndexed { cIdx, comp ->
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedTextField(
                                                        value = comp.name,
                                                        onValueChange = { comp.name = it },
                                                        label = { Text("Component ${cIdx + 1}") },
                                                        placeholder = { Text("e.g. Written / Oral") },
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    OutlinedTextField(
                                                        value = comp.maxMarks,
                                                        onValueChange = { comp.maxMarks = it.filter { ch -> ch.isDigit() } },
                                                        label = { Text("Max") },
                                                        placeholder = { Text("100") },
                                                        singleLine = true,
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                        modifier = Modifier.width(74.dp)
                                                    )
                                                    Surface(
                                                        onClick = { sub.customComponents.removeAt(cIdx) },
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = Color(0xFFFEE2E2),
                                                        modifier = Modifier.size(36.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text("✕", color = Color(0xFFDC2626), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    onClick = { sub.customComponents.add(CustomCompUi("", "")) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color(0xFF2563EB).copy(alpha = 0.12f)
                                                ) {
                                                    Text(
                                                        "+ Add Component",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF2563EB),
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                    )
                                                }

                                                if (sub.customComponents.isNotEmpty() && subjectConfigs.size > 1) {
                                                    TextButton(
                                                        onClick = {
                                                            val template = sub.customComponents.map { it.name to it.maxMarks }
                                                            subjectConfigs.forEachIndexed { idx, other ->
                                                                if (idx != sIdx) {
                                                                    other.customComponents.clear()
                                                                    template.forEach { (n, m) ->
                                                                        other.customComponents.add(CustomCompUi(n, m))
                                                                    }
                                                                }
                                                            }
                                                            isErrorBanner = false
                                                            statusBanner = "✓ Copied components from ${sub.name.ifBlank { "subject" }} to all subjects!"
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("📋 Copy to All Subjects", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF059669))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (examTitle.isBlank() || selectedClass.isBlank()) {
                                            isErrorBanner = true
                                            statusBanner = "Please enter Exam Name and select Target Class."
                                            return@Button
                                        }
                                        val validSubjects = subjectConfigs.filter { it.name.isNotBlank() }
                                        if (validSubjects.isEmpty()) {
                                            isErrorBanner = true
                                            statusBanner = "Please add at least one subject."
                                            return@Button
                                        }
                                        val invalidSub = validSubjects.find { sub ->
                                            sub.customComponents.none { it.name.isNotBlank() && (it.maxMarks.toIntOrNull() ?: 0) > 0 }
                                        }
                                        if (invalidSub != null) {
                                            isErrorBanner = true
                                            statusBanner = "Please add at least one component with max marks for '${invalidSub.name}'."
                                            return@Button
                                        }

                                        scope.launch {
                                            val dao = database.examDao()
                                            val old = editingExam
                                            val examId = if (old != null) {
                                                dao.updateExamDefinition(
                                                    old.copy(
                                                        examName = examTitle.trim(),
                                                        targetClass = selectedClass,
                                                        examDate = examDate
                                                    )
                                                )
                                                dao.deleteComponentsForExam(old.id)
                                                dao.deleteExamSubjects(old.id)
                                                old.id
                                            } else {
                                                dao.insertExamDefinition(
                                                    ExamDefinitionEntity(
                                                        schoolCode = schoolCode,
                                                        examName = examTitle.trim(),
                                                        targetClass = selectedClass,
                                                        examDate = examDate,
                                                        academicYear = sysDate.year
                                                    )
                                                )
                                            }

                                            val subEntities = validSubjects.map {
                                                ExamSubjectEntity(
                                                    examId = examId,
                                                    subjectName = it.name.trim(),
                                                    fullMarks = it.fullMarks,
                                                    hasWritten = false,
                                                    maxWritten = 0,
                                                    hasOral = false,
                                                    maxOral = 0,
                                                    hasPractical = false,
                                                    maxPractical = 0
                                                )
                                            }
                                            val subIds = dao.insertExamSubjects(subEntities)
                                            val compEntities = mutableListOf<ExamSubjectComponentEntity>()
                                            validSubjects.forEachIndexed { i, sc ->
                                                val sid = subIds.getOrNull(i) ?: return@forEachIndexed
                                                sc.customComponents
                                                    .filter { it.name.isNotBlank() && (it.maxMarks.toIntOrNull() ?: 0) > 0 }
                                                    .forEachIndexed { pos, c ->
                                                        compEntities.add(
                                                            ExamSubjectComponentEntity(
                                                                examSubjectId = sid,
                                                                componentName = c.name.trim(),
                                                                maxMarks = c.maxMarks.toIntOrNull() ?: 0,
                                                                position = pos
                                                            )
                                                        )
                                                    }
                                            }
                                            if (compEntities.isNotEmpty()) {
                                                dao.insertExamSubjectComponents(compEntities)
                                            }

                                            try {
                                                FirestoreSyncService(database).pushExamDefinition(schoolCode, examId)
                                            } catch (_: Exception) {}

                                            val wasEditing = old != null
                                            editingExam = null
                                            examTitle = ""
                                            loadClassSubjects(selectedClass)
                                            marksReloadTrigger++
                                            isErrorBanner = false
                                            statusBanner = if (wasEditing) "✓ Exam updated & synced for $selectedClass!" else "✓ Exam configuration saved & synced for $selectedClass!"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F3D6E)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(if (editingExam != null) "Update Exam Configuration" else "Save Exam Configuration", fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }

                    item { Text("Configured Exams (${examDefs.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.textPrimary) }

                    items(examDefs, key = { it.id }) { ex ->
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.bgCard, border = BorderStroke(1.dp, colors.borderCard), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${ex.examName} (${ex.targetClass})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F3D6E))
                                    Text("Date: ${ex.examDate} • Session ${ex.academicYear}", fontSize = 12.sp, color = colors.textSecondary)
                                }
                                Row {
                                    TextButton(onClick = {
                                        scope.launch {
                                            editingExam = ex
                                            examTitle = ex.examName
                                            selectedClass = ex.targetClass
                                            examDate = ex.examDate
                                            val subs = database.examDao().getSubjectsForExam(ex.id)
                                            subjectConfigs.clear()
                                            for (s in subs) {
                                                val comps = database.examDao().getExamSubjectComponents(s.id)
                                                val ui = SubjectConfigUi(initialName = s.subjectName)
                                                if (comps.isNotEmpty()) {
                                                    comps.forEach {
                                                        ui.customComponents.add(CustomCompUi(it.componentName, it.maxMarks.toString()))
                                                    }
                                                } else {
                                                    // Convert any legacy pre-set fields into editable manual components
                                                    if (s.hasWritten && s.maxWritten > 0) ui.customComponents.add(CustomCompUi("Written", s.maxWritten.toString()))
                                                    if (s.hasOral && s.maxOral > 0) ui.customComponents.add(CustomCompUi("Oral", s.maxOral.toString()))
                                                    if (s.hasPractical && s.maxPractical > 0) ui.customComponents.add(CustomCompUi("Practical", s.maxPractical.toString()))
                                                }
                                                subjectConfigs.add(ui)
                                            }
                                            isErrorBanner = false
                                            statusBanner = "✏️ Editing ${ex.examName} (${ex.targetClass}) — add/remove components & tap Update"
                                        }
                                    }) { Text("Edit", fontWeight = FontWeight.Bold) }
                                    TextButton(onClick = { examToDelete = ex }) { Text("Delete", color = Color.Red) }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(20.dp)) }
                }
            }

            // =====================================================
            // TAB 1: ENTER MARKS & PUBLISH BI-FOLD REPORT CARDS
            // =====================================================
            if (selectedTab == 1) {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = colors.bgCard, border = BorderStroke(1.dp, colors.borderCard), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box {
                                    DropdownTriggerInput(
                                        label = "1. Select Configured Exam",
                                        value = selectedExamForMarks?.let { "${it.examName} (${it.targetClass})" } ?: "No exams configured yet",
                                        onClick = { showExamDropdown = true }
                                    )
                                    DropdownMenu(expanded = showExamDropdown, onDismissRequest = { showExamDropdown = false }) {
                                        examDefs.forEach { ex ->
                                            DropdownMenuItem(text = { Text("${ex.examName} (${ex.targetClass})") }, onClick = {
                                                selectedExamForMarks = ex
                                                currentStudentIndex = 0
                                                showExamDropdown = false
                                            })
                                        }
                                    }
                                }

                                Box {
                                    val st = classStudents.getOrNull(currentStudentIndex)
                                    DropdownTriggerInput(
                                        label = "2. Select Student (${classStudents.size} in class)",
                                        value = st?.let { "${it.name} (Roll ${it.rollNo})" } ?: "No students in this class",
                                        onClick = { showStudentDropdown = true }
                                    )
                                    DropdownMenu(expanded = showStudentDropdown, onDismissRequest = { showStudentDropdown = false }) {
                                        classStudents.forEachIndexed { idx, s ->
                                            DropdownMenuItem(text = { Text("${s.name} (Roll ${s.rollNo})") }, onClick = {
                                                currentStudentIndex = idx
                                                showStudentDropdown = false
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(publishRows) { row ->
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.bgCard, border = BorderStroke(1.dp, colors.borderCard), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${row.subjectName} (Full: ${row.fullMarks})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F3D6E))
                                    Surface(shape = RoundedCornerShape(8.dp), color = if (row.grade == "F") Color(0xFFFEE2E2) else Color(0xFFDCFCE7)) {
                                        Text(
                                            "Grade: ${row.grade} (${row.totalObtained}/${row.fullMarks})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (row.grade == "F") Color(0xFFDC2626) else Color(0xFF16A34A),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                row.components.forEach { comp ->
                                    OutlinedTextField(
                                        value = comp.obtained,
                                        onValueChange = { comp.obtained = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("${comp.name} (Max: ${comp.maxMarks})") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    if (classStudents.isNotEmpty() && publishRows.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                saveCurrentStudentResult()
                                                marksReloadTrigger++
                                                isErrorBanner = false
                                                statusBanner = if (activeSessionRole == "ADMIN") "✓ Marks Saved & Approved!" else "✓ Marks Submitted for Admin Approval!"
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F3D6E)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) { Text("Save Marks", fontWeight = FontWeight.Bold, color = Color.White) }

                                    Button(
                                        onClick = {
                                            scope.launch {
                                                saveCurrentStudentResult()
                                                isErrorBanner = false
                                                if (currentStudentIndex < classStudents.size - 1) {
                                                    currentStudentIndex++
                                                    statusBanner = "✓ Saved! Next: ${classStudents[currentStudentIndex].name}"
                                                } else {
                                                    marksReloadTrigger++
                                                    statusBanner = "✓ All students in this class completed!"
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) { Text("Save & Next →", fontWeight = FontWeight.Bold, color = Color.White) }
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            saveCurrentStudentResult()
                                            val ex = selectedExamForMarks ?: return@launch
                                            val st = classStudents.getOrNull(currentStudentIndex) ?: return@launch
                                            val dao = database.examDao()
                                            val resList = dao.getStudentExamResultsForYear(schoolCode, st.id, ex.examName, ex.academicYear)
                                            val compMap = resList.associate { it.id to dao.getExamResultComponents(it.id) }
                                            generateAndOpenMarksheetPdf(currentSchool, st, ex.examName, resList, compMap)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) { Text("📄 Generate Student Bi-Fold Report Card PDF", fontWeight = FontWeight.Bold, color = Color.White) }

                                if (activeSessionRole == "ADMIN") {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val ex = selectedExamForMarks ?: return@launch
                                                val dao = database.examDao()
                                                val resBySt = mutableMapOf<Long, List<ExamResultEntity>>()
                                                val compBySt = mutableMapOf<Long, Map<Long, List<ExamResultComponentEntity>>>()
                                                for (st in classStudents) {
                                                    val approved = dao.getStudentExamResultsForYear(schoolCode, st.id, ex.examName, ex.academicYear)
                                                        .filter { it.approvalStatus.equals("APPROVED", ignoreCase = true) }
                                                    if (approved.isNotEmpty()) {
                                                        resBySt[st.id] = approved
                                                        compBySt[st.id] = approved.associate { it.id to dao.getExamResultComponents(it.id) }
                                                    }
                                                }
                                                generateAndOpenClassMarksheetsPdf(currentSchool, classStudents, ex.examName, resBySt, compBySt)
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(46.dp)
                                    ) { Text("📚 Export Whole Class Approved Marksheets PDF", fontWeight = FontWeight.Bold, color = Color(0xFF0F3D6E)) }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }

            // =====================================================
            // TAB 2: APPROVE PENDING TEACHER MARKSHEETS (ADMIN ONLY)
            // =====================================================
            if (selectedTab == 2 && activeSessionRole == "ADMIN") {
                var isBatchApproving by remember { mutableStateOf(false) }
                var confirmApproveAll by remember { mutableStateOf(false) }
                val pendingCompMarks = remember { mutableStateMapOf<Long, Int>() }
                LaunchedEffect(pendingMarks) {
                    val dao = database.examDao()
                    pendingMarks.forEach { r ->
                        pendingCompMarks[r.id] = dao.getExamResultComponents(r.id).sumOf { it.obtainedMarks }
                    }
                }
                val groupedByExam = remember(pendingMarks) {
                    pendingMarks.groupBy { it.examName.ifBlank { "Exam" } }
                }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (pendingMarks.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                Text("✓ All teacher-submitted marksheets are approved!", color = colors.textSecondary)
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF0FDF4),
                                border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            "Pending Approval Queue",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = Color(0xFF166534)
                                        )
                                        Text(
                                            "${pendingMarks.size} entries across ${groupedByExam.size} exam(s)",
                                            fontSize = 12.sp,
                                            color = Color(0xFF15803D)
                                        )
                                    }
                                    Button(
                                        enabled = !isBatchApproving,
                                        onClick = { confirmApproveAll = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            if (isBatchApproving) "Approving..." else "✅ Approve All (${pendingMarks.size})",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        groupedByExam.forEach { (examGroupName, examItems) ->
                            item(key = "hdr_$examGroupName") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "📋 $examGroupName (${examItems.size})",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp,
                                        color = Color(0xFF0F3D6E),
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        enabled = !isBatchApproving,
                                        onClick = {
                                            isBatchApproving = true
                                            scope.launch {
                                                try {
                                                    val sync = FirestoreSyncService(database)
                                                    val dao = database.examDao()
                                                    examItems.forEach { r ->
                                                        dao.updateMarksheetStatus(r.id, "APPROVED")
                                                        try { sync.pushExamResultStatus(schoolCode, r.id, "APPROVED") } catch (_: Exception) {}
                                                    }
                                                    isErrorBanner = false
                                                    statusBanner = "✓ Approved all ${examItems.size} marks for $examGroupName!"
                                                } finally {
                                                    isBatchApproving = false
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Approve Exam ✓", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                                    }
                                }
                            }

                            items(examItems, key = { it.id }) { res ->
                                val st = students.find { it.id == res.studentId }
                                val stName = st?.name ?: "Student #${res.studentId}"
                                val stMeta = if (st != null) "${st.gradeClass} • Roll ${st.rollNo}" else ""
                                val totalScore = res.obtainedMarks + (pendingCompMarks[res.id] ?: 0)
                                Surface(shape = RoundedCornerShape(14.dp), color = colors.bgCard, border = BorderStroke(1.dp, colors.borderCard), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text("$stName • ${res.subjectName}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.textPrimary)
                                            if (stMeta.isNotBlank()) {
                                                Text(stMeta, fontSize = 11.sp, color = colors.textSecondary)
                                            }
                                            Text("Marks: $totalScore/${res.fullMarks} (${res.grade})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F3D6E))
                                            Text("Submitted by: ${res.submittedByTeacher}", fontSize = 11.sp, color = Color(0xFFD97706))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(
                                                enabled = !isBatchApproving,
                                                onClick = {
                                                    scope.launch {
                                                        database.examDao().updateMarksheetStatus(res.id, "APPROVED")
                                                        try {
                                                            FirestoreSyncService(database).pushExamResultStatus(schoolCode, res.id, "APPROVED")
                                                        } catch (_: Exception) {}
                                                        isErrorBanner = false
                                                        statusBanner = "✓ Approved & published ${res.subjectName} for $stName"
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) { Text("✓ Approve", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }

                                            OutlinedButton(
                                                enabled = !isBatchApproving,
                                                onClick = {
                                                    scope.launch {
                                                        database.examDao().updateMarksheetStatus(res.id, "REJECTED")
                                                        try {
                                                            FirestoreSyncService(database).pushExamResultStatus(schoolCode, res.id, "REJECTED")
                                                        } catch (_: Exception) {}
                                                        isErrorBanner = true
                                                        statusBanner = "✕ Rejected ${res.subjectName} for $stName"
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) { Text("Reject", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(20.dp)) }
                }

                if (confirmApproveAll) {
                    AlertDialog(
                        onDismissRequest = { confirmApproveAll = false },
                        containerColor = colors.bgCard,
                        title = { Text("Approve All Pending Marks?", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                        text = {
                            Text(
                                "This will approve and publish all ${pendingMarks.size} pending subject marksheets to students and parents immediately.",
                                fontSize = 13.sp,
                                color = colors.textSecondary
                            )
                        },
                        confirmButton = {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                onClick = {
                                    confirmApproveAll = false
                                    isBatchApproving = true
                                    val snapshotList = pendingMarks.toList()
                                    scope.launch {
                                        try {
                                            val sync = FirestoreSyncService(database)
                                            val dao = database.examDao()
                                            snapshotList.forEach { r ->
                                                dao.updateMarksheetStatus(r.id, "APPROVED")
                                                try { sync.pushExamResultStatus(schoolCode, r.id, "APPROVED") } catch (_: Exception) {}
                                            }
                                            isErrorBanner = false
                                            statusBanner = "✓ Approved & synced all ${snapshotList.size} marksheets!"
                                        } finally {
                                            isBatchApproving = false
                                        }
                                    }
                                }
                            ) { Text("Approve All", color = Color.White, fontWeight = FontWeight.Bold) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmApproveAll = false }) { Text("Cancel", color = colors.textSecondary) }
                        }
                    )
                }
            }
        }

        if (examToDelete != null) {
            val ex = examToDelete!!
            AlertDialog(
                onDismissRequest = { examToDelete = null },
                containerColor = colors.bgCard,
                title = { Text("Delete Exam?", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Text(
                        "Are you sure you want to delete \"${ex.examName} (${ex.targetClass})\"? This removes its configured subjects and components.",
                        fontSize = 13.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        onClick = {
                            examToDelete = null
                            scope.launch {
                                if (editingExam?.id == ex.id) {
                                    editingExam = null
                                    examTitle = ""
                                }
                                database.examDao().deleteComponentsForExam(ex.id)
                                database.examDao().deleteExamSubjects(ex.id)
                                database.examDao().deleteExamDefinition(ex)
                                try {
                                    FirestoreSyncService(database).deleteExamDefinitionCloud(schoolCode, ex.id)
                                } catch (_: Exception) {}
                                isErrorBanner = false
                                statusBanner = "✓ Deleted ${ex.examName}"
                            }
                        }
                    ) { Text("Delete", color = Color.White, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { examToDelete = null }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }

        if (showDatePicker) {
            ModernDatePickerDialog(currentDate = examDate, onDateSelected = { examDate = it }, onDismiss = { showDatePicker = false })
        }
    }
}

// 2. BIRTHDAYS SCREEN
private fun isStudentBirthdayToday(dob: String, todayDay: Int, todayMonth: Int): Boolean {
    val clean = dob.trim()
    if (clean.isEmpty()) return false
    val parts = clean.split("/", "-", ".")
    if (parts.size < 2) return false
    val first = parts[0].toIntOrNull() ?: return false
    val second = parts[1].toIntOrNull() ?: return false
    return if (first > 31 && parts.size >= 3) {
        val day = parts[2].toIntOrNull() ?: return false
        day == todayDay && second == todayMonth
    } else {
        first == todayDay && second == todayMonth
    }
}

private fun encodeBirthdayWhatsApp(message: String): String {
    val bytes = message.encodeToByteArray()
    val hex = "0123456789ABCDEF"
    return buildString {
        for (byte in bytes) {
            val v = byte.toInt() and 0xFF
            val ok = v in 65..90 || v in 97..122 || v in 48..57 || v == 45 || v == 46 || v == 95 || v == 126
            if (ok) append(v.toChar()) else {
                append('%')
                append(hex[v shr 4])
                append(hex[v and 15])
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdaysScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val uriHandler = LocalUriHandler.current
    val students by database.studentDao().getStudentsBySchool(schoolCode).collectAsState(initial = emptyList())
    val allSchools by database.schoolDao().getAllSchools().collectAsState(initial = emptyList())
    val schoolName = remember(allSchools, schoolCode) {
        allSchools.find { it.schoolCode.equals(schoolCode, ignoreCase = true) }?.schoolName?.ifBlank { "Adarsha Sishu Niketan" }
            ?: "Adarsha Sishu Niketan"
    }

    val sysDate = remember { getSystemCurrentDate() }
    val monthNamesShort = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
    val todayLabel = "${sysDate.day.toString().padStart(2, '0')} ${monthNamesShort.getOrElse(sysDate.monthIndex) { "" }}"
    val todayMonthNum = sysDate.monthIndex + 1

    val todayBirthdaysStudents = remember(students, sysDate) {
        students.filter { isStudentBirthdayToday(it.dob, sysDate.day, todayMonthNum) }
    }
    val otherStudentsWithDob = remember(students, sysDate) {
        students.filter { it.dob.isNotBlank() && !isStudentBirthdayToday(it.dob, sysDate.day, todayMonthNum) }
    }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Birthdays 🎂", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🎉", fontSize = 22.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Today's Celebrations (${todayBirthdaysStudents.size})",
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                color = Color(0xFF92400E)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (todayBirthdaysStudents.isEmpty()) "No birthdays today ($todayLabel). Check upcoming dates below!" else "Wish your students a wonderful birthday today ($todayLabel)!",
                            fontSize = 12.sp,
                            color = Color(0xFF78350F)
                        )
                    }
                }
            }

            if (todayBirthdaysStudents.isNotEmpty()) {
                item { Text("Today's Birthdays", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary) }
                items(todayBirthdaysStudents, key = { it.id }) { st ->
                    val rawNumber = st.whatsapp.ifBlank { st.phone }.filter { it.isDigit() }
                    val hasNumber = rawNumber.isNotEmpty()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(st.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                                Text("Class: ${st.gradeClass} • Phone: ${st.phone.ifBlank { "-" }}", fontSize = 12.sp, color = colors.textSecondary)
                                Text("DOB: ${st.dob}", fontSize = 12.sp, color = colors.brandPrimary, fontWeight = FontWeight.Bold)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (hasNumber) Color(0xFFDCFCE7) else Color(0xFFE2E8F0),
                                border = BorderStroke(1.dp, if (hasNumber) Color(0xFF16A34A).copy(alpha = 0.4f) else Color.Transparent),
                                modifier = Modifier.clickable(enabled = hasNumber) {
                                    try {
                                        val formattedWa = if (rawNumber.length == 10) "91$rawNumber" else rawNumber
                                        val wishMsg = "🎂 Happy Birthday, ${st.name}! Wishing you a joyful year filled with good health, happiness, and success in your studies. — $schoolName"
                                        uriHandler.openUri("https://wa.me/$formattedWa?text=${encodeBirthdayWhatsApp(wishMsg)}")
                                    } catch (_: Exception) {}
                                }
                            ) {
                                Text(
                                    if (hasNumber) "🎂 Wish on WhatsApp" else "No Phone",
                                    color = if (hasNumber) Color(0xFF15803D) else Color(0xFF64748B),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text("Upcoming Birthdays Directory (${otherStudentsWithDob.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
            }

            if (otherStudentsWithDob.isEmpty() && todayBirthdaysStudents.isEmpty()) {
                item {
                    Text("No date-of-birth records saved yet. Add student DOB when registering.", fontSize = 13.sp, color = colors.textSecondary)
                }
            } else {
                items(otherStudentsWithDob, key = { it.id }) { st ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(st.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.textPrimary)
                                Text("Class: ${st.gradeClass}", fontSize = 11.sp, color = colors.textSecondary)
                            }
                            Text("📅 ${st.dob}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.brandPrimary)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

// 3. HOME WORK SCREEN
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeworkScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val homeworkList by database.homeworkDao().getHomeworkBySchool(schoolCode).collectAsState(initial = emptyList())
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
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())

    var selectedClassFilter by remember { mutableStateOf("ALL") }
    var showAddModal by remember { mutableStateOf(false) }

    var homeworkToDelete by remember { mutableStateOf<HomeworkEntity?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf("") }
    val currentSysDate = remember { getSystemCurrentDate().formatted }
    var dueDate by remember { mutableStateOf(currentSysDate) }
    var attachmentUrl by remember { mutableStateOf("") }
    var attachmentType by remember { mutableStateOf("NONE") }
    var attachmentName by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberPhotoPickerLauncher { base64 ->
        attachmentUrl = base64; attachmentType = "IMAGE"; attachmentName = "photo_${getSystemCurrentDate().formatted.replace('/', '_')}.jpg"
    }
    val cameraLauncher = rememberCameraCaptureLauncher { base64 ->
        attachmentUrl = base64; attachmentType = "IMAGE"; attachmentName = "camera_${getSystemCurrentDate().formatted.replace('/', '_')}.jpg"
    }
    val pdfPickerLauncher = rememberPdfPickerLauncher { base64, fName ->
        attachmentUrl = base64; attachmentType = "PDF"; attachmentName = fName
    }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showClassMenu by remember { mutableStateOf(false) }

    val filteredList = if (selectedClassFilter == "ALL") homeworkList else homeworkList.filter { it.gradeClass == selectedClassFilter }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Home Works (" + homeworkList.size + ")", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddModal = true },
                containerColor = colors.brandPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("+", fontSize = 28.sp)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Surface(
                            onClick = { selectedClassFilter = "ALL" },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedClassFilter == "ALL") colors.brandPrimary else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (selectedClassFilter == "ALL") colors.brandPrimary else colors.borderCard)
                        ) {
                            Text("All Classes", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selectedClassFilter == "ALL") Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                    items(batches) { b ->
                        val isSel = selectedClassFilter == b.batchName
                        Surface(
                            onClick = { selectedClassFilter = b.batchName },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) colors.brandPrimary else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (isSel) colors.brandPrimary else colors.borderCard)
                        ) {
                            Text(b.batchName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSel) Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }

            if (filteredList.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No homework assigned for this selection.", color = colors.textSecondary)
                    }
                }
            } else {
                items(filteredList) { hw ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(hw.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary, modifier = Modifier.weight(1f).padding(end = 8.dp))
                                Surface(shape = RoundedCornerShape(6.dp), color = colors.brandPrimary.copy(alpha = 0.15f)) {
                                    Text(hw.gradeClass, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.brandPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Subject: " + hw.subject, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.brandPrimary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(hw.description, fontSize = 13.sp, color = colors.textSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Due Date: " + hw.dueDate, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.error)

                            if (hw.assignedBy.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(shape = RoundedCornerShape(6.dp), color = colors.brandPrimary.copy(alpha = 0.08f)) {
                                    Text("👤 Assigned by: " + hw.assignedBy, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.brandPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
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
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary.copy(alpha = 0.12f), contentColor = colors.brandPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().height(36.dp)
                                ) {
                                    Text("📄 View / Open PDF: " + hw.attachmentName.ifBlank { "homework.pdf" }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { homeworkToDelete = hw }) {
                                    Text("Delete", color = colors.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }

        if (showAddModal) {
            AlertDialog(
                onDismissRequest = { showAddModal = false },
                containerColor = colors.bgCard,
                title = { Text("Assign New Homework", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box {
                            DropdownTriggerInput(
                                label = "Select Class",
                                value = if (selectedClass.isEmpty()) "Select Class" else selectedClass,
                                onClick = { showClassMenu = true }
                            )
                            DropdownMenu(expanded = showClassMenu, onDismissRequest = { showClassMenu = false }) {
                                if (batches.isEmpty()) {
                                    listOf("Nursery", "LKG", "UKG", "Class 1", "Class 2").forEach { b ->
                                        DropdownMenuItem(text = { Text(b) }, onClick = { selectedClass = b; showClassMenu = false })
                                    }
                                } else {
                                    batches.forEach { b ->
                                        DropdownMenuItem(text = { Text(b.batchName) }, onClick = { selectedClass = b.batchName; showClassMenu = false })
                                    }
                                }
                            }
                        }
                        SubjectDropdownSelector(selectedClass = selectedClass, selectedSubject = subject, batches = batches, onSubjectSelected = { subject = it })
                        CustomRoundedInput(value = title, onValueChange = { title = it }, placeholder = "Assignment Title")
                        CustomRoundedInput(value = description, onValueChange = { description = it }, placeholder = "Description / Instructions")

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.inputBg,
                            border = BorderStroke(1.dp, colors.inputBorder),
                            modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Due Date: " + dueDate, fontSize = 13.sp, color = colors.textPrimary)
                                Text("📅", fontSize = 16.sp)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("📎 Attach Material (Optional)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
                },confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        onClick = {
                            if (title.isNotBlank() && selectedClass.isNotBlank()) {
                                scope.launch {
                                    run { val _ent = HomeworkEntity(
                                            schoolCode = schoolCode,
                                            gradeClass = selectedClass,
                                            subject = subject.trim(),
                                            title = title.trim(),
                                            description = description.trim(),
                                            assignedDate = currentSysDate,
                                            dueDate = dueDate,
                                            attachmentUrl = attachmentUrl,
                                            attachmentType = attachmentType,
                                            attachmentName = attachmentName,
                                            assignedBy = assignedByLabel,
                                            createdAt = getCurrentEpochMillis()
                                        ); val _id = database.homeworkDao().insertHomework(_ent); val _final = if (_id > 0L) _ent.copy(id = _id) else _ent; try { com.school.asn.core.firebase.FirestoreSyncService(database).pushHomework(schoolCode, _final) } catch (_: Exception) {}; _id }
                                    title = ""
                                    description = ""
                                    subject = ""
                                    attachmentUrl = ""; attachmentType = "NONE"; attachmentName = "";
                                    showAddModal = false
                                }
                            }
                        }
                    ) { Text("Assign") }
                },
                dismissButton = {
                    TextButton(onClick = { attachmentUrl = ""; attachmentType = "NONE"; attachmentName = ""; showAddModal = false }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }

        
        if (fullScreenImage != null) {
            Dialog(onDismissRequest = { fullScreenImage = null }) {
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

        if (homeworkToDelete != null) {
            val targetHw = homeworkToDelete!!
            AlertDialog(
                onDismissRequest = { homeworkToDelete = null },
                containerColor = colors.bgCard,
                title = { Text("Delete Homework?", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Text(
                        "Delete \"${targetHw.title}\" (${targetHw.gradeClass})? It will also be removed from synced devices.",
                        fontSize = 13.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        onClick = {
                            homeworkToDelete = null
                            scope.launch {
                                database.homeworkDao().deleteHomework(targetHw)
                                try {
                                    FirestoreSyncService(database).deleteModuleRecord(schoolCode, "homework", targetHw.id)
                                } catch (_: Exception) {}
                            }
                        }
                    ) { Text("Delete", color = Color.White, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { homeworkToDelete = null }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }

        if (showDatePicker) {
            ModernDatePickerDialog(currentDate = dueDate, onDateSelected = { dueDate = it }, onDismiss = { showDatePicker = false })
        }
    }
}

// 4. CLASS WORK (DAILY LOG) SCREEN
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassworkScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val classworkList by database.classworkDao().getClassworkBySchool(schoolCode).collectAsState(initial = emptyList())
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
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())

    var selectedClassFilter by remember { mutableStateOf("ALL") }
    var showAddModal by remember { mutableStateOf(false) }

    var classworkToDelete by remember { mutableStateOf<ClassworkEntity?>(null) }
    var topicTitle by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf("") }
    val currentSysDate = remember { getSystemCurrentDate().formatted }
    var logDate by remember { mutableStateOf(currentSysDate) }
    var attachmentUrl by remember { mutableStateOf("") }
    var attachmentType by remember { mutableStateOf("NONE") }
    var attachmentName by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberPhotoPickerLauncher { base64 ->
        attachmentUrl = base64; attachmentType = "IMAGE"; attachmentName = "classwork_${getSystemCurrentDate().formatted.replace('/', '_')}.jpg"
    }
    val cameraLauncher = rememberCameraCaptureLauncher { base64 ->
        attachmentUrl = base64; attachmentType = "IMAGE"; attachmentName = "camera_${getSystemCurrentDate().formatted.replace('/', '_')}.jpg"
    }
    val pdfPickerLauncher = rememberPdfPickerLauncher { base64, fName ->
        attachmentUrl = base64; attachmentType = "PDF"; attachmentName = fName
    }
    var fullScreenImage by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showClassMenu by remember { mutableStateOf(false) }

    val filteredList = if (selectedClassFilter == "ALL") classworkList else classworkList.filter { it.gradeClass == selectedClassFilter }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Class Works (Daily Diary)", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddModal = true },
                containerColor = colors.brandPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("+", fontSize = 28.sp)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Surface(
                            onClick = { selectedClassFilter = "ALL" },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedClassFilter == "ALL") colors.brandPrimary else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (selectedClassFilter == "ALL") colors.brandPrimary else colors.borderCard)
                        ) {
                            Text("All Classes", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selectedClassFilter == "ALL") Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                    items(batches) { b ->
                        val isSel = selectedClassFilter == b.batchName
                        Surface(
                            onClick = { selectedClassFilter = b.batchName },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) colors.brandPrimary else colors.bgCardHover,
                            border = BorderStroke(1.dp, if (isSel) colors.brandPrimary else colors.borderCard)
                        ) {
                            Text(b.batchName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSel) Color.White else colors.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }

            if (filteredList.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No classwork logged yet. Tap + to record today's lesson.", color = colors.textSecondary)
                    }
                }
            } else {
                items(filteredList) { cw ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(1.dp, colors.borderCard),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cw.topicTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary, modifier = Modifier.weight(1f).padding(end = 8.dp))
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFDCFCE7)) {
                                    Text(cw.gradeClass, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Subject: " + cw.subject + "  •  Date: " + cw.date, fontSize = 12.sp, color = colors.brandPrimary, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(cw.summary, fontSize = 13.sp, color = colors.textSecondary)
                            if (cw.assignedBy.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("👤 Assigned by: " + cw.assignedBy, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.brandPrimary)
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
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary.copy(alpha = 0.12f), contentColor = colors.brandPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().height(36.dp)
                                ) {
                                    Text("📄 View / Open PDF: " + cw.attachmentName.ifBlank { "document.pdf" }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { classworkToDelete = cw }) {
                                    Text("Delete", color = colors.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }

        if (showAddModal) {
            AlertDialog(
                onDismissRequest = { showAddModal = false },
                containerColor = colors.bgCard,
                title = { Text("Log Daily Classwork", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box {
                            DropdownTriggerInput(
                                label = "Select Class",
                                value = if (selectedClass.isEmpty()) "Select Class" else selectedClass,
                                onClick = { showClassMenu = true }
                            )
                            DropdownMenu(expanded = showClassMenu, onDismissRequest = { showClassMenu = false }) {
                                if (batches.isEmpty()) {
                                    listOf("Nursery", "LKG", "UKG", "Class 1", "Class 2").forEach { b ->
                                        DropdownMenuItem(text = { Text(b) }, onClick = { selectedClass = b; showClassMenu = false })
                                    }
                                } else {
                                    batches.forEach { b ->
                                        DropdownMenuItem(text = { Text(b.batchName) }, onClick = { selectedClass = b.batchName; showClassMenu = false })
                                    }
                                }
                            }
                        }
                        SubjectDropdownSelector(selectedClass = selectedClass, selectedSubject = subject, batches = batches, onSubjectSelected = { subject = it })
                        CustomRoundedInput(value = topicTitle, onValueChange = { topicTitle = it }, placeholder = "Topic / Chapter (e.g. Photosynthesis)")
                        CustomRoundedInput(value = summary, onValueChange = { summary = it }, placeholder = "Summary of lessons taught today")

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.inputBg,
                            border = BorderStroke(1.dp, colors.inputBorder),
                            modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Lesson Date: " + logDate, fontSize = 13.sp, color = colors.textPrimary)
                                Text("📅", fontSize = 16.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("📎 Attach Material (Optional)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
                },confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        onClick = {
                            if (topicTitle.isNotBlank() && selectedClass.isNotBlank()) {
                                scope.launch {
                                    run { val _ent = ClassworkEntity(
                                            schoolCode = schoolCode,
                                            gradeClass = selectedClass,
                                            subject = subject.trim(),
                                            topicTitle = topicTitle.trim(),
                                            summary = summary.trim(),
                                            date = logDate,
                                            attachmentUrl = attachmentUrl,
                                            attachmentType = attachmentType,
                                            attachmentName = attachmentName,
                                            assignedBy = assignedByLabel,
                                            createdAt = getCurrentEpochMillis()
                                        ); val _id = database.classworkDao().insertClasswork(_ent); val _final = if (_id > 0L) _ent.copy(id = _id) else _ent; try { com.school.asn.core.firebase.FirestoreSyncService(database).pushClasswork(schoolCode, _final) } catch (_: Exception) {}; _id }
                                    topicTitle = ""
                                    summary = ""
                                    subject = ""
                                    attachmentUrl = ""; attachmentType = "NONE"; attachmentName = "";
                                    showAddModal = false
                                }
                            }
                        }
                    ) { Text("Save Log") }
                },
                dismissButton = {
                    TextButton(onClick = { attachmentUrl = ""; attachmentType = "NONE"; attachmentName = ""; showAddModal = false }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }

        
        if (fullScreenImage != null) {
            Dialog(onDismissRequest = { fullScreenImage = null }) {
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

        if (classworkToDelete != null) {
            val targetCw = classworkToDelete!!
            AlertDialog(
                onDismissRequest = { classworkToDelete = null },
                containerColor = colors.bgCard,
                title = { Text("Delete Classwork?", fontWeight = FontWeight.Bold, color = colors.textPrimary) },
                text = {
                    Text(
                        "Delete \"${targetCw.topicTitle}\" (${targetCw.gradeClass})? It will also be removed from synced devices.",
                        fontSize = 13.sp,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        onClick = {
                            classworkToDelete = null
                            scope.launch {
                                database.classworkDao().deleteClasswork(targetCw)
                                try {
                                    FirestoreSyncService(database).deleteModuleRecord(schoolCode, "classwork", targetCw.id)
                                } catch (_: Exception) {}
                            }
                        }
                    ) { Text("Delete", color = Color.White, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { classworkToDelete = null }) { Text("Cancel", color = colors.textSecondary) }
                }
            )
        }

        if (showDatePicker) {
            ModernDatePickerDialog(currentDate = logDate, onDateSelected = { logDate = it }, onDismiss = { showDatePicker = false })
        }
    }
}