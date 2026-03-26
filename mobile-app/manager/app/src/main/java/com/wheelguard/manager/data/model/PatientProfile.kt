package com.wheelguard.manager.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "patient_profile")
data class PatientProfile(
    @PrimaryKey
    val id: Int = 1, // Single profile app
    val fullName: String = "",
    val age: Int = 0,
    val bloodGroup: String = "",
    val address: String = "",
    val medicalConditions: String = "",
    val allergies: String = "",
    val currentMedications: String = "",
    val emergencyContactName: String = "",
    val emergencyRelationship: String = "",
    val emergencyPhone: String = "",
    val secondaryEmergencyPhone: String = ""
)
