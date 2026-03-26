package com.wheelguard.manager.data.model

sealed class AlertType {
    data class FallDetected(
        val confidence: Float = 0f
    ) : AlertType()

    data class HealthAbnormality(
        val type: String, // "LOW_HEART_RATE", "HIGH_HEART_RATE", "LOW_SPO2"
        val value: Int,
        val threshold: Int
    ) : AlertType()

    data class PanicAlert(
        val reason: String = "MANUAL_PANIC_BUTTON"
    ) : AlertType()
}
