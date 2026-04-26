package com.wheelguard.manager.ml

import android.content.Context
import android.util.Log
import com.wheelguard.manager.data.model.SensorData
import dagger.hilt.android.qualifiers.ApplicationContext
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.flex.FlexDelegate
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
        // Updated to the Butterworth-specific model provided by the user
        private const val MODEL_FILENAME = "proposed_butterworth.tflite"
        private const val WINDOW_SIZE = 120 // Target window size from AGENT.md
        private const val NUM_FEATURES = 8  // [ax, ay, az, gx, gy, gz, weight, mag]
        private const val FALL_THRESHOLD = 0.5f
    }

    private var interpreter: Interpreter? = null
    var initializationError: String? = null
    
    // Buffer to store the last 120 sensor data points
    private val sensorWindow = mutableListOf<SensorData>()

    /**
     * Initializes the TFLite interpreter with the trained model.
     */
    fun initialize() {
        if (interpreter != null) return // Already initialized

        try {
            val model = loadModelFile()
            val options = Interpreter.Options().apply {
                setNumThreads(2)
                try {
                    addDelegate(FlexDelegate())
                    Log.d(TAG, "FlexDelegate added successfully")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to add FlexDelegate: ${e.message}")
                }
            }
            interpreter = Interpreter(model, options)
            Log.d(TAG, "TFLite model loaded successfully: $MODEL_FILENAME")
            initializationError = null
            
            // Verify input/output shapes
            val inputShape = interpreter?.getInputTensor(0)?.shape()
            Log.d(TAG, "Model Input Shape: ${inputShape?.contentToString()}")
        } catch (e: Exception) {
            initializationError = e.message ?: e.toString()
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
     * Efficiently processes a 3-second block of sensor data.
     * Use this when data arrives in periodic bursts from the ESP32.
     */
    fun addBlockAndPredict(block: List<SensorData>): Boolean {
        if (block.isEmpty()) return false
        
        // Update rolling window with the new block
        sensorWindow.addAll(block)
        while (sensorWindow.size > WINDOW_SIZE) {
            sensorWindow.removeAt(0)
        }

        // Only perform inference if we have enough data (at least 1 full window)
        return if (sensorWindow.size == WINDOW_SIZE) {
            runInference()
        } else {
            false
        }
    }

    /**
     * Directly calculates the fall probability for a given block without modifying internal sliding window state.
     * Useful for Dev Logs and stateless predictions.
     */
    fun getFallProbabilityForBlock(block: List<SensorData>): Float {
        if (block.size < WINDOW_SIZE) return -100f
        return runWindowInference(block.takeLast(WINDOW_SIZE))
    }

    /**
     * Add sensor data to the sliding window and predict when window is full.
     * Replicates the Python preprocessing pipeline.
     */
    fun addDataAndPredict(sensorData: SensorData): Boolean {
        sensorWindow.add(sensorData)

        // Keep only the last WINDOW_SIZE samples
        if (sensorWindow.size > WINDOW_SIZE) {
            sensorWindow.removeAt(0)
        }

        // Only perform inference when we have a full window
        if (sensorWindow.size == WINDOW_SIZE) {
            return runInference()
        }

        return false
    }

    /**
     * Full Preprocessing and Inference Pipeline
     */
    private fun runInference(): Boolean {
        val probability = runWindowInference(sensorWindow.toList())
        return probability > FALL_THRESHOLD
    }

    /**
     * Core feature-extraction and tensor-inference logic
     */
    private fun runWindowInference(window: List<SensorData>): Float {
        val interp = interpreter ?: return -200f
        if (window.size != WINDOW_SIZE) return -300f

        return try {
            // 1. Weight Shifting (Baseline Neutral Weight)
            var baselineSum = 0f
            for (i in 0 until 10) {
                baselineSum += window[i].weight
            }
            val weightBaseline = baselineSum / 10f

            // 2. Feature Extraction (7 Features: ax, ay, az, gx, gy, gz, shifted_weight)
            val extractedData = Array(WINDOW_SIZE) { i ->
                val s = window[i]
                floatArrayOf(
                    s.accX, s.accY, s.accZ,
                    s.gyroX, s.gyroY, s.gyroZ,
                    s.weight - weightBaseline
                )
            }

            // 3. Savitzky-Golay Filtering (Column-wise on 7 features)
            val smoothedData = Array(7) { col ->
                val columnValues = FloatArray(WINDOW_SIZE) { row -> extractedData[row][col] }
                Preprocessing.savitzkyGolay(columnValues)
            }

            // 4. Normalization and Tensor Preparation [1, 120, 8]
            // AGENT.md states to use MinMaxScaler[-1.0, 1.0] for all 7 raw features
            val min = -1.0
            val max = 1.0

            val inputTensor = Array(1) { Array(WINDOW_SIZE) { row ->
                val features = FloatArray(8)
                // Normalize first 7 features
                for (col in 0 until 7) {
                    val rawVal = smoothedData[col][row]
                    features[col] = (2f * ((rawVal - min) / (max - min)) - 1f).toFloat()
                }
                
                // 5. Acceleration Magnitude (SMA)
                // AFTER scaling, compute SMA from normalized ax, ay, az. Do NOT scale SMA itself.
                features[7] = Preprocessing.calculateMagnitude(features[0], features[1], features[2])
                features
            } }

            // 6. Run Model
            val output = Array(1) { FloatArray(1) }
            interp.run(inputTensor, output)

            val probability = output[0][0]
            Log.d(TAG, "Fall Probability: $probability")

            probability // Return the raw float probability
        } catch (e: Exception) {
            Log.e(TAG, "Inference error: ${e.message}")
            -400f // Error code for exception inside try block
        }
    }

    /**
     * Cleanup resources
     */
    fun release() {
        interpreter?.close()
        interpreter = null
        sensorWindow.clear()
        Log.d(TAG, "Model released")
    }
}
