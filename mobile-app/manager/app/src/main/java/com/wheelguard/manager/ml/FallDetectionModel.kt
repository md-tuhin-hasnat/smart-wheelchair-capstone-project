package com.wheelguard.manager.ml

import android.content.Context
import android.util.Log
import com.wheelguard.manager.data.model.SensorData
import dagger.hilt.android.qualifiers.ApplicationContext
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FallDetectionModel @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "FallDetectionModel"
        private const val MODEL_FILENAME = "fall_detection.tflite"
        private const val WINDOW_SIZE = 150 // Number of samples in a window
        private const val NUM_FEATURES = 6  // accX, accY, accZ, gyroX, gyroY, gyroZ
    }

    private var interpreter: Interpreter? = null
    private val dataWindow = mutableListOf<FloatArray>()

    fun initialize() {
        try {
            val model = loadModelFile()
            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            interpreter = Interpreter(model, options)
            Log.d(TAG, "TFLite model loaded successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load TFLite model: ${e.message}")
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(MODEL_FILENAME)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    /**
     * Add sensor data to the sliding window and predict when window is full.
     * Returns true if fall detected (model output = 1).
     */
    fun addDataAndPredict(sensorData: SensorData): Boolean {
        dataWindow.add(sensorData.toFloatArray())

        // Keep only the last WINDOW_SIZE samples
        if (dataWindow.size > WINDOW_SIZE) {
            dataWindow.removeAt(0)
        }

        // Only predict when we have a full window
        if (dataWindow.size == WINDOW_SIZE) {
            return predict()
        }

        return false
    }

    private fun predict(): Boolean {
        val interp = interpreter ?: return false

        return try {
            // Input shape: [1, WINDOW_SIZE, NUM_FEATURES]
            val input = Array(1) { Array(WINDOW_SIZE) { i -> dataWindow[i] } }

            // Output shape: [1, 1] (probability of fall)
            val output = Array(1) { FloatArray(1) }

            interp.run(input, output)

            val fallProbability = output[0][0]
            Log.d(TAG, "Fall probability: $fallProbability")

            // Threshold: > 0.5 means fall detected
            fallProbability > 0.5f
        } catch (e: Exception) {
            Log.e(TAG, "Prediction error: ${e.message}")
            false
        }
    }

    fun release() {
        interpreter?.close()
        interpreter = null
        dataWindow.clear()
    }
}
