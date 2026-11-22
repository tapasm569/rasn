package com.school.asn.core.utils

import com.school.asn.core.database.entity.FeeRecordEntity
import com.school.asn.core.database.entity.LateFeeRuleEntity
import com.school.asn.core.database.entity.StudentEntity
import kotlin.math.abs
import kotlin.math.round

data class MonthDueStatus(
    val academicYear: Int,
    val monthIndex: Int, // 1..12
    val monthName: String,
    val baseFee: Double,        // Remaining unpaid base fee for this month
    val lateFee: Double,        // Slab penalty for this month
    val isDue: Boolean,
    val isPaid: Boolean,
    val fullMonthlyFee: Double = baseFee,
    val paidAmount: Double = 0.0
) {
    val periodKey: String
        get() = if (academicYear == 0 && monthIndex == 0) "PREV_DUE" else "${monthIndex.toString().padStart(2, '0')}/$academicYear"
}

object FeeCalculator {

    private val MONTH_NAMES = arrayOf(
        "January", "February", "March", "April",
        "May", "June", "July", "August",
        "September", "October", "November", "December"
    )

    fun formatMoney(value: Double): String {
        val rounded = round(value * 100.0) / 100.0
        val sign = if (rounded < 0.0) "-" else ""
        val absRounded = abs(rounded)
        val intPart = absRounded.toLong()
        val decPart = round((absRounded - intPart) * 100.0).toInt().coerceIn(0, 99)
        return "$sign$intPart.${decPart.toString().padStart(2, '0')}"
    }

    fun defaultPenaltyRules(schoolCode: String = ""): List<LateFeeRuleEntity> = listOf(
        LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = 1, dayTo = 4, fineAmount = 0.0),
        LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = 5, dayTo = 9, fineAmount = 20.0),
        LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = 10, dayTo = 19, fineAmount = 40.0),
        LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = 20, dayTo = 29, fineAmount = 60.0),
        LateFeeRuleEntity(schoolCode = schoolCode, dayFrom = 30, dayTo = 9999, fineAmount = 100.0)
    )

    fun effectiveRules(rules: List<LateFeeRuleEntity>, schoolCode: String = ""): List<LateFeeRuleEntity> {
        return if (rules.isEmpty()) defaultPenaltyRules(schoolCode) else rules.sortedBy { it.dayFrom }
    }

    /**
     * Parses both FIFO allocated tokens ("01/2026:200.00, 02/2026:50.00" or "2026-01:200.00")
     * and legacy tokens ("10/2026" or "Admission Fee") into a per-month paid map ("MM/YYYY" -> amount).
     */
    fun parsePaidMonthAmounts(
        payments: List<FeeRecordEntity>,
        studentMonthlyFee: Double,
        defaultYear: Int = 2026
    ): Map<String, Double> {
        val allocations = mutableMapOf<String, Double>()
        var unallocatedCredit = 0.0

        for (payment in payments) {
            val raw = payment.feeMonth.trim()
            val effectiveBase = if (payment.baseAmount > 0.0) {
                payment.baseAmount
            } else {
                maxOf(0.0, payment.amountPaid - payment.lateFeeAmount)
            }

            if (raw.isBlank() || raw.equals("Admission Fee", ignoreCase = true) || raw.equals("General", ignoreCase = true)) {
                unallocatedCredit += effectiveBase
                continue
            }

            val tokens = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
            if (tokens.isEmpty()) {
                unallocatedCredit += effectiveBase
                continue
            }

            var matchedAnyPeriod = false
            for (token in tokens) {
                val keyPart = if (token.contains(":")) token.substringBefore(":").trim() else token
                val amtPart = if (token.contains(":")) token.substringAfter(":").trim().toDoubleOrNull() else null
                val normalizedKey = normalizePeriodKey(keyPart, defaultYear)

                if (normalizedKey != null) {
                    matchedAnyPeriod = true
                    val credit = amtPart ?: if (tokens.size == 1) effectiveBase else (effectiveBase / tokens.size)
                    allocations[normalizedKey] = (allocations[normalizedKey] ?: 0.0) + credit
                }
            }

            if (!matchedAnyPeriod) {
                unallocatedCredit += effectiveBase
            }
        }

        if (unallocatedCredit > 0.0) {
            allocations["__UNALLOCATED__"] = unallocatedCredit
        }
        return allocations
    }

    private fun normalizePeriodKey(token: String, defaultYear: Int): String? {
        if (token.equals("PREV_DUE", ignoreCase = true) || token.equals("Previous Due", ignoreCase = true)) {
            return "PREV_DUE"
        }
        if (token.matches(Regex("\\d{1,2}/\\d{4}"))) {
            val parts = token.split("/")
            val m = parts[0].toIntOrNull() ?: return null
            val y = parts[1].toIntOrNull() ?: return null
            if (m in 1..12) return "${m.toString().padStart(2, '0')}/$y"
        } else if (token.matches(Regex("\\d{4}-\\d{1,2}"))) {
            val parts = token.split("-")
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (m in 1..12) return "${m.toString().padStart(2, '0')}/$y"
        } else {
            val m = token.toIntOrNull()
            if (m != null && m in 1..12) {
                return "${m.toString().padStart(2, '0')}/$defaultYear"
            }
        }
        return null
    }

    fun calculateDueMonthsWithAmounts(
        student: StudentEntity,
        payments: List<FeeRecordEntity>,
        rules: List<LateFeeRuleEntity>,
        effectiveMonthlyFee: Double = student.monthlyFee,
        sysDate: CurrentDateData = getSystemCurrentDate()
    ): List<MonthDueStatus> {
        val currentYear = sysDate.year
        val currentMonth = sysDate.monthIndex + 1 // 1..12
        val currentDay = sysDate.day

        // Parse admission month/year from DD/MM/YYYY or YYYY-MM-DD
        var startYear = currentYear
        var startMonth = 1
        val adm = student.admissionDate.trim()
        if (adm.contains("/")) {
            val parts = adm.split("/")
            if (parts.size >= 3) {
                startMonth = parts[1].toIntOrNull()?.coerceIn(1, 12) ?: 1
                startYear = parts[2].toIntOrNull() ?: currentYear
            }
        } else if (adm.contains("-")) {
            val parts = adm.split("-")
            if (parts.size >= 2) {
                startYear = parts[0].toIntOrNull() ?: currentYear
                startMonth = parts[1].toIntOrNull()?.coerceIn(1, 12) ?: 1
            }
        }
        if (startYear > currentYear) startYear = currentYear

        val rawMap = parsePaidMonthAmounts(payments, effectiveMonthlyFee, currentYear).toMutableMap()
        var extraCredit = rawMap.remove("__UNALLOCATED__") ?: 0.0
        var remainingFineCredit = payments.sumOf { maxOf(0.0, it.lateFeeAmount) + maxOf(0.0, it.waivedFineAmount) }

        val statuses = mutableListOf<MonthDueStatus>()
        if (student.admissionFee > 0.0) {
            var prevPaid = rawMap["PREV_DUE"] ?: 0.0
            if (prevPaid > student.admissionFee) {
                extraCredit += (prevPaid - student.admissionFee)
                prevPaid = student.admissionFee
            }
            if (extraCredit > 0.0 && prevPaid < student.admissionFee) {
                val needed = student.admissionFee - prevPaid
                val applied = minOf(extraCredit, needed)
                prevPaid += applied
                extraCredit -= applied
            }
            val isPrevPaid = prevPaid >= (student.admissionFee - 0.01)
            val remPrev = if (isPrevPaid) 0.0 else maxOf(0.0, student.admissionFee - prevPaid)
            statuses.add(
                MonthDueStatus(
                    academicYear = 0,
                    monthIndex = 0,
                    monthName = "Previous Due",
                    baseFee = remPrev,
                    lateFee = 0.0,
                    isDue = !isPrevPaid,
                    isPaid = isPrevPaid,
                    fullMonthlyFee = student.admissionFee,
                    paidAmount = prevPaid
                )
            )
        }
        for (year in startYear..currentYear) {
            val firstMonth = if (year == startYear) startMonth else 1
            for (month in firstMonth..12) {
                val key = "${month.toString().padStart(2, '0')}/$year"
                var totalPaid = rawMap[key] ?: 0.0

                // Carry over any excess payment on a single month so money is never lost
                if (effectiveMonthlyFee > 0.0 && totalPaid > effectiveMonthlyFee) {
                    extraCredit += (totalPaid - effectiveMonthlyFee)
                    totalPaid = effectiveMonthlyFee
                }

                // Apply any unallocated lump-sum credits oldest-month-first
                if (extraCredit > 0.0 && totalPaid < effectiveMonthlyFee) {
                    val needed = effectiveMonthlyFee - totalPaid
                    val applied = minOf(extraCredit, needed)
                    totalPaid += applied
                    extraCredit -= applied
                }

                val isPaid = effectiveMonthlyFee <= 0.0 || totalPaid >= (effectiveMonthlyFee - 0.01)
                val remainingBase = if (isPaid) 0.0 else maxOf(0.0, effectiveMonthlyFee - totalPaid)
                val isDue = (year < currentYear || month <= currentMonth) && !isPaid

                var lateFee = 0.0
                if (!isPaid && effectiveMonthlyFee > 0.0) {
                    val dueYear = if (month == 12) year + 1 else year
                    val dueMonth = if (month == 12) 1 else month + 1
                    val overdueDays = daysSinceDueDate(dueYear, dueMonth, 1, currentYear, currentMonth, currentDay)
                    if (overdueDays > 0) {
                        val rawFine = rules
                            .filter { overdueDays >= it.dayFrom && overdueDays <= it.dayTo }
                            .maxByOrNull { it.dayFrom }
                            ?.fineAmount ?: 0.0
                        val fineCovered = minOf(remainingFineCredit, rawFine)
                        remainingFineCredit = maxOf(0.0, remainingFineCredit - fineCovered)
                        lateFee = maxOf(0.0, rawFine - fineCovered)
                    }
                }

                statuses.add(
                    MonthDueStatus(
                        academicYear = year,
                        monthIndex = month,
                        monthName = MONTH_NAMES[month - 1],
                        baseFee = remainingBase,
                        lateFee = lateFee,
                        isDue = isDue,
                        isPaid = isPaid,
                        fullMonthlyFee = effectiveMonthlyFee,
                        paidAmount = totalPaid
                    )
                )
            }
        }
        return statuses
    }

    private fun daysSinceDueDate(dueY: Int, dueM: Int, dueD: Int, curY: Int, curM: Int, curD: Int): Int {
        val dueSerial = toEpochDays(dueY, dueM, dueD)
        val curSerial = toEpochDays(curY, curM, curD)
        return if (curSerial >= dueSerial) (curSerial - dueSerial + 1) else 0
    }

    private fun toEpochDays(year: Int, month: Int, day: Int): Int {
        val y = if (month <= 2) year - 1 else year
        val m = if (month <= 2) month + 9 else month - 3
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * m + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun formatPaidMonthsReadable(raw: String): String {
        if (raw.isBlank()) return "-"
        return raw.split(",").mapNotNull { token ->
            val clean = token.trim()
            if (clean.isBlank()) return@mapNotNull null
            val keyPart = if (clean.contains(":")) clean.substringBefore(":").trim() else clean
            val amtPart = if (clean.contains(":")) clean.substringAfter(":").trim() else null

            val label = if (keyPart.equals("PREV_DUE", ignoreCase = true)) {
                "Previous Due"
            } else if (keyPart.matches(Regex("\\d{1,2}/\\d{4}"))) {
                val p = keyPart.split("/")
                val m = p[0].toIntOrNull() ?: 1
                val y = p[1]
                "${MONTH_NAMES.getOrElse(m - 1) { keyPart }} $y"
            } else if (keyPart.matches(Regex("\\d{4}-\\d{1,2}"))) {
                val p = keyPart.split("-")
                val y = p[0]
                val m = p[1].toIntOrNull() ?: 1
                "${MONTH_NAMES.getOrElse(m - 1) { keyPart }} $y"
            } else {
                keyPart
            }
            if (amtPart != null) "$label (₹$amtPart)" else label
        }.joinToString(", ")
    }
}
