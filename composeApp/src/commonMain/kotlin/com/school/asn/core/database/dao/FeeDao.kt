package com.school.asn.core.database.dao

import androidx.room.*
import com.school.asn.core.database.entity.FeeRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FeeDao {
    @Query("SELECT * FROM fee_records WHERE schoolCode = :schoolCode ORDER BY id DESC")
    fun getFeeRecordsBySchool(schoolCode: String): Flow<List<FeeRecordEntity>>

    @Query("SELECT * FROM fee_records WHERE studentId = :studentId ORDER BY id DESC")
    fun getFeeRecordsByStudent(studentId: Long): Flow<List<FeeRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeeRecord(feeRecord: FeeRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFee(feeRecord: FeeRecordEntity): Long

    @Delete
    suspend fun deleteFeeRecord(feeRecord: FeeRecordEntity)
}
