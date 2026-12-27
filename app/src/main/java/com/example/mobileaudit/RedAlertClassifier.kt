package com.example.mobileaudit

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.vision.classifier.ImageClassifier

class RedAlertClassifier(private val context: Context) {
    private var classifier: ImageClassifier? = null
    var isModelLoaded: Boolean = false
        private set

    init {
        try {
            val options = ImageClassifier.ImageClassifierOptions.builder()
                .setMaxResults(3)
                .setScoreThreshold(0.6f)
                .build()
            classifier = ImageClassifier.createFromFileAndOptions(
                context,
                "red_alert_model.tflite",
                options
            )
            isModelLoaded = true
        } catch (e: Exception) {
            isModelLoaded = false
        }
    }

    fun classify(bitmap: Bitmap): String? {
        val activeClassifier = classifier ?: return null
        val scaled = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
        return try {
            val tensorImage = TensorImage.fromBitmap(scaled)
            val results = activeClassifier.classify(tensorImage)
            val top = results.firstOrNull()?.categories?.firstOrNull() ?: return null
            "${top.label} (${(top.score * 100).toInt()}%)"
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
        }
    }

    fun close() {
        classifier?.close()
        classifier = null
    }
}
