package com.wheelguard.manager.ml

import android.content.Context
import android.util.Log
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.flex.FlexDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class FallDetector(private val context: Context) {
    private var interpreter: Interpreter? = null
    private var flexDelegate: FlexDelegate? = null
    
    private val MODEL_NAME = "chairaid_final_initial_data.tflite"

    init {
        initializeInterpreter()
    }

    private fun initializeInterpreter() {
        try {
            val options = Interpreter.Options()
            
            // Critical for Bidirectional LSTM layers
            flexDelegate = FlexDelegate()
            options.addDelegate(flexDelegate)
            
            // Load model from assets directory
            val modelBuffer = loadModelFile(MODEL_NAME)
            interpreter = Interpreter(modelBuffer, options)
            Log.d("FallDetector", "Model loaded successfully!")
        } catch (e: Exception) {
            Log.e("FallDetector", "Error initializing LiteRT model", e)
        }
    }

    private fun loadModelFile(modelName: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelName)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY, 
            fileDescriptor.startOffset, 
            fileDescriptor.declaredLength
        )
    }

    /**
     * Executes inference on the processed 1x120x8 float32 window.
     * @param flatInput FloatArray of size 960 (from SignalProcessor.processWindow())
     * @return Model probability (0.0 Normal -> 1.0 Fall)
     */
    fun performInference(flatInput: FloatArray): Float {
        val tflite = interpreter ?: throw IllegalStateException("Model is not initialized.")
        require(flatInput.size == 120 * 8) { "Input array must be exactly 960 elements (1x120x8)." }

        // Configure Input Buffer for float32 (4 bytes per float)
        val inputBuffer = ByteBuffer.allocateDirect(1 * 120 * 8 * 4)
        inputBuffer.order(ByteOrder.nativeOrder())
        for (value in flatInput) {
            inputBuffer.putFloat(value)
        }
        inputBuffer.rewind()

        // Configure Output Buffer: [1, 1] mapped float
        val outputBuffer = Array(1) { FloatArray(1) }

        // Run inference
        tflite.run(inputBuffer, outputBuffer)

        return outputBuffer[0][0]
    }

    fun close() {
        interpreter?.close()
        flexDelegate?.close()
        interpreter = null
        flexDelegate = null
    }
}
