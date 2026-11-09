package com.school.asn.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "schools")
data class SchoolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val schoolCode: String,
    val schoolName: String,
    val password: String,
    val phone: String,
    val email: String = "",
    val address: String = "",
    val masterSubjects: String = "Bengali, English, Mathematics, Science, Geography, History, Computer, Drawing, General Knowledge, Physical Education",
    val photoBase64: String = ""
)
