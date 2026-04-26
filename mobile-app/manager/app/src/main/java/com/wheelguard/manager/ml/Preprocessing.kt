package com.wheelguard.manager.ml

import kotlin.math.sqrt

/**
 * Preprocessing utilities for the TFLite Fall Detection model.
 * Replicates the Python pipeline including SMA calculation, Savitzky-Golay filtering,
 * and MinMax Normalization.
 */
object Preprocessing {

    /**
     * Normalization parameters from the AGENT.md guide.
     */
    private const val SMA_MIN = -1.1235767668264844
    private const val SMA_MAX = 1.1235767668264844
    
    // For other features, min/max are [-1.0, 1.0] which makes the formula a no-op
    // unless the input range is different. We implement it anyway for correctness.
    private const val DEFAULT_MIN = -1.0
    private const val DEFAULT_MAX = 1.0

    /**
     * Calculates Signal Magnitude Area (SMA) or Magnitude for a single timestep.
     * Formula: sqrt(ax^2 + ay^2 + az^2)
     */
    fun calculateMagnitude(ax: Float, ay: Float, az: Float): Float {
        return sqrt(ax * ax + ay * ay + az * az)
    }

    /**
     * Applies Savitzky-Golay filter to a 1D array.
     * Uses window_length=5, polyorder=2 coefficients.
     */
    fun savitzkyGolay(data: FloatArray): FloatArray {
        if (data.size < 5) return data.copyOf()
        
        val n = data.size
        val result = FloatArray(n)
        
        // Coefficients for window_length=5, polyorder=2
        // Central point coefficients: [-3, 12, 17, 12, -3] / 35
        val coeffs = floatArrayOf(-3f, 12f, 17f, 12f, -3f)
        val div = 35f
        
        // Edge coefficients for window_length=5, polyorder=2
        val edge0 = floatArrayOf(31f, 9f, -3f, -5f, 3f)
        val edge1 = floatArrayOf(9f, 13f, 12f, 6f, -5f)
        
        // Apply to central points
        for (i in 2 until n - 2) {
            var sum = 0f
            for (j in -2..2) {
                sum += data[i + j] * coeffs[j + 2]
            }
            result[i] = sum / div
        }
        
        // Handle edges using specific coefficients
        // Index 0
        var sum0 = 0f
        for (j in 0..4) sum0 += data[j] * edge0[j]
        result[0] = sum0 / div
        
        // Index 1
        var sum1 = 0f
        for (j in 0..4) sum1 += data[j] * edge1[j]
        result[1] = sum1 / div
        
        // Index n-2 (reverse edge1)
        var sumNm2 = 0f
        for (j in 0..4) sumNm2 += data[n - 1 - j] * edge1[j]
        result[n - 2] = sumNm2 / div
        
        // Index n-1 (reverse edge0)
        var sumNm1 = 0f
        for (j in 0..4) sumNm1 += data[n - 1 - j] * edge0[j]
        result[n - 1] = sumNm1 / div
        
        return result
    }

    /**
     * Scales a value using the MinMax formula: 2 * ((val - min) / (max - min)) - 1
     */
    fun normalize(value: Float, min: Double, max: Double): Float {
        return (2f * ((value - min) / (max - min)) - 1f).toFloat()
    }

    /**
     * Replicates the full normalization pipeline for the 8 features.
     * Features: [ax, ay, az, gx, gy, gz, weight, mag]
     */
    fun normalizeFeatures(features: FloatArray): FloatArray {
        val result = FloatArray(features.size)
        // Indices: 0:ax, 1:ay, 2:az, 3:gx, 4:gy, 5:gz, 6:weight, 7:mag
        for (i in 0..6) {
            result[i] = normalize(features[i], DEFAULT_MIN, DEFAULT_MAX)
        }
        // Mag (SMA) uses special min/max
        if (features.size > 7) {
            result[7] = normalize(features[7], SMA_MIN, SMA_MAX)
        }
        return result
    }
}
