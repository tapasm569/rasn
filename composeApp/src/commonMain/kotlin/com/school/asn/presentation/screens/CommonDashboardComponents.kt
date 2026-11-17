package com.school.asn.presentation.screens

import androidx.compose.foundation.verticalScroll as foundationVerticalScroll

import com.school.asn.core.utils.getSystemCurrentDate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.school.asn.presentation.theme.LocalSchoolColors
import com.school.asn.core.database.entity.BatchEntity

@Composable
fun CustomRoundedInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    trailingIcon: String? = null
) {
    val colors = LocalSchoolColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.inputBg,
        border = BorderStroke(1.2.dp, colors.inputBorder),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = value,
                onValueChange = { onValueChange(it.uppercase()) },
                placeholder = {
                    Text(
                        placeholder,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                textStyle = LocalTextStyle.current.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            if (trailingIcon != null) {
                Text(trailingIcon, fontSize = 18.sp, color = colors.brandPrimary)
            }
        }
    }
}

@Composable
fun DropdownTriggerInput(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    val colors = LocalSchoolColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.inputBg,
        border = BorderStroke(1.dp, colors.inputBorder),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(label, fontSize = 11.sp, color = colors.textSecondary)
                Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            }
            Text("▾", fontSize = 14.sp, color = colors.textSecondary)
        }
    }
}

@Composable
fun GenderOptionButton(
    label: String,
    icon: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSchoolColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) colors.brandPrimary.copy(alpha = 0.15f) else colors.bgCard,
        border = BorderStroke(
            1.5.dp,
            if (isSelected) colors.brandPrimary else colors.borderCard
        ),
        modifier = Modifier.height(46.dp).widthIn(min = 100.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(icon, fontSize = 16.sp, color = if (isSelected) colors.brandPrimary else colors.textSecondary, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (isSelected) colors.brandPrimary else colors.textPrimary)
        }
    }
}

@Composable
fun FeePlanPillBanner() {
    val colors = LocalSchoolColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.brandPrimary.copy(alpha = 0.15f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⏱", fontSize = 14.sp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "FEE PLAN • what this student owes",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.brandPrimary
            )
        }
    }
}

@Composable
fun TopCountCard(
    count: String,
    title: String,
    subtitle: String,
    bannerColor: Color,
    icon: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalSchoolColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colors.bgCard,
        border = BorderStroke(1.dp, colors.borderCard),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = modifier
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(bannerColor.copy(alpha = if (colors.isDark) 0.3f else 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, fontSize = 13.sp)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(count, fontWeight = FontWeight.Black, fontSize = 18.sp, color = colors.brandPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = colors.textPrimary)
                Text(subtitle, fontSize = 10.sp, color = colors.textSecondary)
            }
        }
    }
}

@Composable
fun AttendanceProgressBarCard(
    title: String,
    subtitle: String,
    pct: String,
    ratio: String,
    progress: Float = 0f,
    modifier: Modifier = Modifier
) {
    val colors = LocalSchoolColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.bgCard,
        border = BorderStroke(1.dp, colors.borderCard),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("👥", fontSize = 14.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.textPrimary)
                    Text(subtitle, fontSize = 10.sp, color = colors.textSecondary)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(pct, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = colors.brandPrimary)
                Text(ratio, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.brandPrimary)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.borderCard)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(colors.brandPrimary)
                )
            }
        }
    }
}

@Composable
fun LegendPill(label: String, color: Color) {
    val colors = LocalSchoolColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color),
        color = colors.bgCard
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ChartGridCanvas(lineColor: Color) {
    val colors = LocalSchoolColors.current
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stepY = size.height / 5
                val stepX = size.width / 9

                for (i in 0..5) {
                    drawLine(
                        color = colors.borderCard.copy(alpha = 0.6f),
                        start = Offset(0f, i * stepY),
                        end = Offset(size.width, i * stepY),
                        strokeWidth = 1f
                    )
                }
                for (j in 0..9) {
                    drawLine(
                        color = colors.borderCard.copy(alpha = 0.6f),
                        start = Offset(j * stepX, 0f),
                        end = Offset(j * stepX, size.height),
                        strokeWidth = 1f
                    )
                }

                val baseline = size.height
                drawLine(
                    color = lineColor,
                    start = Offset(0f, baseline),
                    end = Offset(size.width, baseline),
                    strokeWidth = 3f
                )
                for (k in 0..9) {
                    drawCircle(
                        color = lineColor,
                        radius = 4f,
                        center = Offset(k * stepX, baseline)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            (1..9).forEach {
                Text(it.toString(), fontSize = 10.sp, color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun FeatureIconItem(
    title: String,
    iconEmoji: String,
    bgColor: Color,
    onClick: () -> Unit
) {
    val colors = LocalSchoolColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bgColor.copy(alpha = if (colors.isDark) 0.25f else 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            Text(iconEmoji, fontSize = 22.sp)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp,
            maxLines = 2
        )
    }
}

@Composable
fun AddNewOptionItem(
    title: String,
    subtitle: String,
    icon: String,
    onClick: () -> Unit
) {
    val colors = LocalSchoolColors.current
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.brandPrimary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                Text(subtitle, fontSize = 12.sp, color = colors.textSecondary)
            }
            Text("›", fontSize = 20.sp, color = colors.textSecondary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun StatMetricTile(
    title: String = "",
    value: String = "",
    icon: String = "",
    bgTint: Color = Color(0xFFEFF6FF),
    textColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val colors = LocalSchoolColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.bgCard,
        border = BorderStroke(1.dp, colors.borderCard),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgTint.copy(alpha = if (colors.isDark) 0.3f else 1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(value, fontSize = 18.sp, fontWeight = FontWeight.Black, color = colors.textPrimary)
                Text(title, fontSize = 11.sp, color = colors.textSecondary, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun ModernActionTile(
    title: String = "",
    desc: String = "",
    emoji: String = "",
    tint: Color = Color(0xFFEFF6FF),
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val colors = LocalSchoolColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colors.bgCard,
        border = BorderStroke(1.dp, colors.borderCard),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = if (colors.isDark) 0.3f else 1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.textPrimary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(desc, fontSize = 11.sp, color = colors.textSecondary, lineHeight = 14.sp)
        }
    }
}

@Composable
fun ModernDatePickerDialog(
    currentDate: String = "",
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalSchoolColors.current
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val sysToday = remember { getSystemCurrentDate() }

    // Properly parse the date or default strictly to TODAY
    val initialDate = remember(currentDate) {
        val cleanDate = currentDate.trim()
        val parts = cleanDate.split(Regex("[/-]"))
        
        if (cleanDate.isNotBlank() && parts.size >= 3) {
            val first = parts[0].toIntOrNull() ?: sysToday.day
            val second = parts[1].toIntOrNull() ?: (sysToday.monthIndex + 1)
            val third = parts[2].toIntOrNull() ?: sysToday.year
            
            if (third > 1000) {
                // Format: DD/MM/YYYY
                Triple(first.coerceIn(1, 31), (second - 1).coerceIn(0, 11), third)
            } else if (first > 1000) {
                // Format: YYYY/MM/DD or YYYY-MM-DD
                Triple(third.coerceIn(1, 31), (second - 1).coerceIn(0, 11), first)
            } else {
                Triple(sysToday.day, sysToday.monthIndex, sysToday.year)
            }
        } else {
            Triple(sysToday.day, sysToday.monthIndex, sysToday.year)
        }
    }

    // Add 'initialDate' as a key so the picker resets to the correct date every time it opens!
    var selectedYear by remember(initialDate) { mutableStateOf(initialDate.third) }
    var selectedMonthIndex by remember(initialDate) { mutableStateOf(initialDate.second) }
    var selectedDay by remember(initialDate) { mutableStateOf(initialDate.first) }
    var isSelectingYear by remember(initialDate) { mutableStateOf(false) }

    val daysInSelectedMonth = remember(selectedMonthIndex, selectedYear) {
        when (selectedMonthIndex) {
            1 -> if (selectedYear % 4 == 0 && (selectedYear % 100 != 0 || selectedYear % 400 == 0)) 29 else 28
            3, 5, 8, 10 -> 30
            else -> 31
        }
    }

    // Recent and student birth years appear right at the top
    val years = remember { (2030 downTo 1980).toList() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.bgCard,
            border = BorderStroke(1.dp, colors.borderCard),
            modifier = Modifier.fillMaxWidth().padding(8.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSelectingYear) "Select Year" else "Select Date",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = colors.textPrimary
                    )
                    TextButton(
                        onClick = {
                            selectedDay = sysToday.day
                            selectedMonthIndex = sysToday.monthIndex
                            selectedYear = sysToday.year
                            isSelectingYear = false
                        }
                    ) {
                        Text("Today", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.brandPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isSelectingYear) {
                        IconButton(onClick = {
                            if (selectedMonthIndex > 0) {
                                selectedMonthIndex -= 1
                            } else {
                                selectedMonthIndex = 11
                                selectedYear -= 1
                            }
                        }) {
                            Text("‹", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.brandPrimary)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(44.dp))
                    }

                    // Tappable Month-Year chip with dropdown arrow
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelectingYear) colors.brandPrimary.copy(alpha = 0.12f) else colors.bgCardHover,
                        border = BorderStroke(1.dp, if (isSelectingYear) colors.brandPrimary else colors.borderCard),
                        modifier = Modifier.clickable { isSelectingYear = !isSelectingYear }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${months[selectedMonthIndex]} $selectedYear",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (isSelectingYear) colors.brandPrimary else colors.textPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSelectingYear) "▲" else "▼",
                                fontSize = 10.sp,
                                color = if (isSelectingYear) colors.brandPrimary else colors.textSecondary
                            )
                        }
                    }

                    if (!isSelectingYear) {
                        IconButton(onClick = {
                            if (selectedMonthIndex < 11) {
                                selectedMonthIndex += 1
                            } else {
                                selectedMonthIndex = 0
                                selectedYear += 1
                            }
                        }) {
                            Text("›", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = colors.brandPrimary)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(44.dp))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isSelectingYear) {
                    // Fast Year Grid using native items(count)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.height(210.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(years.size) { idx ->
                            val yr = years[idx]
                            val isSelectedYr = (yr == selectedYear)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelectedYr) colors.brandPrimary else colors.bgCardHover)
                                    .clickable {
                                        selectedYear = yr
                                        isSelectingYear = false
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = yr.toString(),
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelectedYr) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isSelectedYr) Color.White else colors.textPrimary
                                )
                            }
                        }
                    }
                } else {
                    // Days Grid
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier.height(210.dp)
                    ) {
                        items(daysInSelectedMonth) { idx ->
                            val day = idx + 1
                            val isSelected = (day == selectedDay)
                            Box(
                                modifier = Modifier
                                    .padding(3.dp)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.brandPrimary else Color.Transparent)
                                    .clickable { selectedDay = day },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = day.toString(),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                                    color = if (isSelected) Color.White else colors.textPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val validDay = selectedDay.coerceAtMost(daysInSelectedMonth)
                            val dayStr = if (validDay < 10) "0$validDay" else "$validDay"
                            val monthNum = selectedMonthIndex + 1
                            val monthStr = if (monthNum < 10) "0$monthNum" else "$monthNum"
                            onDateSelected("$dayStr/$monthStr/$selectedYear")
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SubjectDropdownSelector(
    selectedClass: String,
    selectedSubject: String,
    batches: List<BatchEntity>,
    onSubjectSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val classSubjects = remember(selectedClass, batches) {
        val matchedBatch = batches.find { it.batchName.equals(selectedClass, ignoreCase = true) }
        val fromClass = matchedBatch?.subjects
            ?.split(",")
            ?.map { it.trim().uppercase() }
            ?.filter { it.isNotEmpty() && !it.equals("GENERAL", ignoreCase = true) }
            ?: emptyList()

        if (fromClass.isNotEmpty()) {
            fromClass.distinct()
        } else {
            val allAdminSubjects = batches
                .flatMap { it.subjects.split(",") }
                .map { it.trim().uppercase() }
                .filter { it.isNotEmpty() && !it.equals("GENERAL", ignoreCase = true) }
                .distinct()
            if (allAdminSubjects.isNotEmpty()) {
                allAdminSubjects
            } else {
                listOf("BENGALI", "ENGLISH", "MATHEMATICS", "SCIENCE", "HISTORY", "GEOGRAPHY", "COMPUTER", "GENERAL KNOWLEDGE", "DRAWING")
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        DropdownTriggerInput(
            label = if (selectedClass.isEmpty()) "Select Subject (School Admin Subjects)" else "Select Subject ($selectedClass)",
            value = if (selectedSubject.isEmpty()) "SELECT SUBJECT" else selectedSubject.uppercase(),
            onClick = { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 280.dp)
        ) {
            classSubjects.forEach { subj ->
                DropdownMenuItem(
                    text = { Text(subj, fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        onSubjectSelected(subj)
                        expanded = false
                    }
                )
            }
        }
    }
}

// ============================================================================
// UNIVERSAL INTERACTIVE WINDOWS SCROLLBARS (WINDOWS DESKTOP ONLY)
// ============================================================================

val LocalIsDesktop = staticCompositionLocalOf { false }

@Composable
fun Modifier.verticalScroll(
    state: ScrollState,
    enabled: Boolean = true
): Modifier {
    if (!LocalIsDesktop.current) {
        return this.foundationVerticalScroll(state = state, enabled = enabled)
    }
    return this.composed {
        val scope = rememberCoroutineScope()
        val railWidth = 18.dp
        val btnHeight = 22.dp

        Modifier
            .pointerInput(state, enabled) {
                if (!enabled) return@pointerInput
                val railPx = railWidth.toPx()
                val btnPx = btnHeight.toPx()
                detectTapGestures { offset ->
                    if (state.maxValue > 0 && offset.x >= size.width - railPx - 4.dp.toPx()) {
                        when {
                            offset.y <= btnPx -> {
                                scope.launch {
                                    state.animateScrollTo((state.value - 260).coerceAtLeast(0))
                                }
                            }
                            offset.y >= size.height - btnPx -> {
                                scope.launch {
                                    state.animateScrollTo((state.value + 260).coerceAtMost(state.maxValue))
                                }
                            }
                            else -> {
                                val trackHeight = (size.height - 2 * btnPx).coerceAtLeast(1f)
                                val frac = ((offset.y - btnPx) / trackHeight).coerceIn(0f, 1f)
                                scope.launch {
                                    state.animateScrollTo((frac * state.maxValue).toInt())
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(state, enabled) {
                if (!enabled) return@pointerInput
                val railPx = railWidth.toPx()
                val btnPx = btnHeight.toPx()
                var isDraggingRail = false
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        isDraggingRail = state.maxValue > 0 && startOffset.x >= size.width - railPx - 8.dp.toPx()
                    },
                    onDragEnd = { isDraggingRail = false },
                    onDragCancel = { isDraggingRail = false },
                    onVerticalDrag = { change, dragAmount ->
                        if (isDraggingRail && state.maxValue > 0) {
                            change.consume()
                            val trackHeight = (size.height - 2 * btnPx).coerceAtLeast(1f)
                            val deltaScroll = (dragAmount / trackHeight) * state.maxValue
                            scope.launch {
                                state.scrollBy(deltaScroll)
                            }
                        }
                    }
                )
            }
            .drawWithContent {
                drawContent()
                if (enabled && state.maxValue > 0 && size.height > 60.dp.toPx()) {
                    val railW = 14.dp.toPx()
                    val btnH = 20.dp.toPx()
                    val leftX = size.width - railW - 2.dp.toPx()

                    // Track background
                    drawRoundRect(
                        color = Color(0xFF94A3B8).copy(alpha = 0.22f),
                        topLeft = Offset(leftX, 2.dp.toPx()),
                        size = Size(railW, size.height - 4.dp.toPx()),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )

                    // Up Button Box (▲)
                    drawRoundRect(
                        color = Color(0xFF475569).copy(alpha = 0.75f),
                        topLeft = Offset(leftX + 1.dp.toPx(), 2.dp.toPx()),
                        size = Size(railW - 2.dp.toPx(), btnH),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                    val upPath = Path().apply {
                        val cx = leftX + railW / 2f
                        val cy = 2.dp.toPx() + btnH / 2f
                        moveTo(cx, cy - 3.dp.toPx())
                        lineTo(cx - 4.dp.toPx(), cy + 3.dp.toPx())
                        lineTo(cx + 4.dp.toPx(), cy + 3.dp.toPx())
                        close()
                    }
                    drawPath(upPath, color = Color.White)

                    // Down Button Box (▼)
                    val downTop = size.height - btnH - 2.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFF475569).copy(alpha = 0.75f),
                        topLeft = Offset(leftX + 1.dp.toPx(), downTop),
                        size = Size(railW - 2.dp.toPx(), btnH),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                    val downPath = Path().apply {
                        val cx = leftX + railW / 2f
                        val cy = downTop + btnH / 2f
                        moveTo(cx, cy + 3.dp.toPx())
                        lineTo(cx - 4.dp.toPx(), cy - 3.dp.toPx())
                        lineTo(cx + 4.dp.toPx(), cy - 3.dp.toPx())
                        close()
                    }
                    drawPath(downPath, color = Color.White)

                    // Proportional Thumb
                    val trackTop = btnH + 4.dp.toPx()
                    val trackHeight = (size.height - 2 * btnH - 8.dp.toPx()).coerceAtLeast(16.dp.toPx())
                    val totalContent = size.height + state.maxValue
                    val thumbHeight = ((size.height / totalContent) * trackHeight).coerceIn(24.dp.toPx(), trackHeight)
                    val scrollFraction = (state.value.toFloat() / state.maxValue.toFloat()).coerceIn(0f, 1f)
                    val thumbTop = trackTop + scrollFraction * (trackHeight - thumbHeight)

                    drawRoundRect(
                        color = Color(0xFF2563EB).copy(alpha = 0.85f),
                        topLeft = Offset(leftX + 2.dp.toPx(), thumbTop),
                        size = Size(railW - 4.dp.toPx(), thumbHeight),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }
            }
            .then(Modifier.foundationVerticalScroll(state = state, enabled = enabled))
            .padding(end = if (state.maxValue > 0) 16.dp else 0.dp)
    }
}

@Composable
fun LazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    userScrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit
) {
    if (!LocalIsDesktop.current) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = modifier,
            state = state,
            contentPadding = contentPadding,
            reverseLayout = reverseLayout,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            userScrollEnabled = userScrollEnabled,
            content = content
        )
        return
    }

    val canScroll = state.canScrollForward || state.canScrollBackward

    Box(modifier = modifier) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = if (canScroll) 18.dp else 0.dp),
            state = state,
            contentPadding = contentPadding,
            reverseLayout = reverseLayout,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            userScrollEnabled = userScrollEnabled,
            content = content
        )

        if (canScroll) {
            InteractiveLazyColumnScrollbar(
                state = state,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(16.dp)
                    .padding(vertical = 2.dp)
            )
        }
    }
}

@Composable
fun InteractiveLazyColumnScrollbar(
    state: LazyListState,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val layoutInfo = state.layoutInfo
    val totalItems = layoutInfo.totalItemsCount.coerceAtLeast(1)
    val visibleCount = layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
    val firstVisible = state.firstVisibleItemIndex

    val progress = if (totalItems > visibleCount) {
        (firstVisible.toFloat() / (totalItems - visibleCount).toFloat()).coerceIn(0f, 1f)
    } else 0f

    val thumbFraction = (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.12f, 1f)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF94A3B8).copy(alpha = 0.22f)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ▲ Up Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(Color(0xFF475569).copy(alpha = 0.8f))
                .clickable {
                    scope.launch { state.animateScrollBy(-320f) }
                },
            contentAlignment = Alignment.Center
        ) {
            Text("▲", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
        }

        // Draggable Track & Thumb
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(state, totalItems, visibleCount) {
                    detectTapGestures { offset ->
                        val frac = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        val targetIndex = (frac * (totalItems - 1)).toInt().coerceIn(0, totalItems - 1)
                        scope.launch { state.scrollToItem(targetIndex) }
                    }
                }
                .pointerInput(state) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            state.scrollBy(dragAmount * 3.2f)
                        }
                    }
                }
        ) {
            val trackH = maxHeight
            val thumbH = (trackH * thumbFraction).coerceAtLeast(24.dp)
            val maxOffset = (trackH - thumbH).coerceAtLeast(0.dp)
            val thumbOffset = maxOffset * progress

            Box(
                modifier = Modifier
                    .offset(y = thumbOffset)
                    .padding(horizontal = 2.dp)
                    .fillMaxWidth()
                    .height(thumbH)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF2563EB).copy(alpha = 0.88f))
            )
        }

        // ▼ Down Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .background(Color(0xFF475569).copy(alpha = 0.8f))
                .clickable {
                    scope.launch { state.animateScrollBy(320f) }
                },
            contentAlignment = Alignment.Center
        ) {
            Text("▼", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

// Native BottomSheet on Android; Desktop Scrollable Dialog Sheet on Windows
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = Color.White,
    contentColor: Color = Color(0xFF0F172A),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = Color.Black.copy(alpha = 0.5f),
    dragHandle: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!LocalIsDesktop.current) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            sheetState = sheetState,
            shape = shape,
            containerColor = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            scrimColor = scrimColor,
            dragHandle = dragHandle ?: { BottomSheetDefaults.DragHandle() },
            content = content
        )
        return
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = 12.dp,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = 650.dp)
                .padding(vertical = 12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (dragHandle != null) {
                            dragHandle()
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(width = 42.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFCBD5E1))
                            )
                        }
                    }
                    Surface(
                        onClick = onDismissRequest,
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF1F5F9)
                    ) {
                        Text(
                            "✕ Close",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF475569),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFFE2E8F0).copy(alpha = 0.7f))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = content
                )
            }
        }
    }
}
