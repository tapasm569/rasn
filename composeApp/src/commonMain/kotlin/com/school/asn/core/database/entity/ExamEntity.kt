package com.school.asn.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exams")
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val schoolCode: String = "",
    val title: String = "",
    val gradeClass: String = "",
    val subject: String = "",
    val examDate: String = "03/10/2026",
    val maxMarks: Double = 100.0
)

@Entity(tableName = "exam_marks", primaryKeys = ["examId", "studentId"])
data class ExamMarksEntity(
    val examId: Long = 0L,
    val studentId: Long = 0L,
    val studentName: String = "",
    val marksObtained: Double = 0.0,
    val grade: String = "A"
)

@Entity(tableName = "exam_definitions")
data class ExamDefinitionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val schoolCode: String = "",
    val examName: String = "",
    val targetClass: String = "",
    val examDate: String = "",
    val academicYear: Int = 2026
)

@Entity(tableName = "exam_subjects")
data class ExamSubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long = 0L,
    val subjectName: String = "",
    val fullMarks: Int = 100,
    val hasWritten: Boolean = true,
    val maxWritten: Int = 70,
    val hasOral: Boolean = false,
    val maxOral: Int = 10,
    val hasPractical: Boolean = false,
    val maxPractical: Int = 20
)

@Entity(tableName = "exam_subject_components")
data class ExamSubjectComponentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examSubjectId: Long = 0L,
    val componentName: String = "",
    val maxMarks: Int = 10,
    val position: Int = 0
)

@Entity(tableName = "exam_results")
data class ExamResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val schoolCode: String = "",
    val studentId: Long = 0L,
    val examName: String = "",
    val academicYear: Int = 2026,
    val subjectName: String = "",
    val fullMarks: Int = 100,
    val writtenMarks: Int = 0,
    val oralMarks: Int = 0,
    val practicalMarks: Int = 0,
    val grade: String = "",
    val submittedByTeacher: String = "Admin",
    val approvalStatus: String = "APPROVED"
) {
    val obtainedMarks: Int
        get() = writtenMarks + oralMarks + practicalMarks
}

@Entity(tableName = "exam_result_components")
data class ExamResultComponentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examResultId: Long = 0L,
    val componentName: String = "",
    val maxMarks: Int = 0,
    val obtainedMarks: Int = 0,
    val position: Int = 0
)
