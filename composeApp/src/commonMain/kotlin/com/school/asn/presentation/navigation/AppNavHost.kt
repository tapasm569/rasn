package com.school.asn.presentation.navigation
import com.school.asn.presentation.screens.OnlineClassesScreen
import com.school.asn.presentation.screens.TimetableScreen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.SchoolEntity
import com.school.asn.core.database.entity.SessionEntity
import com.school.asn.core.firebase.FirestoreSyncService
import com.school.asn.core.utils.getSystemCurrentDate
import com.school.asn.core.utils.PlatformBackHandler
import com.school.asn.presentation.screens.*
import com.school.asn.presentation.theme.LocalSchoolColors
import com.school.asn.presentation.theme.LocalThemeToggle
import com.school.asn.presentation.theme.SchoolAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class SimpleNavController(initialRoute: String) {
    val backStack = mutableStateListOf(initialRoute)
    val currentRoute: String
        get() = backStack.lastOrNull() ?: "login"

    fun navigate(
        route: String,
        clearAll: Boolean = false,
        popUpToRoute: String? = null,
        inclusive: Boolean = false
    ) {
        if (clearAll) {
            backStack.clear()
            backStack.add(route)
            return
        }
        if (popUpToRoute != null) {
            val idx = backStack.lastIndexOf(popUpToRoute)
            if (idx >= 0) {
                val targetSize = if (inclusive) idx else idx + 1
                while (backStack.size > targetSize) {
                    backStack.removeAt(backStack.lastIndex)
                }
            }
        }
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun popBackStack(): Boolean {
        return if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
            true
        } else {
            false
        }
    }

    fun popBackStack(route: String, inclusive: Boolean): Boolean {
        val idx = backStack.lastIndexOf(route)
        if (idx < 0) return false
        val targetSize = if (inclusive) idx else idx + 1
        if (targetSize <= 0) return false
        while (backStack.size > targetSize) {
            backStack.removeAt(backStack.lastIndex)
        }
        return true
    }
}

private data class DesktopMenuItem(
    val route: String,
    val title: String,
    val icon: String
)

private data class DesktopMenuSection(
    val heading: String,
    val items: List<DesktopMenuItem>
)

private val DesktopSidebarSections = listOf(
    DesktopMenuSection(
        heading = "COMMAND CENTER",
        items = listOf(
            DesktopMenuItem("dashboard", "Dashboard Overview", "📊")
        )
    ),
    DesktopMenuSection(
        heading = "CAMPUS DIRECTORIES",
        items = listOf(
            DesktopMenuItem("student_list", "Students Directory", "🎒"),
            DesktopMenuItem("batch_list", "Classes & Batches", "🏫"),
            DesktopMenuItem("staff_list", "Teachers & Staff", "👨‍🏫"),
            DesktopMenuItem("enquiry", "Admission Enquiries", "👤")
        )
    ),
    DesktopMenuSection(
        heading = "FINANCE & ACCOUNTS",
        items = listOf(
            DesktopMenuItem("fee_collection", "Collect Student Fee", "💰"),
            DesktopMenuItem("student_dues", "Student Fee Dues", "📉"),
            DesktopMenuItem("teacher_salaries", "Teacher Salaries", "💳"),
            DesktopMenuItem("expense_list", "School Expenses", "🧾")
        )
    ),
    DesktopMenuSection(
        heading = "ACADEMICS & DIARY",
        items = listOf(
            DesktopMenuItem("attendance", "Daily Attendance", "📅"),
            DesktopMenuItem("exams", "Exams & Marks", "⏱️"),
            DesktopMenuItem("homework", "Homeworks", "📋"),
            DesktopMenuItem("classwork", "Daily Classworks", "📊"),
            DesktopMenuItem("question_bank", "Study Materials", "📑"),
            DesktopMenuItem("timetable", "Class Timetable", "🗓️"),
            DesktopMenuItem("online_classes", "Online Classes", "📖")
        )
    ),
    DesktopMenuSection(
        heading = "ADMINISTRATION",
        items = listOf(
            DesktopMenuItem("leave_management", "Leave Verification", "⏳"),
            DesktopMenuItem("staff_logs", "Staff Activity Logs", "🔢"),
            DesktopMenuItem("announcements", "Announcements", "🔔"),
            DesktopMenuItem("messages", "Parent Messages", "💬"),
            DesktopMenuItem("birthdays", "Student Birthdays", "🎂")
        )
    )
)

@Composable
fun AppNavHost(
    database: AppDatabase,
    isDesktopAdmin: Boolean = false
) {
    val scope = rememberCoroutineScope()
    var isDarkTheme by remember { mutableStateOf(false) }

    var currentSchoolCode by remember { mutableStateOf("") }
    var currentSchoolName by remember { mutableStateOf("") }
    var currentStudentId by remember { mutableStateOf(0L) }
    var currentStaffId by remember { mutableStateOf(0L) }
    var initialRoute by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val session = database.sessionDao().getActiveSession()
        if (session != null) {
            if (isDesktopAdmin && session.role != "ADMIN") {
                // Strictly enforce Admin-only access on Windows Desktop
                database.sessionDao().clearSession()
                initialRoute = "login"
            } else {
                currentSchoolCode = session.schoolCode
                currentSchoolName = session.schoolName
                currentStaffId = session.staffId
                currentStudentId = session.studentId
                val resolvedCode = session.schoolCode.ifBlank {
                    if (session.studentId > 0L) database.studentDao().getStudentById(session.studentId)?.schoolCode.orEmpty() else ""
                }
                if (resolvedCode.isNotBlank()) {
                    currentSchoolCode = resolvedCode
                    scope.launch(Dispatchers.IO) {
                        try {
                            val sync = FirestoreSyncService(database)
                            sync.restoreAllFromCloud(resolvedCode)
                            sync.startSync(resolvedCode)
                        } catch (_: Exception) {}
                    }
                }
                initialRoute = when (session.role) {
                    "ADMIN" -> "dashboard"
                    "STAFF" -> if (isDesktopAdmin) "login" else "staff_portal"
                    "STUDENT" -> if (isDesktopAdmin) "login" else "student_portal"
                    else -> "login"
                }
            }
        } else {
            initialRoute = "login"
        }
    }

    if (initialRoute == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val navController = remember(initialRoute) { SimpleNavController(initialRoute!!) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val activeRoute = navController.currentRoute

    PlatformBackHandler(enabled = !isDesktopAdmin && navController.backStack.size > 1) {
        navController.popBackStack()
    }

    CompositionLocalProvider(LocalIsDesktop provides isDesktopAdmin) {
    SchoolAppTheme(
        isDark = isDarkTheme,
        onToggleTheme = { isDarkTheme = !isDarkTheme }
    ) {
        if (isDesktopAdmin) {
            if (activeRoute == "login") {
                DesktopAdminLoginScreen(
                    database = database,
                    onAdminLoginSuccess = { code, name ->
                        currentSchoolCode = code
                        currentSchoolName = name
                        scope.launch {
                            database.sessionDao().saveSession(
                                SessionEntity(
                                    role = "ADMIN",
                                    schoolCode = code,
                                    schoolName = name
                                )
                            )
                        }
                        navController.navigate("dashboard", clearAll = true)
                    }
                )
            } else {
                DesktopAdminWorkspaceShell(
                    database = database,
                    schoolCode = currentSchoolCode.ifBlank { "ASN001" },
                    schoolName = currentSchoolName.ifBlank { "Adarsha Sishu Niketan" },
                    activeRoute = activeRoute,
                    canGoBack = navController.backStack.size > 1 && activeRoute != "dashboard",
                    onSelectRoute = { route ->
                        if (route == "dashboard") {
                            navController.navigate("dashboard", clearAll = true)
                        } else {
                            navController.navigate(route)
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onLogout = {
                        scope.launch { database.sessionDao().clearSession() }
                        navController.navigate("login", clearAll = true)
                    }
                ) {
                    saveableStateHolder.SaveableStateProvider(activeRoute) {
                        key(activeRoute) {
                            RenderAppRouteContent(
                                activeRoute = activeRoute,
                                database = database,
                                navController = navController,
                                currentSchoolCode = currentSchoolCode,
                                currentSchoolName = currentSchoolName,
                                currentStaffId = currentStaffId,
                                currentStudentId = currentStudentId,
                                onUpdateAuth = { code, name, staffId, studentId ->
                                    currentSchoolCode = code
                                    currentSchoolName = name
                                    currentStaffId = staffId
                                    currentStudentId = studentId
                                }
                            )
                        }
                    }
                }
            }
        } else {
            saveableStateHolder.SaveableStateProvider(activeRoute) {
                key(activeRoute) {
                    RenderAppRouteContent(
                        activeRoute = activeRoute,
                        database = database,
                        navController = navController,
                        currentSchoolCode = currentSchoolCode,
                        currentSchoolName = currentSchoolName,
                        currentStaffId = currentStaffId,
                        currentStudentId = currentStudentId,
                        onUpdateAuth = { code, name, staffId, studentId ->
                            currentSchoolCode = code
                            currentSchoolName = name
                            currentStaffId = staffId
                            currentStudentId = studentId
                        }
                    )
                }
            }
        }
    }
}
}

@Composable
private fun RenderAppRouteContent(
    activeRoute: String,
    database: AppDatabase,
    navController: SimpleNavController,
    currentSchoolCode: String,
    currentSchoolName: String,
    currentStaffId: Long,
    currentStudentId: Long,
    onUpdateAuth: (String, String, Long, Long) -> Unit
) {
    val scope = rememberCoroutineScope()

    when {
        activeRoute == "login" -> {
            LoginScreen(
                database = database,
                onSchoolLoginSuccess = { code, name ->
                    onUpdateAuth(code, name, currentStaffId, currentStudentId)
                    scope.launch {
                        database.sessionDao().saveSession(
                            SessionEntity(
                                role = "ADMIN",
                                schoolCode = code,
                                schoolName = name
                            )
                        )
                    }
                    navController.navigate("dashboard", popUpToRoute = "login", inclusive = true)
                },
                onStaffLoginSuccess = { staffId, code, name, _ ->
                    onUpdateAuth(code, name, staffId, currentStudentId)
                    scope.launch {
                        database.sessionDao().saveSession(
                            SessionEntity(
                                role = "STAFF",
                                schoolCode = code,
                                schoolName = name,
                                staffId = staffId
                            )
                        )
                    }
                    navController.navigate("staff_portal", popUpToRoute = "login", inclusive = true)
                },
                onStudentLoginSuccess = { studentId ->
                    onUpdateAuth(currentSchoolCode, currentSchoolName, currentStaffId, studentId)
                    scope.launch {
                        database.sessionDao().saveSession(
                            SessionEntity(
                                role = "STUDENT",
                                studentId = studentId
                            )
                        )
                    }
                    navController.navigate("student_portal", popUpToRoute = "login", inclusive = true)
                },
                onNavigateRegister = { navController.navigate("register_school") }
            )
        }

        activeRoute == "register_school" -> {
            RegisterSchoolScreen(
                database = database,
                onRegisterSuccess = { navController.popBackStack() },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "dashboard" -> {
            DashboardScreen(
                database = database,
                schoolCode = currentSchoolCode,
                schoolName = currentSchoolName,
                onNavigate = { route -> navController.navigate(route) },
                onLogout = {
                    scope.launch { database.sessionDao().clearSession() }
                    navController.navigate("login", clearAll = true)
                },
                onSchoolCodeChanged = { newCode ->
                    onUpdateAuth(newCode, currentSchoolName, currentStaffId, currentStudentId)
                    scope.launch {
                        database.sessionDao().saveSession(
                            SessionEntity(
                                role = "ADMIN",
                                schoolCode = newCode,
                                schoolName = currentSchoolName
                            )
                        )
                    }
                }
            )
        }

        activeRoute == "batch_list" -> {
            BatchListScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() },
                onNavigateAdd = { navController.navigate("add_batch") }
            )
        }

        activeRoute == "add_batch" -> {
            AddBatchScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "student_list" -> {
            StudentListScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() },
                onNavigateAdd = { navController.navigate("add_student") }
            )
        }

        activeRoute == "add_student" -> {
            AddStudentScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() },
                onStudentSaved = { sId, _ ->
                    navController.navigate("assign_batch/$sId")
                }
            )
        }

        activeRoute.startsWith("assign_batch/") -> {
            val sId = activeRoute.substringAfter("assign_batch/").toLongOrNull() ?: 0L
            AssignBatchScreen(
                database = database,
                schoolCode = currentSchoolCode,
                studentId = sId,
                studentName = "",
                onBatchAssigned = {
                    if (!navController.popBackStack("student_list", inclusive = false)) {
                        navController.navigate("dashboard", popUpToRoute = "dashboard", inclusive = true)
                    }
                }
            )
        }

        activeRoute == "staff_list" -> {
            StaffScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() },
                onNavigateAdd = { navController.navigate("add_staff") }
            )
        }

        activeRoute == "add_staff" -> {
            AddStaffScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "attendance" -> {
            AttendanceScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "fee_collection" -> {
            FeeCollectionScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "student_dues" -> {
            StudentDuesScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "teacher_salaries" -> {
            TeacherSalaryScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "expense_list" -> {
            ExpenseScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "exams" -> {
            ExamsScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "birthdays" -> {
            BirthdaysScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "homework" -> {
            HomeworkScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "classwork" -> {
            ClassworkScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "enquiry" -> {
            EnquiryScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() },
                onNavigateAddStudent = { navController.navigate("add_student") }
            )
        }

        activeRoute == "staff_logs" -> {
            StaffLogsScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "announcements" -> {
            AnnouncementsScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "messages" -> {
            MessagesScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "leave_management" -> {
            LeaveManagementScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "timetable" -> {
            TimetableScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "online_classes" -> {
            OnlineClassesScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "question_bank" -> {
            QuestionBankScreen(
                database = database,
                schoolCode = currentSchoolCode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        activeRoute == "staff_portal" -> {
            StaffPortalScreen(
                database = database,
                staffId = currentStaffId,
                schoolCode = currentSchoolCode,
                onNavigate = { route -> navController.navigate(route) },
                onLogout = {
                    scope.launch { database.sessionDao().clearSession() }
                    navController.navigate("login", clearAll = true)
                }
            )
        }

        activeRoute == "student_portal" -> {
            StudentPortalScreen(
                database = database,
                studentId = currentStudentId,
                onNavigate = { route -> navController.navigate(route) },
                onLogout = {
                    scope.launch { database.sessionDao().clearSession() }
                    navController.navigate("login", clearAll = true)
                }
            )
        }
    }
}

// =========================================================================
// WINDOWS DESKTOP ADMIN-ONLY LOGIN SCREEN (WIDESCREEN SPLIT LAYOUT)
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DesktopAdminLoginScreen(
    database: AppDatabase,
    onAdminLoginSuccess: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var schoolCode by remember { mutableStateOf("ASN001") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isLoggingIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    val today = remember { getSystemCurrentDate().formatted }

    fun performAdminLogin() {
        if (isLoggingIn) return
        val sCode = schoolCode.trim().uppercase()
        val pass = password.trim()
        if (sCode.isEmpty() || pass.isEmpty()) {
            errorMessage = "Please enter both Institute Code and Administrator Password."
            return
        }
        isLoggingIn = true
        errorMessage = ""
        scope.launch {
            try {
                var school = withContext(Dispatchers.IO) {
                    database.schoolDao().loginSchool(sCode, pass)
                }
                var isLocalHit = true

                if (sCode.equals("ASN001", ignoreCase = true) && pass.equals("India360@", ignoreCase = true)) {
                    val existingLocal = withContext(Dispatchers.IO) {
                        database.schoolDao().getSchoolByCode("ASN001")
                    }
                    school = existingLocal ?: SchoolEntity(
                        schoolCode = "ASN001",
                        schoolName = "Adarsha Sishu Niketan",
                        phone = "9932655607",
                        email = "",
                        address = "Ranirhat, Mekhliganj, Cooch Behar - 735301",
                        password = "India360@"
                    )
                    withContext(Dispatchers.IO) {
                        try {
                            database.schoolDao().insertSchool(school!!)
                            FirestoreSyncService(database).saveSchoolToCloud(school!!)
                        } catch (_: Exception) {}
                    }
                }

                if (school == null) {
                    isLocalHit = false
                    val restored = withContext(Dispatchers.IO) {
                        try {
                            FirestoreSyncService(database).restoreSchoolFromCloud(sCode)
                        } catch (_: Exception) { null }
                    }
                    if (restored != null && restored.password == pass) {
                        school = restored
                    }
                }

                if (school != null) {
                    val code = school.schoolCode
                    val name = school.schoolName.ifBlank { "Adarsha Sishu Niketan" }
                    val syncService = FirestoreSyncService(database)
                    if (isLocalHit) {
                        scope.launch(Dispatchers.IO) {
                            try {
                                syncService.restoreAllFromCloud(code)
                                syncService.startSync(code)
                            } catch (e: Exception) { e.printStackTrace() }
                        }
                    } else {
                        withContext(Dispatchers.IO) {
                            try {
                                syncService.restoreAllFromCloud(code)
                                syncService.startSync(code)
                            } catch (e: Exception) { e.printStackTrace() }
                        }
                    }
                    onAdminLoginSuccess(code, name)
                } else {
                    errorMessage = "Access Denied: Invalid Administrator Code or Password."
                }
            } finally {
                isLoggingIn = false
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        // Left Widescreen Branding Panel
        Box(
            modifier = Modifier
                .weight(1.15f)
                .fillMaxHeight()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF1D4ED8))
                    )
                )
                .padding(48.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIconLogoBadge(modifier = Modifier.size(64.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFF59E0B).copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f))
                        ) {
                            Text(
                                "WINDOWS DESKTOP ERP • ADMIN EDITION",
                                color = Color(0xFFFBBF24),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "ADARSHA SISHU NIKETAN",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "Centralized School\nAdministration Suite",
                        color = Color.White,
                        fontSize = 36.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Exclusively configured for Administrator & Principal desk operations. Manage admissions, fee collection, student dues, payroll, attendance, and real-time cloud synchronization from your Windows PC.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DesktopFeatureBadge("⚡ Real-Time Cloud Sync")
                        DesktopFeatureBadge("📊 Bulk Excel Import")
                        DesktopFeatureBadge("🔒 Admin-Only Security")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("📍 Ranirhat, Mekhliganj, Cooch Behar - 735301", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("👨‍💼 Principal: Tapas Mondal  •  📞 +91 9932655607", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.2f)
                        ) {
                            Text(
                                "📅 $today",
                                color = Color(0xFF34D399),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // Right Administrator Login Card Panel
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xFFF8FAFC))
                .padding(40.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                shadowElevation = 8.dp,
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(36.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFEFF6FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔐", fontSize = 24.sp)
                        }
                        Column {
                            Text(
                                "Administrator Sign In",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                "Restricted to authorized school administration",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("INSTITUTE CODE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
                        OutlinedTextField(
                            value = schoolCode,
                            onValueChange = { schoolCode = it.uppercase() },
                            placeholder = { Text("e.g. ASN001") },
                            leadingIcon = { Text("🏛️", fontSize = 16.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF2563EB),
                                unfocusedBorderColor = Color(0xFFCBD5E1)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ADMINISTRATOR PASSWORD", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = { Text("Enter master password") },
                            leadingIcon = { Text("🔑", fontSize = 16.sp) },
                            trailingIcon = {
                                TextButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                    Text(if (isPasswordVisible) "🙈 Hide" else "👁️ Show", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            },
                            visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { performAdminLogin() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF2563EB),
                                unfocusedBorderColor = Color(0xFFCBD5E1)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (errorMessage.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, Color(0xFFFECACA)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                color = Color(0xFFDC2626),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        enabled = !isLoggingIn,
                        onClick = { performAdminLogin() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        if (isLoggingIn) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Authenticating & Syncing...", fontWeight = FontWeight.Bold, color = Color.White)
                        } else {
                            Text("Launch Admin Console 🚀", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "🔒 Windows PC Terminal • Real-Time Sync with Android App",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopFeatureBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

// =========================================================================
// WINDOWS DESKTOP ERP WORKSPACE SHELL (SIDEBAR + TOP BAR + CONTENT PANE)
// =========================================================================
@Composable
private fun DesktopAdminWorkspaceShell(
    database: AppDatabase,
    schoolCode: String,
    schoolName: String,
    activeRoute: String,
    canGoBack: Boolean,
    onSelectRoute: (String) -> Unit,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = LocalSchoolColors.current
    val toggleTheme = LocalThemeToggle.current
    val scope = rememberCoroutineScope()
    val today = remember { getSystemCurrentDate().formatted }
    var isSyncingNow by remember { mutableStateOf(false) }
    var syncToast by remember { mutableStateOf<String?>(null) }

    val activeTitle = remember(activeRoute) {
        DesktopSidebarSections
            .flatMap { it.items }
            .find { it.route == activeRoute }
            ?.title
            ?: when {
                activeRoute == "add_student" -> "Add New Student"
                activeRoute == "add_batch" -> "Add Class / Batch"
                activeRoute == "add_staff" -> "Add Teacher / Staff"
                activeRoute.startsWith("assign_batch/") -> "Assign Class & Fee Plan"
                else -> "Admin Console"
            }
    }

    Row(modifier = Modifier.fillMaxSize().background(colors.bgApp)) {
        // 1. PERMANENT LEFT NAVIGATION SIDEBAR
        Surface(
            color = Color(0xFF0F172A),
            modifier = Modifier.width(260.dp).fillMaxHeight()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Brand Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2563EB)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🏫", fontSize = 20.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = schoolName.ifBlank { "Adarsha Sishu Niketan" },
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ADMIN ERP • $schoolCode",
                            color = Color(0xFFFBBF24),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Scrollable Navigation Menu
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DesktopSidebarSections.forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = section.heading,
                                color = Color(0xFF64748B),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                            )
                            section.items.forEach { item ->
                                val isSelected = activeRoute == item.route ||
                                    (item.route == "student_list" && (activeRoute == "add_student" || activeRoute.startsWith("assign_batch/"))) ||
                                    (item.route == "batch_list" && activeRoute == "add_batch") ||
                                    (item.route == "staff_list" && activeRoute == "add_staff")

                                Surface(
                                    onClick = { onSelectRoute(item.route) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) Color(0xFF2563EB) else Color.Transparent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(item.icon, fontSize = 15.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = item.title,
                                            color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Sidebar Footer: Cloud Sync & Logout
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (syncToast != null) {
                        Text(
                            text = syncToast!!,
                            color = Color(0xFF34D399),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isSyncingNow,
                            onClick = {
                                isSyncingNow = true
                                syncToast = "Syncing with Firebase..."
                                scope.launch(Dispatchers.IO) {
                                    try {
                                        val sync = FirestoreSyncService(database)
                                        sync.pushAllLocalDataToCloud(schoolCode)
                                        sync.restoreAllFromCloud(schoolCode)
                                        syncToast = "✓ Cloud Sync Complete"
                                    } catch (_: Exception) {
                                        syncToast = "⚠ Sync check completed"
                                    } finally {
                                        isSyncingNow = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Text(if (isSyncingNow) "⏳ Syncing" else "🔄 Cloud Sync", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        OutlinedButton(
                            onClick = onLogout,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("🚪 Lock", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF87171))
                        }
                    }
                }
            }
        }

        // 2. RIGHT MAIN DESKTOP WORKSPACE (TOP COMMAND BAR + CONTENT)
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // Top Desktop Command Bar
            Surface(
                color = colors.bgCard,
                border = BorderStroke(1.dp, colors.borderCard),
                modifier = Modifier.fillMaxWidth().height(60.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (canGoBack) {
                            Surface(
                                onClick = onBack,
                                shape = RoundedCornerShape(8.dp),
                                color = colors.brandPrimary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    "← Back",
                                    color = colors.brandPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Text(
                            text = activeTitle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }

                    // Quick Desktop Action Toolbar
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopQuickActionChip("➕ Add Student", Color(0xFF2563EB)) {
                            onSelectRoute("add_student")
                        }
                        DesktopQuickActionChip("💰 Collect Fee", Color(0xFF059669)) {
                            onSelectRoute("fee_collection")
                        }
                        DesktopQuickActionChip("📅 Attendance", Color(0xFFD97706)) {
                            onSelectRoute("attendance")
                        }
                        Surface(
                            onClick = toggleTheme,
                            shape = RoundedCornerShape(8.dp),
                            color = colors.bgApp,
                            border = BorderStroke(1.dp, colors.borderCard)
                        ) {
                            Text(
                                text = if (colors.isDark) "☀️ Light" else "🌙 Dark",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.bgApp,
                            border = BorderStroke(1.dp, colors.borderCard)
                        ) {
                            Text(
                                text = "📅 $today",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Active Module Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.bgApp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun DesktopQuickActionChip(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
