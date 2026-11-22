package com.school.asn.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.school.asn.core.database.AppDatabase
import com.school.asn.core.database.entity.FeeRecordEntity
import com.school.asn.core.database.entity.LateFeeRuleEntity
import com.school.asn.core.database.entity.SchoolEntity
import com.school.asn.core.database.entity.StudentEntity
import com.school.asn.core.firebase.FirestoreSyncService
import com.school.asn.core.utils.*
import com.school.asn.presentation.theme.LocalSchoolColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeeCollectionScreen(
    database: AppDatabase,
    schoolCode: String,
    onNavigateBack: () -> Unit,
    initialStudentId: Long? = null
) {
    val colors = LocalSchoolColors.current
    val scope = rememberCoroutineScope()
    val sysDate = remember { getSystemCurrentDate() }

    val students by database.studentDao().getStudentsBySchool(schoolCode).collectAsState(initial = emptyList())
    val batches by database.batchDao().getBatchesBySchool(schoolCode).collectAsState(initial = emptyList())
    val allFeeRecords by database.feeDao().getFeeRecordsBySchool(schoolCode).collectAsState(initial = emptyList())
    val rawPenaltyRules by database.feeDao().getLateFeeRulesBySchool(schoolCode).collectAsState(initial = emptyList())
    val allSchools by database.schoolDao().getAllSchools().collectAsState(initial = emptyList())
    val currentSchool: SchoolEntity? = remember(allSchools, schoolCode) {
        allSchools.find { it.schoolCode.equals(schoolCode, ignoreCase = true) }
    }

    val effectiveRules = remember(rawPenaltyRules, schoolCode) {
        FeeCalculator.effectiveRules(rawPenaltyRules, schoolCode)
    }

    var selectedClassFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedStudentId by remember(initialStudentId) { mutableStateOf<Long?>(initialStudentId) }
    val selectedStudent = remember(students, selectedStudentId) {
        val id = selectedStudentId ?: return@remember null
        students.find { it.id == id }
    }
    var showStudentDropdown by remember { mutableStateOf(false) }

    val selectedMonthKeys = remember { mutableStateListOf<String>() }
    var fineToChargeText by remember { mutableStateOf("0.00") }
    var cashReceivedText by remember { mutableStateOf("0.00") }
    var paymentMode by remember { mutableStateOf("CASH") }
    var isSaving by remember { mutableStateOf(false) }

    var showPenaltyDialog by remember { mutableStateOf(false) }
    var lastSavedReceipt by remember { mutableStateOf<Pair<StudentEntity, FeeRecordEntity>?>(null) }

    val classOptions = remember(batches, students) {
        listOf("ALL") + (batches.map { it.batchName } + students.map { it.gradeClass }).filter { it.isNotBlank() }.distinct()
    }

    val filteredStudents = remember(students, selectedClassFilter, searchQuery) {
        students.filter { st ->
            val matchesClass = selectedClassFilter == "ALL" || st.gradeClass.equals(selectedClassFilter, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                st.name.contains(searchQuery, ignoreCase = true) ||
                st.rollNo.contains(searchQuery, ignoreCase = true)
            matchesClass && matchesSearch
        }
    }

    // Compute month-by-month due status for the selected student
    val studentMonths = remember(selectedStudent, allFeeRecords, effectiveRules, batches, sysDate) {
        val st = selectedStudent ?: return@remember emptyList()
        val stPayments = allFeeRecords.filter { it.studentId == st.id }
        val batch = batches.find { it.batchName.equals(st.gradeClass, ignoreCase = true) }
        val rate = if (st.monthlyFee > 0.0) st.monthlyFee else (batch?.defaultMonthlyTuition ?: 0.0)
        FeeCalculator.calculateDueMonthsWithAmounts(st, stPayments, effectiveRules, rate, sysDate)
    }

    val selectedMonthObjects = remember(studentMonths, selectedMonthKeys.size) {
        studentMonths.filter { it.periodKey in selectedMonthKeys }
            .sortedWith(compareBy({ it.academicYear }, { it.monthIndex }))
    }

    val calculatedBaseSum = selectedMonthObjects.sumOf { it.baseFee }
    val calculatedLateFine = selectedMonthObjects.sumOf { it.lateFee }

    LaunchedEffect(selectedStudentId) {
        selectedMonthKeys.clear()
    }

    // Auto-update fine & cash inputs when month checkboxes change
    LaunchedEffect(selectedMonthObjects) {
        fineToChargeText = FeeCalculator.formatMoney(calculatedLateFine)
        val total = calculatedBaseSum + calculatedLateFine
        cashReceivedText = FeeCalculator.formatMoney(total)
    }

    val userFineCharged = fineToChargeText.toDoubleOrNull() ?: 0.0
    val userCashReceived = cashReceivedText.toDoubleOrNull() ?: 0.0
    val waivedFine = maxOf(0.0, calculatedLateFine - userFineCharged)
    val totalBillable = calculatedBaseSum + userFineCharged

    // Sequential FIFO Allocation Preview
    val actualFinePaid = minOf(userFineCharged, userCashReceived)
    val cashForBase = maxOf(0.0, userCashReceived - actualFinePaid)

    val allocationSummary = remember(selectedMonthObjects, userFineCharged, userCashReceived, waivedFine) {
        if (selectedMonthObjects.isEmpty()) return@remember "No due months selected"
        var remCash = cashForBase
        val parts = mutableListOf<String>()
        if (userFineCharged > 0.0) {
            parts.add("Fine: ₹${FeeCalculator.formatMoney(actualFinePaid)}")
        } else if (waivedFine > 0.0) {
            parts.add("Fine: Waived ₹${FeeCalculator.formatMoney(waivedFine)}")
        }
        for (m in selectedMonthObjects) {
            val allocated = minOf(remCash, m.baseFee)
            val remAfter = m.baseFee - allocated
            if (remAfter <= 0.01) {
                parts.add("${m.monthName}: ₹${allocated.toInt()} (Full)")
            } else if (allocated > 0.0) {
                parts.add("${m.monthName}: ₹${allocated.toInt()} (Partial, ₹${remAfter.toInt()} Due)")
            } else {
                parts.add("${m.monthName}: ₹0 (₹${m.baseFee.toInt()} Due)")
            }
            remCash = maxOf(0.0, remCash - allocated)
        }
        parts.joinToString("  •  ")
    }

    Scaffold(
        containerColor = colors.bgApp,
        topBar = {
            TopAppBar(
                title = { Text("Fee Collection Counter", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }
                },
                actions = {
                    Surface(
                        onClick = { showPenaltyDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Text(
                            "⚙ Penalty Slabs",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFB45309),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bgApp)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Class Filter Pills
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(classOptions) { cls ->
                        val isSel = selectedClassFilter == cls
                        Surface(
                            onClick = {
                                selectedClassFilter = cls
                                selectedStudentId = null
                                selectedMonthKeys.clear()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) colors.brandPrimary else colors.bgCard,
                            border = BorderStroke(1.dp, if (isSel) colors.brandPrimary else colors.borderCard)
                        ) {
                            Text(
                                text = if (cls == "ALL") "All Classes" else cls,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSel) Color.White else colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 2. Student Search & Selector Card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.bgCard,
                    border = BorderStroke(1.dp, colors.borderCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("🔍 Search Student Name or Roll...", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Box {
                            DropdownTriggerInput(
                                label = "Select Student",
                                value = selectedStudent?.let { "${it.name} (${it.gradeClass} • Roll ${it.rollNo})" }
                                    ?: "Select Student (${filteredStudents.size})",
                                onClick = { showStudentDropdown = true }
                            )
                            DropdownMenu(
                                expanded = showStudentDropdown,
                                onDismissRequest = { showStudentDropdown = false },
                                modifier = Modifier.heightIn(max = 280.dp)
                            ) {
                                filteredStudents.forEach { st ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${st.name} (${st.gradeClass}) - Roll ${st.rollNo} • ₹${st.monthlyFee.toInt()}/m")
                                        },
                                        onClick = {
                                            selectedStudentId = st.id
                                            selectedMonthKeys.clear()
                                            showStudentDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        selectedStudent?.let { st ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF0F7FF), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                ProfileAvatar(
                                    photoBase64 = st.photoBase64,
                                    name = st.name,
                                    fallbackEmoji = "🎓",
                                    size = 42.dp,
                                    cornerRadius = 10.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${st.name} (Roll: ${st.rollNo})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F3D6E))
                                    Text("Class: ${st.gradeClass}  |  Monthly Fee: ₹${st.monthlyFee.toInt()}", fontSize = 11.5.sp, color = Color(0xFF475569))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Month-by-Month Selection Cards
            if (selectedStudent != null) {
                item {
                    Text(
                        "SELECT FEE MONTHS (${studentMonths.count { !it.isPaid }} Unpaid)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textSecondary
                    )
                }

                items(studentMonths, key = { it.periodKey }) { m ->
                    val isChecked = m.periodKey in selectedMonthKeys
                    val badgeBg = when {
                        m.isPaid -> Color(0xFFDCFCE7)
                        m.paidAmount > 0.0 -> Color(0xFFFFEDD5)
                        m.isDue -> Color(0xFFFEE2E2)
                        else -> Color(0xFFFEF3C7)
                    }
                    val badgeFg = when {
                        m.isPaid -> Color(0xFF16A34A)
                        m.paidAmount > 0.0 -> Color(0xFFEA580C)
                        m.isDue -> Color(0xFFDC2626)
                        else -> Color(0xFFD97706)
                    }
                    val badgeLabel = when {
                        m.isPaid -> "PAID"
                        m.paidAmount > 0.0 -> "PARTIAL: ₹${m.baseFee.toInt()} Due"
                        m.isDue -> "DUE"
                        else -> "ADVANCE"
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.bgCard,
                        border = BorderStroke(
                            if (isChecked) 2.dp else 1.dp,
                            if (isChecked) Color(0xFF0F3D6E) else colors.borderCard
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !m.isPaid) {
                                if (isChecked) selectedMonthKeys.remove(m.periodKey)
                                else selectedMonthKeys.add(m.periodKey)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                enabled = !m.isPaid,
                                onCheckedChange = { checked ->
                                    if (checked) selectedMonthKeys.add(m.periodKey)
                                    else selectedMonthKeys.remove(m.periodKey)
                                }
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                                Text("${m.monthName} ${m.academicYear}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F3D6E))
                                val sub = when {
                                    m.isPaid -> "Settled (₹${m.paidAmount.toInt()})"
                                    m.paidAmount > 0.0 -> "Paid: ₹${m.paidAmount.toInt()} / ₹${m.fullMonthlyFee.toInt()} | Fine: ₹${m.lateFee.toInt()}"
                                    m.isDue -> "Fee: ₹${m.baseFee.toInt()} | Fine: ₹${m.lateFee.toInt()}"
                                    else -> "Advance Fee: ₹${m.baseFee.toInt()}"
                                }
                                Text(sub, fontSize = 11.5.sp, color = colors.textSecondary)
                            }
                            Surface(shape = RoundedCornerShape(20.dp), color = badgeBg) {
                                Text(
                                    badgeLabel,
                                    color = badgeFg,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Counter Settlement Card (Penalty Waiver + FIFO Partial Cash + Confirm)
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        border = BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // 3-Column Metrics Header
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("Base Fee", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("₹${FeeCalculator.formatMoney(calculatedBaseSum)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F3D6E))
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Late Fine", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("₹${FeeCalculator.formatMoney(userFineCharged)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Total Billable", fontSize = 11.sp, color = Color(0xFF64748B))
                                    Text("₹${FeeCalculator.formatMoney(totalBillable)}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F3D6E))
                                }
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            // Fine to Charge + 1-Tap Waive Button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Fine to Charge (₹):", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = fineToChargeText,
                                    onValueChange = { input ->
                                        fineToChargeText = input
                                        val f = input.toDoubleOrNull() ?: 0.0
                                        cashReceivedText = FeeCalculator.formatMoney(calculatedBaseSum + f)
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(96.dp)
                                )
                                Surface(
                                    onClick = {
                                        fineToChargeText = "0.00"
                                        cashReceivedText = FeeCalculator.formatMoney(calculatedBaseSum)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEE2E2)
                                ) {
                                    Text(
                                        "Waive ₹0",
                                        color = Color(0xFFDC2626),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                    )
                                }
                            }

                            // Cash Received + Exact / Full Button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Cash Received (₹):", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A), modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = cashReceivedText,
                                    onValueChange = { cashReceivedText = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(105.dp)
                                )
                                Surface(
                                    onClick = {
                                        cashReceivedText = FeeCalculator.formatMoney(totalBillable)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFDCFCE7)
                                ) {
                                    Text(
                                        "Exact / Full",
                                        color = Color(0xFF16A34A),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                    )
                                }
                            }

                            // Payment Mode Selector
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("CASH", "UPI / ONLINE", "BANK").forEach { mode ->
                                    val sel = paymentMode == mode
                                    Surface(
                                        onClick = { paymentMode = mode },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (sel) Color(0xFF0F3D6E) else Color(0xFFF1F5F9)
                                    ) {
                                        Text(
                                            mode,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sel) Color.White else Color(0xFF475569),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            // Live FIFO Allocation Preview Ribbon
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF0FDF4),
                                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = allocationSummary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF15803D),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            // Confirm Payment Button
                            Button(
                                enabled = !isSaving && selectedMonthObjects.isNotEmpty() && userCashReceived > 0.0 && userCashReceived <= totalBillable + 0.01,
                                onClick = {
                                    val st = selectedStudent ?: run { isSaving = false; return@Button }
                                    isSaving = true
                                    scope.launch {
                                        try {
                                            var remCash = cashForBase
                                            val tokens = mutableListOf<String>()
                                            for (m in selectedMonthObjects) {
                                                val allocated = minOf(remCash, m.baseFee)
                                                if (allocated > 0.0) {
                                                    tokens.add("${m.periodKey}:${FeeCalculator.formatMoney(allocated)}")
                                                }
                                                remCash = maxOf(0.0, remCash - allocated)
                                            }
                                            val receiptNo = "REC-${getCurrentEpochMillis()}"
                                            val record = FeeRecordEntity(
                                                schoolCode = schoolCode,
                                                studentId = st.id,
                                                studentName = st.name,
                                                gradeClass = st.gradeClass,
                                                amountPaid = userCashReceived,
                                                paymentDate = sysDate.formatted,
                                                feeMonth = tokens.joinToString(","),
                                                paymentMode = paymentMode,
                                                remarks = if (waivedFine > 0.0) "Fine waived: ₹${FeeCalculator.formatMoney(waivedFine)}" else "Counter Fee Receipt $receiptNo",
                                                receiptNo = receiptNo,
                                                baseAmount = cashForBase,
                                                lateFeeAmount = actualFinePaid,
                                                waivedFineAmount = waivedFine
                                            )
                                            val savedId = database.feeDao().insertFeeRecord(record)
                                            val finalRecord = if (savedId > 0L) record.copy(id = savedId) else record
                                            try {
                                                FirestoreSyncService(database).pushFeeRecord(schoolCode, finalRecord)
                                            } catch (_: Exception) {}

                                            selectedMonthKeys.clear()
                                            lastSavedReceipt = Pair(st, finalRecord)
                                        } finally {
                                            isSaving = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F3D6E)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Text(
                                    if (selectedMonthObjects.isNotEmpty() && userCashReceived > 0.0)
                                        "Confirm Payment (₹${FeeCalculator.formatMoney(userCashReceived)}) & Record"
                                    else
                                        "Confirm Payment & Record",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // 5. Recent Payments (Tap any card to View PDF or Thermal Print)
            item {
                Text(
                    "Recent Receipts (${allFeeRecords.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            items(allFeeRecords.take(25)) { fee ->
                val stObj = students.find { it.id == fee.studentId }
                Surface(
                    onClick = {
                        val s = stObj ?: StudentEntity(id = fee.studentId, schoolCode = schoolCode, name = fee.studentName, gradeClass = fee.gradeClass)
                        lastSavedReceipt = Pair(s, fee)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = colors.bgCard,
                    border = BorderStroke(1.dp, colors.borderCard),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fee.studentName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.textPrimary)
                            Text("For: ${FeeCalculator.formatPaidMonthsReadable(fee.feeMonth)}", fontSize = 11.5.sp, color = colors.textSecondary)
                            Text("${fee.paymentDate} • ${fee.paymentMode}", fontSize = 11.sp, color = colors.brandPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("₹${FeeCalculator.formatMoney(fee.amountPaid)}", fontWeight = FontWeight.Black, fontSize = 15.sp, color = colors.success)
                            Text("🖨 Receipt →", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Receipt Action Dialog (PDF Receipt & Bluetooth Thermal Printer)
    lastSavedReceipt?.let { (st, fee) ->
        AlertDialog(
            onDismissRequest = { lastSavedReceipt = null },
            containerColor = Color.White,
            title = { Text("Receipt Ready (${fee.receiptNo.ifBlank { "REC-${fee.id}" }})", fontWeight = FontWeight.Bold, color = Color(0xFF0F3D6E)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Student: ${st.name} (${st.gradeClass})", fontWeight = FontWeight.SemiBold)
                    Text("Total Paid: ₹${FeeCalculator.formatMoney(fee.amountPaid)}", fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                    if (fee.waivedFineAmount > 0.0) {
                        Text("Fine Waived: ₹${FeeCalculator.formatMoney(fee.waivedFineAmount)}", color = Color(0xFFDC2626), fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { generateAndOpenFeeReceiptPdf(currentSchool, st, fee) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F3D6E)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📄 View / Print / Share A4 PDF Receipt", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { printThermalFeeReceipt(currentSchool, st, fee) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🖨 Print on Bluetooth Thermal Printer", fontWeight = FontWeight.Bold, color = Color(0xFF0F3D6E))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { lastSavedReceipt = null }) { Text("Close") }
            }
        )
    }

    // Day-Wise Penalty Slabs Configuration Dialog
    if (showPenaltyDialog) {
        val editableSlabs = remember(effectiveRules) {
            mutableStateListOf<Triple<String, String, String>>().apply {
                effectiveRules.forEach {
                    add(Triple(it.dayFrom.toString(), if (it.dayTo >= 9999) "" else it.dayTo.toString(), it.fineAmount.toInt().toString()))
                }
            }
        }
        Dialog(onDismissRequest = { showPenaltyDialog = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("⚙ Day-Wise Penalty Slabs", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F3D6E))
                    Text("Counting starts on the 1st of the following month for each unpaid month.", fontSize = 12.sp, color = Color(0xFF64748B))

                    editableSlabs.forEachIndexed { idx, slab ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = slab.first,
                                onValueChange = { editableSlabs[idx] = slab.copy(first = it) },
                                label = { Text("From") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = slab.second,
                                onValueChange = { editableSlabs[idx] = slab.copy(second = it) },
                                label = { Text("To") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = slab.third,
                                onValueChange = { editableSlabs[idx] = slab.copy(third = it) },
                                label = { Text("Fine ₹") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { editableSlabs.removeAt(idx) }) {
                                Text("✕", color = Color.Red, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { editableSlabs.add(Triple("", "", "0")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("+ Add Penalty Slab") }

                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { showPenaltyDialog = false }) { Text("Cancel") }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val parsed = editableSlabs.mapNotNull { (fStr, tStr, aStr) ->
                                    val f = fStr.toIntOrNull() ?: return@mapNotNull null
                                    val t = if (tStr.isBlank()) 9999 else (tStr.toIntOrNull() ?: return@mapNotNull null)
                                    val a = aStr.toDoubleOrNull() ?: return@mapNotNull null
                                    LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = f, dayTo = t, fineAmount = a)
                                }.sortedBy { it.dayFrom }

                                if (parsed.isNotEmpty()) {
                                    scope.launch {
                                        database.feeDao().replaceAllLateFeeRules(schoolCode, parsed)
                                        try {
                                            FirestoreSyncService(database).pushLateFeeRules(schoolCode, parsed)
                                        } catch (_: Exception) {}
                                        showPenaltyDialog = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F3D6E))
                        ) { Text("Save Slabs") }
                    }
                }
            }
        }
    }
}
