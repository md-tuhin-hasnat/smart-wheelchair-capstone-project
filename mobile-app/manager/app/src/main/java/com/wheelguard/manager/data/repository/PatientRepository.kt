package com.wheelguard.manager.data.repository

import com.wheelguard.manager.data.local.PatientProfileDao
import com.wheelguard.manager.data.model.PatientProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PatientRepository @Inject constructor(
    private val patientProfileDao: PatientProfileDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    /** Observable profile stream - Room handles background threading for Flow */
    val profileStream: Flow<PatientProfile?> = patientProfileDao.getProfile()

    /** Main-safe suspend function per android-coroutines skill */
    suspend fun getProfile(): PatientProfile? = withContext(ioDispatcher) {
        patientProfileDao.getProfileSync()
    }

    /** Main-safe suspend function */
    suspend fun saveProfile(profile: PatientProfile) = withContext(ioDispatcher) {
        patientProfileDao.insertOrUpdate(profile)
    }
}
