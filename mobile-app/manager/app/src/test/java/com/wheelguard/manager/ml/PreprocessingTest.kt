package com.wheelguard.manager.ml

import org.junit.Assert.assertEquals
import org.junit.Test

class PreprocessingTest {

    @Test
    fun testMagnitudeCalculation() {
        val mag = Preprocessing.calculateMagnitude(3f, 4f, 0f)
        assertEquals(5f, mag, 0.001f)
    }

    @Test
    fun testNormalizationSMA() {
        // SMA_MIN = -1.1235767668264844
        // SMA_MAX = 1.1235767668264844
        // Formula: 2 * ((val - min) / (max - min)) - 1
        
        // Test mid point
        val mid = Preprocessing.normalize(0f, -1.1235767668264844, 1.1235767668264844)
        assertEquals(0f, mid, 0.001f)
        
        // Test max point
        val max = Preprocessing.normalize(1.1235767668264844f, -1.1235767668264844, 1.1235767668264844)
        assertEquals(1f, max, 0.001f)
        
        // Test min point
        val min = Preprocessing.normalize(-1.1235767668264844f, -1.1235767668264844, 1.1235767668264844)
        assertEquals(-1f, min, 0.001f)
    }

    @Test
    fun testSavitzkyGolay() {
        // Simple smoothing test
        val data = floatArrayOf(1f, 1f, 5f, 1f, 1f)
        val smoothed = Preprocessing.savitzkyGolay(data)
        
        // Central point calculation for [1, 1, 5, 1, 1]:
        // (-3*1 + 12*1 + 17*5 + 12*1 - 3*1) / 35 = (-3 + 12 + 85 + 12 - 3) / 35 = 103 / 35 ≈ 2.94
        assertEquals(2.9428f, smoothed[2], 0.001f)
    }
}
