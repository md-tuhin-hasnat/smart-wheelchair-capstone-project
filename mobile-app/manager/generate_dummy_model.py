import tensorflow as tf
import numpy as np
import os

# Define a simple Keras model that matches the expected input shape [1, 150, 6]
# Output shape [1, 1] probability
model = tf.keras.Sequential([
    tf.keras.layers.InputLayer(input_shape=(150, 6)),
    tf.keras.layers.Flatten(),
    tf.keras.layers.Dense(16, activation='relu'),
    tf.keras.layers.Dense(1, activation='sigmoid')
])

# Convert to TFLite
converter = tf.lite.TFLiteConverter.from_keras_model(model)
tflite_model = converter.convert()

# Create assets dir
os.makedirs("app/src/main/assets", exist_ok=True)

# Save the model
with open('app/src/main/assets/fall_detection.tflite', 'wb') as f:
    f.write(tflite_model)

print("Dummy model generated successfully.")
