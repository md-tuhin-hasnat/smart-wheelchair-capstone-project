package com.wheelguard.manager.ml

import kotlin.math.sqrt

class SignalProcessor {
    private val windowSize = 120
    private val baseFeatureCount = 7
    private val finalFeatureCount = 8

    // Sliding window buffer
    private val buffer = ArrayDeque<FloatArray>(windowSize)

    // Normalization factors (Hardcoded Mean and StdDev)
    private val scalerMean = floatArrayOf(
        -1.4363541847239933f, -6.727534823337318f, -0.07647431292562623f, -0.009048935995488333f,
        0.053086878702179444f, 0.0714470303347943f, -411.3708716542968f, 10.367022321949403f
    )
    private val scalerStd = floatArrayOf(
        3.97542242236478f, 4.908954961222601f, 3.51191990214311f, 0.38807014254349886f,
        0.43268489326150794f, 0.5275606331293603f, 5146.692095502898f, 1.7124792208124329f
    )

    /**
     * Adds a new continuous sample.
     * @param sample Array of [ax, ay, az, gx, gy, gz, w]
     */
    fun addSample(sample: FloatArray) {
        require(sample.size == baseFeatureCount) { "Sample must have exactly $baseFeatureCount features." }
        if (buffer.size >= windowSize) {
            buffer.removeFirst()
        }
        buffer.addLast(sample.clone())
    }

    fun isReady(): Boolean = buffer.size == windowSize

    /**
     * Prepares the raw buffer for inference.
     * Returns a 2D array of shape [120][8] flattened into a 1D float array of size 960 (120 * 8)
     */
    fun processWindow(): FloatArray {
        check(isReady()) { "Buffer is not full yet. Requires $windowSize samples." }

        val processedWindow = FloatArray(windowSize * finalFeatureCount)
        val rawData = buffer.toList()

        // 1. Calculate relative weight shift (B=15)
        // Mean of first 15 samples of the weight sensor ('w')
        var weightSum = 0f
        for (i in 0 until 15) {
            weightSum += rawData[i][6] // Index 6 is 'w'
        }
        val weightMean15 = weightSum / 15f

        // 2 & 3 & 4: Calculate magnitude, apply shift, and standardize
        for (i in 0 until windowSize) {
            val sample = rawData[i]
            
            // Raw values
            val ax = sample[0]
            val ay = sample[1]
            val az = sample[2]
            val gx = sample[3]
            val gy = sample[4]
            val gz = sample[5]
            var w  = sample[6]
            
            // Feature 8: Magnitude
            val mag = sqrt((ax * ax) + (ay * ay) + (az * az))

            // Step 3: Relative Weight Shift
            w -= weightMean15

            // Step 4: Standardize into flat array [1, 120, 8]
            val offset = i * finalFeatureCount
            processedWindow[offset + 0] = (ax - scalerMean[0]) / scalerStd[0]
            processedWindow[offset + 1] = (ay - scalerMean[1]) / scalerStd[1]
            processedWindow[offset + 2] = (az - scalerMean[2]) / scalerStd[2]
            processedWindow[offset + 3] = (gx - scalerMean[3]) / scalerStd[3]
            processedWindow[offset + 4] = (gy - scalerMean[4]) / scalerStd[4]
            processedWindow[offset + 5] = (gz - scalerMean[5]) / scalerStd[5]
            processedWindow[offset + 6] = (w - scalerMean[6]) / scalerStd[6]
            processedWindow[offset + 7] = (mag - scalerMean[7]) / scalerStd[7]
        }

        return processedWindow
    }

    fun clear() {
        buffer.clear()
    }
}
