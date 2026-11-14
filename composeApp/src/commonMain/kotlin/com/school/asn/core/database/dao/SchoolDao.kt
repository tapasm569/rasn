package com.school.asn.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.school.asn.core.database.entity.SchoolEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SchoolDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRaw(school: SchoolEntity): Long

    @Delete
    suspend fun deleteSchool(school: SchoolEntity)

    @Query("DELETE FROM schools WHERE schoolCode = :schoolCode")
    suspend fun deleteBySchoolCode(schoolCode: String)

    @Transaction
    suspend fun registerSchool(school: SchoolEntity) {
        val existing = getSchoolByCode(school.schoolCode)
        val merged = if (existing != null) {
            school.copy(
                id = existing.id,
                schoolName = school.schoolName.ifBlank { existing.schoolName },
                password = school.password.ifBlank { existing.password },
                phone = school.phone.ifBlank { existing.phone },
                email = school.email.ifBlank { existing.email },
                address = school.address.ifBlank { existing.address },
                masterSubjects = school.masterSubjects.ifBlank { existing.masterSubjects },
                photoBase64 = school.photoBase64.ifBlank { existing.photoBase64 }
            )
        } else {
            school
        }
        deleteBySchoolCode(school.schoolCode)
        insertRaw(merged)
    }

    @Transaction
    suspend fun insertSchool(school: SchoolEntity) {
        registerSchool(school)
    }

    @Query("SELECT * FROM schools WHERE schoolCode = :schoolCode AND password = :password ORDER BY id DESC LIMIT 1")
    suspend fun loginSchool(schoolCode: String, password: String): SchoolEntity?

    @Query("SELECT * FROM schools WHERE schoolCode = :schoolCode ORDER BY id DESC LIMIT 1")
    suspend fun getSchoolByCode(schoolCode: String): SchoolEntity?

    @Query("SELECT * FROM schools")
    fun getAllSchools(): Flow<List<SchoolEntity>>

    @Query("UPDATE batches SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateBatchesCode(oldCode: String, newCode: String)

    @Query("UPDATE students SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateStudentsCode(oldCode: String, newCode: String)

    @Query("UPDATE staff SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateStaffCode(oldCode: String, newCode: String)

    @Query("UPDATE fee_records SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateFeesCode(oldCode: String, newCode: String)

    @Query("UPDATE expenses SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateExpensesCode(oldCode: String, newCode: String)

    @Query("UPDATE attendance SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateAttendanceCode(oldCode: String, newCode: String)

    @Query("UPDATE exams SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateExamsCode(oldCode: String, newCode: String)

    @Query("UPDATE homework SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateHomeworkCode(oldCode: String, newCode: String)

    @Query("UPDATE classwork SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateClassworkCode(oldCode: String, newCode: String)

    @Query("UPDATE enquiries SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateEnquiriesCode(oldCode: String, newCode: String)

    @Query("UPDATE staff_logs SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateStaffLogsCode(oldCode: String, newCode: String)

    @Query("UPDATE announcements SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateAnnouncementsCode(oldCode: String, newCode: String)

    @Query("UPDATE leave_requests SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateLeavesCode(oldCode: String, newCode: String)

    @Query("UPDATE timetables SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateTimetablesCode(oldCode: String, newCode: String)

    @Query("UPDATE online_classes SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateOnlineClassesCode(oldCode: String, newCode: String)

    @Query("UPDATE question_bank SET schoolCode = :newCode WHERE schoolCode = :oldCode")
    suspend fun migrateQuestionsCode(oldCode: String, newCode: String)

    @Transaction
    suspend fun migrateAllSchoolData(oldCode: String, newCode: String) {
        migrateBatchesCode(oldCode, newCode)
        migrateStudentsCode(oldCode, newCode)
        migrateStaffCode(oldCode, newCode)
        migrateFeesCode(oldCode, newCode)
        migrateExpensesCode(oldCode, newCode)
        migrateAttendanceCode(oldCode, newCode)
        migrateExamsCode(oldCode, newCode)
        migrateHomeworkCode(oldCode, newCode)
        migrateClassworkCode(oldCode, newCode)
        migrateEnquiriesCode(oldCode, newCode)
        migrateStaffLogsCode(oldCode, newCode)
        migrateAnnouncementsCode(oldCode, newCode)
        migrateLeavesCode(oldCode, newCode)
        migrateTimetablesCode(oldCode, newCode)
        migrateOnlineClassesCode(oldCode, newCode)
        migrateQuestionsCode(oldCode, newCode)
    }
}
