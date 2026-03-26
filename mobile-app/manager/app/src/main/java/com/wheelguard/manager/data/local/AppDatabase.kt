package com.wheelguard.manager.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.wheelguard.manager.data.model.PatientProfile

@Database(
    entities = [PatientProfile::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun patientProfileDao(): PatientProfileDao
}
