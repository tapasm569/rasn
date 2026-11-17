package com.school.asn.core.database.dao

import androidx.room.*
import com.school.asn.core.database.entity.FeeRecordEntity
import com.school.asn.core.database.entity.LateFeeRuleEntity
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

    // Late Fee Penalty Slabs
    @Query("SELECT * FROM late_fee_rules WHERE schoolCode = :schoolCode ORDER BY dayFrom ASC")
    fun getLateFeeRulesBySchool(schoolCode: String): Flow<List<LateFeeRuleEntity>>

    @Query("SELECT * FROM late_fee_rules WHERE schoolCode = :schoolCode ORDER BY dayFrom ASC")
    suspend fun getLateFeeRulesList(schoolCode: String): List<LateFeeRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLateFeeRule(rule: LateFeeRuleEntity): Long

    @Query("DELETE FROM late_fee_rules WHERE schoolCode = :schoolCode")
    suspend fun deleteAllLateFeeRules(schoolCode: String)

    @Transaction
    suspend fun replaceAllLateFeeRules(schoolCode: String, rules: List<LateFeeRuleEntity>) {
        deleteAllLateFeeRules(schoolCode)
        rules.forEach { insertLateFeeRule(it.copy(schoolCode = schoolCode)) }
    }
}
