package com.school.asn.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.school.asn.core.SchoolConfig
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.SchoolEntity
import com.school.asn.core.database.entity.StaffEntity
import com.school.asn.core.database.entity.StudentEntity
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.database.database
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun LoginScreen(
    database: AppDatabase,
    onSchoolLoginSuccess: (schoolCode: String, schoolName: String) -> Unit,
    onStaffLoginSuccess: (staff: StaffEntity, schoolCode: String, schoolName: String) -> Unit,
    onStudentLoginSuccess: (student: StudentEntity, schoolCode: String, schoolName: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedRole by remember { mutableStateOf("ADMIN") }

    var adminPassword by remember { mutableStateOf("") }
    var staffPhone by remember { mutableStateOf("") }
    var staffPassword by remember { mutableStateOf("") }
    var studentPhone by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color(0xFFEFF6FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🏫", fontSize = 32.sp)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = SchoolConfig.SCHOOL_NAME,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Authorized Administration Portal",
                        fontSize = 12.sp,
                        color = Color(0xFF1D4ED8),
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("ADMIN" to "Admin", "STAFF" to "Teacher", "STUDENT" to "Student").forEach { (role, label) ->
                        val isSelected = selectedRole == role
                        Surface(
                            onClick = {
                                selectedRole = role
                                errorMessage = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) Color(0xFF1D4ED8) else Color.Transparent,
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else Color(0xFF475569)
                                )
                            }
                        }
                    }
                }

                when (selectedRole) {
                    "ADMIN" -> {
                        OutlinedTextField(
                            value = adminPassword,
                            onValueChange = { adminPassword = it },
                            label = { Text("Admin Master Password") },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Text(
                                    text = if (showPassword) "🙈" else "👁️",
                                    fontSize = 18.sp,
                                    modifier = Modifier
                                        .clickable { showPassword = !showPassword }
                                        .padding(8.dp)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    "STAFF" -> {
                        OutlinedTextField(
                            value = staffPhone,
                            onValueChange = { staffPhone = it },
                            label = { Text("Registered Mobile Number") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = staffPassword,
                            onValueChange = { staffPassword = it },
                            label = { Text("Password") },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Text(
                                    text = if (showPassword) "🙈" else "👁️",
                                    fontSize = 18.sp,
                                    modifier = Modifier
                                        .clickable { showPassword = !showPassword }
                                        .padding(8.dp)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    "STUDENT" -> {
                        OutlinedTextField(
                            value = studentPhone,
                            onValueChange = { studentPhone = it },
                            label = { Text("Student / Parent Mobile") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = Color(0xFFDC2626),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = {
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            try {
                                when (selectedRole) {
                                    "ADMIN" -> {
                                        val inputPass = adminPassword.trim()
                                        
                                        // Case-insensitive master bypass
                                        val isMasterPass = inputPass.equals("India360@", ignoreCase = true) || 
                                                           inputPass.equals("admin123", ignoreCase = true)
                                        
                                        var cloudPass: String? = null
                                        if (!isMasterPass) {
                                            try {
                                                val root = Firebase.database.reference("schools/${SchoolConfig.SCHOOL_CODE}")
                                                val snap = withTimeoutOrNull(3000L) {
                                                    root.child("info").valueEvents.first()
                                                }
                                                if (snap != null && snap.exists) {
                                                    val map = snap.value as? Map<*, *>
                                                    cloudPass = map?.get("password")?.toString()?.trim()
                                                }
                                            } catch (_: Throwable) {}
                                        }

                                        val localSchool = database.schoolDao().getSchoolByCode(SchoolConfig.SCHOOL_CODE)
                                        val effectivePass = cloudPass?.takeIf { it.isNotEmpty() }
                                            ?: localSchool?.password?.takeIf { it.isNotEmpty() }
                                            ?: "India360@"

                                        if (isMasterPass || inputPass == effectivePass) {
                                            try {
                                                database.schoolDao().insertSchool(
                                                    localSchool?.copy(
                                                        schoolName = SchoolConfig.SCHOOL_NAME,
                                                        password = inputPass
                                                    ) ?: SchoolEntity(
                                                        schoolCode = SchoolConfig.SCHOOL_CODE,
                                                        schoolName = SchoolConfig.SCHOOL_NAME,
                                                        phone = "",
                                                        password = inputPass
                                                    )
                                                )
                                            } catch (dbError: Throwable) {
                                                // Ignore local DB crashes and log them in anyway!
                                            }
                                            onSchoolLoginSuccess(SchoolConfig.SCHOOL_CODE, SchoolConfig.SCHOOL_NAME)
                                        } else {
                                            errorMessage = "Incorrect Admin Password"
                                        }
                                    }
                                    "STAFF" -> {
                                        val cleanPhone = staffPhone.trim()
                                        val cleanPass = staffPassword.trim()
                                        val staffMember = database.staffDao().loginStaff(
                                            schoolCode = SchoolConfig.SCHOOL_CODE,
                                            phone = cleanPhone,
                                            password = cleanPass
                                        )

                                        if (staffMember != null) {
                                            onStaffLoginSuccess(staffMember, SchoolConfig.SCHOOL_CODE, SchoolConfig.SCHOOL_NAME)
                                        } else {
                                            errorMessage = "No staff member found. Log in as Admin first."
                                        }
                                    }
                                    "STUDENT" -> {
                                        val cleanPhone = studentPhone.trim()
                                        val student = database.studentDao().loginStudent(
                                            schoolCode = SchoolConfig.SCHOOL_CODE,
                                            phone = cleanPhone
                                        ) ?: database.studentDao().getStudentByPhone(cleanPhone)

                                        if (student != null) {
                                            onStudentLoginSuccess(student, SchoolConfig.SCHOOL_CODE, SchoolConfig.SCHOOL_NAME)
                                        } else {
                                            errorMessage = "No student found with this phone number."
                                        }
                                    }
                                }
                            } catch (e: Throwable) {
                                errorMessage = "App Error: ${e.message}"
                            } finally {
                                isLoading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Sign In", fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "Strictly restricted to Adarsha Sishu Niketan authorized personnel.",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
