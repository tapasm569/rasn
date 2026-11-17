package com.school.asn.core.utils

import com.school.asn.core.database.entity.*

expect fun generateAndOpenFeeReceiptPdf(
    school: SchoolEntity?,
    student: StudentEntity,
    fee: FeeRecordEntity
)

expect fun printThermalFeeReceipt(
    school: SchoolEntity?,
    student: StudentEntity,
    fee: FeeRecordEntity
)

expect fun generateAndOpenMarksheetPdf(
    school: SchoolEntity?,
    student: StudentEntity,
    examName: String,
    results: List<ExamResultEntity>,
    componentsByResult: Map<Long, List<ExamResultComponentEntity>>
)

expect fun generateAndOpenClassMarksheetsPdf(
    school: SchoolEntity?,
    students: List<StudentEntity>,
    examName: String,
    resultsByStudent: Map<Long, List<ExamResultEntity>>,
    componentsByStudent: Map<Long, Map<Long, List<ExamResultComponentEntity>>>
)
