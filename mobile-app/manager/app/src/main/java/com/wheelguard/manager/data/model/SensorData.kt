package com.wheelguard.manager.data.model

data class SensorData(
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val accX: Float = 0f,
    val accY: Float = 0f,
    val accZ: Float = 0f,
    val weight: Float = 0f,
    val spo2: Int = 0,
    val heartRate: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        /**
         * Parse sensor data from ESP32 CSV format:
         * "gyroX,gyroY,gyroZ,accX,accY,accZ,weight,spo2,heartRate"
         */
        fun fromCsv(csv: String): SensorData? {
            return try {
                val parts = csv.trim().split(",")
                if (parts.size >= 9) {
                    SensorData(
                        gyroX = parts[0].trim().toFloat(),
                        gyroY = parts[1].trim().toFloat(),
                        gyroZ = parts[2].trim().toFloat(),
                        accX = parts[3].trim().toFloat(),
                        accY = parts[4].trim().toFloat(),
                        accZ = parts[5].trim().toFloat(),
                        weight = parts[6].trim().toFloat(),
                        spo2 = parts[7].trim().toInt(),
                        heartRate = parts[8].trim().toInt()
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
    }

    fun toFloatArray(): FloatArray = floatArrayOf(
        accX, accY, accZ, gyroX, gyroY, gyroZ
    )
}
