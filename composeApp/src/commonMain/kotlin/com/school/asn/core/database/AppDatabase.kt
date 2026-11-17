package com.school.asn.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.school.asn.core.database.dao.*
import com.school.asn.core.database.entity.*

@Database(
    entities = [
        SessionEntity::class,
        SchoolEntity::class,
        StudentEntity::class,
        AttendanceEntity::class,
        FeeRecordEntity::class,
        LateFeeRuleEntity::class,
        ExpenseEntity::class,
        StaffEntity::class,
        BatchEntity::class,
        ExamEntity::class,
        ExamMarksEntity::class,
        ExamDefinitionEntity::class,
        ExamSubjectEntity::class,
        ExamSubjectComponentEntity::class,
        ExamResultEntity::class,
        ExamResultComponentEntity::class,
        HomeworkEntity::class,
        ClassworkEntity::class,
        EnquiryEntity::class,
        StaffLogEntity::class,
        AnnouncementEntity::class,
        LeaveRequestEntity::class,
        TimetableEntity::class,
        OnlineClassEntity::class,
        QuestionBankEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun schoolDao(): SchoolDao
    abstract fun studentDao(): StudentDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun feeDao(): FeeDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun staffDao(): StaffDao
    abstract fun batchDao(): BatchDao
    abstract fun examDao(): ExamDao
    abstract fun homeworkDao(): HomeworkDao
    abstract fun classworkDao(): ClassworkDao
    abstract fun enquiryDao(): EnquiryDao
    abstract fun staffLogDao(): StaffLogDao
    abstract fun announcementDao(): AnnouncementDao
    abstract fun leaveDao(): LeaveDao
    abstract fun timetableDao(): TimetableDao
    abstract fun onlineClassDao(): OnlineClassDao
    abstract fun questionBankDao(): QuestionBankDao
    abstract fun sessionDao(): SessionDao
}
