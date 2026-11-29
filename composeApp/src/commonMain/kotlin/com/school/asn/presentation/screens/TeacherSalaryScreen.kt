package com.school.asn.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.ExpenseEntity
import com.school.asn.core.database.entity.StaffEntity
import com.school.asn.core.utils.ProfileAvatar
import com.school.asn.core.utils.getSystemCurrentDate
import com.school.asn.presentation.theme.LocalSchoolColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherSalaryScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val payingStaffIds = remember { mutableStateListOf<Long>() }
    val sysToday = remember { getSystemCurrentDate() }

    val staffList by database.staffDao().getStaffBySchool(schoolCode).collectAsState(initial = emptyList())
    val allExpenses by database.expenseDao().getExpensesBySchool(schoolCode).collectAsState(initial = emptyList())

    val currentMonthKey = "${(sysToday.monthIndex + 1).toString().padStart(2, '0')}/${sysToday.year}"

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Teacher & Staff Salaries", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            val totalMonthlyPayroll = staffList.sumOf { it.salary }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFEFF6FF),
                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ACTIVE STAFF",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF2563EB),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "${staffList.size} ${if (staffList.size == 1) "Member" else "Members"}",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1E3A8A),
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(36.dp)
                            .background(Color(0xFFBFDBFE))
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 16.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            "MONTHLY PAYROLL",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF2563EB),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "₹${totalMonthlyPayroll.toInt()}",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1E3A8A),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (staffList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No teachers or staff added yet.", fontWeight = FontWeight.Bold, color = colors.textSecondary)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(staffList) { staff ->
                        // Check if salary for current month is already paid via expense records
                        val isPaidThisMonth = allExpenses.any { exp ->
                            exp.category.equals("Salary", ignoreCase = true) &&
                            exp.title.contains(staff.name, ignoreCase = true) &&
                            exp.date.contains(currentMonthKey)
                        }

                        StylishStaffSalaryCard(
                            staff = staff,
                            isPaid = isPaidThisMonth,
                            currentMonth = currentMonthKey,
                            onPaySalary = {
                                if (!isPaidThisMonth && staff.id !in payingStaffIds) {
                                    payingStaffIds.add(staff.id)
                                    scope.launch {
                                        try {
                                            val payoutAmount = staff.salary
                                            if (payoutAmount > 0.0) {
                                                val _ent = ExpenseEntity(
                                                    schoolCode = schoolCode,
                                                    title = "Salary Payout: ${staff.name}",
                                                    category = "Salary",
                                                    amount = payoutAmount,
                                                    date = sysToday.formatted,
                                                    notes = "Monthly salary for $currentMonthKey"
                                                )
                                                val _id = database.expenseDao().insertExpense(_ent)
                                                val _final = if (_id > 0L) _ent.copy(id = _id) else _ent
                                                try {
                                                    com.school.asn.core.firebase.FirestoreSyncService(database).pushExpense(schoolCode, _final)
                                                } catch (_: Exception) {}
                                            }
                                        } finally {
                                            payingStaffIds.remove(staff.id)
                                        }
                                    }
                                }
                            },
                            onCall = {
                                if (staff.phone.isNotBlank()) {
                                    uriHandler.openUri("tel:${staff.phone}")
                                }
                            },
                            onWhatsApp = {
                                val cleanPhone = staff.phone.replace("+", "").trim()
                                val msg = "Dear ${staff.name}, this is a notification from school administration regarding your monthly salary for $currentMonthKey (₹${staff.salary.toInt()})."
                                uriHandler.openUri("https://wa.me/$cleanPhone?text=${urlEncode(msg)}")
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StylishStaffSalaryCard(
    staff: StaffEntity,
    isPaid: Boolean,
    currentMonth: String,
    onPaySalary: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit
) {
    val colors = LocalSchoolColors.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.bgCard,
        border = BorderStroke(1.dp, colors.borderCard),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Avatar + Name/Role + Paid/Due Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProfileAvatar(
                    photoBase64 = staff.photoBase64,
                    name = staff.name,
                    fallbackEmoji = "👩‍🏫",
                    size = 48.dp,
                    cornerRadius = 14.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = staff.name.ifEmpty { "Staff Member" },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = staff.role.ifEmpty { "Teacher" },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.brandPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPaid) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, if (isPaid) Color(0xFF86EFAC) else Color(0xFFFCD34D))
                ) {
                    Text(
                        text = if (isPaid) "✓ Paid" else "Due • $currentMonth",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        color = if (isPaid) Color(0xFF15803D) else Color(0xFFB45309),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            // Salary & Contact Info Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.bgApp,
                border = BorderStroke(1.dp, colors.borderCard.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "MONTHLY SALARY",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "₹${staff.salary.toInt()}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = colors.textPrimary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "📱 ${staff.phone.ifEmpty { "N/A" }}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Cycle: $currentMonth",
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Action Row: Call + WhatsApp + Pay Salary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onCall,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF2563EB).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.3f)),
                    modifier = Modifier.weight(1f).height(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("📞 Call", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB), maxLines = 1)
                    }
                }

                Surface(
                    onClick = onWhatsApp,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1.15f).height(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("💬 WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), maxLines = 1)
                    }
                }

                if (!isPaid) {
                    Button(
                        onClick = onPaySalary,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1.25f).height(40.dp)
                    ) {
                        Text("💳 Pay Salary", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.weight(1.1f).height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("✓ Settled", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun urlEncode(s: String): String {
    return s.replace(" ", "%20").replace("\n", "%0A")
}
