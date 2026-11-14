package com.school.asn.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.SessionEntity
import com.school.asn.presentation.screens.*
import com.school.asn.presentation.theme.SchoolAppTheme
import kotlinx.coroutines.launch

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

@Composable
fun AppNavHost(database: AppDatabase) {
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
            currentSchoolCode = session.schoolCode
            currentSchoolName = session.schoolName
            currentStaffId = session.staffId
            currentStudentId = session.studentId
            initialRoute = when (session.role) {
                "ADMIN" -> "dashboard"
                "STAFF" -> "staff_portal"
                "STUDENT" -> "student_portal"
                else -> "login"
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

    SchoolAppTheme(
        isDark = isDarkTheme,
        onToggleTheme = { isDarkTheme = !isDarkTheme }
    ) {
        saveableStateHolder.SaveableStateProvider(activeRoute) {
            key(activeRoute) {
                when {
                    activeRoute == "login" -> {
                        LoginScreen(
                            database = database,
                            onSchoolLoginSuccess = { code, name ->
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
                                navController.navigate("dashboard", popUpToRoute = "login", inclusive = true)
                            },
                            onStaffLoginSuccess = { staffId, code, name, _ ->
                                currentStaffId = staffId
                                currentSchoolCode = code
                                currentSchoolName = name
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
                                currentStudentId = studentId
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
                                currentSchoolCode = newCode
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
        }
    }
}
