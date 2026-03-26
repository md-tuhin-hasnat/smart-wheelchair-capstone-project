package com.wheelguard.manager.alert

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat

object EmergencyActions {
    private const val TAG = "EmergencyActions"

    /**
     * Build Google Maps URL from GPS coordinates.
     */
    fun getLocationUrl(latitude: Double, longitude: Double): String {
        return "https://maps.google.com/?q=$latitude,$longitude"
    }

    /**
     * Build the emergency SMS message with patient info and location.
     */
    fun buildEmergencyMessage(
        patientName: String,
        medicalConditions: String,
        address: String,
        alertType: String,
        locationUrl: String
    ): String {
        return buildString {
            append("🚨 EMERGENCY ALERT!\n\n")
            append("$alertType for patient: $patientName\n")
            if (medicalConditions.isNotBlank()) {
                append("Medical Conditions: $medicalConditions\n")
            }
            if (address.isNotBlank()) {
                append("Address: $address\n")
            }
            append("\n📍 Location: $locationUrl\n\n")
            append("Please help immediately! - Sent by WheelGuard App")
        }
    }

    /**
     * Send SMS using native Android SmsManager (no API).
     */
    fun sendEmergencySms(context: Context, phoneNumber: String, message: String): Boolean {
        if (phoneNumber.isBlank()) {
            Log.e(TAG, "Phone number is blank")
            return false
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "SEND_SMS permission not granted")
            return false
        }

        return try {
            val smsManager = SmsManager.getDefault()
            // Split message if longer than 160 chars
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(
                phoneNumber, null, parts, null, null
            )
            Log.d(TAG, "Emergency SMS sent to $phoneNumber")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send SMS: ${e.message}")
            false
        }
    }

    /**
     * Make emergency call using native Android ACTION_CALL (no API).
     */
    fun makeEmergencyCall(context: Context, phoneNumber: String): Boolean {
        if (phoneNumber.isBlank()) {
            Log.e(TAG, "Phone number is blank")
            return false
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "CALL_PHONE permission not granted")
            return false
        }

        return try {
            val intent = Intent(Intent.ACTION_CALL).apply {
                data = Uri.parse("tel:$phoneNumber")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            Log.d(TAG, "Emergency call initiated to $phoneNumber")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to make call: ${e.message}")
            false
        }
    }
}
