package com.school.asn.core.database.dao

import androidx.room.*
import com.school.asn.core.database.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {
    @Query("SELECT * FROM exams WHERE schoolCode = :schoolCode ORDER BY id DESC")
    fun getExamsBySchool(schoolCode: String): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exams WHERE schoolCode = :schoolCode ORDER BY id DESC")
    suspend fun getExamsList(schoolCode: String): List<ExamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExam(exam: ExamEntity): Long

    @Delete
    suspend fun deleteExam(exam: ExamEntity)

    @Query("SELECT * FROM exam_marks WHERE examId = :examId")
    fun getMarksByExam(examId: Long): Flow<List<ExamMarksEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarks(marks: List<ExamMarksEntity>)

    @Query("SELECT * FROM exam_definitions WHERE schoolCode = :schoolCode ORDER BY id DESC")
    fun getExamDefinitionsBySchool(schoolCode: String): Flow<List<ExamDefinitionEntity>>

    @Query("SELECT * FROM exam_definitions WHERE schoolCode = :schoolCode ORDER BY id DESC")
    suspend fun getExamDefinitionsList(schoolCode: String): List<ExamDefinitionEntity>

    @Query("SELECT * FROM exam_definitions WHERE id = :id LIMIT 1")
    suspend fun getExamDefinitionById(id: Long): ExamDefinitionEntity?

    @Query("SELECT * FROM exam_definitions WHERE schoolCode = :schoolCode AND examName = :examName AND targetClass = :targetClass AND academicYear = :academicYear LIMIT 1")
    suspend fun findExistingExamDefinition(
        schoolCode: String,
        examName: String,
        targetClass: String,
        academicYear: Int
    ): ExamDefinitionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExamDefinition(exam: ExamDefinitionEntity): Long

    @Update
    suspend fun updateExamDefinition(exam: ExamDefinitionEntity)

    @Delete
    suspend fun deleteExamDefinition(exam: ExamDefinitionEntity)

    @Query("SELECT * FROM exam_subjects WHERE examId = :examId ORDER BY id ASC")
    suspend fun getSubjectsForExam(examId: Long): List<ExamSubjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExamSubjects(subjects: List<ExamSubjectEntity>): List<Long>

    @Query("DELETE FROM exam_subjects WHERE examId = :examId")
    suspend fun deleteExamSubjects(examId: Long)

    @Query("SELECT * FROM exam_subject_components WHERE examSubjectId = :subjectId ORDER BY position ASC")
    suspend fun getExamSubjectComponents(subjectId: Long): List<ExamSubjectComponentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExamSubjectComponents(components: List<ExamSubjectComponentEntity>)

    @Query("DELETE FROM exam_subject_components WHERE examSubjectId IN (SELECT id FROM exam_subjects WHERE examId = :examId)")
    suspend fun deleteComponentsForExam(examId: Long)

    @Query("SELECT * FROM exam_results WHERE schoolCode = :schoolCode ORDER BY id DESC")
    suspend fun getAllExamResultsList(schoolCode: String): List<ExamResultEntity>

    @Query("SELECT * FROM exam_results WHERE id = :id LIMIT 1")
    suspend fun getExamResultById(id: Long): ExamResultEntity?

    @Query("SELECT COUNT(*) FROM exam_results WHERE schoolCode = :schoolCode AND examName = :examName AND academicYear = :academicYear")
    suspend fun countExamResults(schoolCode: String, examName: String, academicYear: Int): Int

    @Query("SELECT * FROM exam_results WHERE schoolCode = :schoolCode AND studentId = :studentId AND examName = :examName AND academicYear = :academicYear AND subjectName = :subjectName ORDER BY id DESC LIMIT 1")
    suspend fun getExistingExamResult(
        schoolCode: String,
        studentId: Long,
        examName: String,
        academicYear: Int,
        subjectName: String
    ): ExamResultEntity?

    @Query(
        "SELECT * FROM exam_results " +
        "WHERE schoolCode = :schoolCode " +
        "AND studentId = :studentId " +
        "AND examName = :examName " +
        "AND academicYear = :academicYear " +
        "AND id = (" +
            "SELECT MAX(x.id) FROM exam_results x " +
            "WHERE x.schoolCode = exam_results.schoolCode " +
            "AND x.studentId = exam_results.studentId " +
            "AND x.examName = exam_results.examName " +
            "AND x.academicYear = exam_results.academicYear " +
            "AND x.subjectName = exam_results.subjectName" +
        ") " +
        "ORDER BY id ASC"
    )
    suspend fun getStudentExamResultsForYear(
        schoolCode: String,
        studentId: Long,
        examName: String,
        academicYear: Int
    ): List<ExamResultEntity>

    @Query(
        "SELECT * FROM exam_results " +
        "WHERE schoolCode = :schoolCode " +
        "AND studentId = :studentId " +
        "AND approvalStatus = 'APPROVED' " +
        "AND id = (" +
            "SELECT MAX(x.id) FROM exam_results x " +
            "WHERE x.schoolCode = exam_results.schoolCode " +
            "AND x.studentId = exam_results.studentId " +
            "AND x.examName = exam_results.examName " +
            "AND x.academicYear = exam_results.academicYear " +
            "AND x.subjectName = exam_results.subjectName" +
        ") " +
        "ORDER BY academicYear DESC, examName ASC, id ASC"
    )
    fun getStudentApprovedResultsFlow(schoolCode: String, studentId: Long): Flow<List<ExamResultEntity>>

    @Query(
        "SELECT * FROM exam_results e " +
        "WHERE e.schoolCode = :schoolCode " +
        "AND e.approvalStatus = 'PENDING' " +
        "AND e.id = (" +
            "SELECT MAX(x.id) FROM exam_results x " +
            "WHERE x.schoolCode = e.schoolCode " +
            "AND x.studentId = e.studentId " +
            "AND x.examName = e.examName " +
            "AND x.academicYear = e.academicYear " +
            "AND x.subjectName = e.subjectName" +
        ") " +
        "ORDER BY e.id DESC"
    )
    fun getPendingMarksheetsFlow(schoolCode: String): Flow<List<ExamResultEntity>>

    @Query("UPDATE exam_results SET approvalStatus = :status WHERE id = :id")
    suspend fun updateMarksheetStatus(id: Long, status: String)

    @Query("DELETE FROM exam_results WHERE id = :id")
    suspend fun deleteExamResultById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExamResult(result: ExamResultEntity): Long

    @Update
    suspend fun updateExamResult(result: ExamResultEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExamResultComponents(components: List<ExamResultComponentEntity>)

    @Query("SELECT * FROM exam_result_components WHERE examResultId = :resultId ORDER BY position ASC")
    suspend fun getExamResultComponents(resultId: Long): List<ExamResultComponentEntity>

    @Query("DELETE FROM exam_result_components WHERE examResultId = :resultId")
    suspend fun deleteExamResultComponents(resultId: Long)
}
