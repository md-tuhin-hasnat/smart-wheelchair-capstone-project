package com.wheelguard.manager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wheelguard.manager.data.model.PatientProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface PatientProfileDao {
    @Query("SELECT * FROM patient_profile WHERE id = 1")
    fun getProfile(): Flow<PatientProfile?>

    @Query("SELECT * FROM patient_profile WHERE id = 1")
    suspend fun getProfileSync(): PatientProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(profile: PatientProfile)
}
