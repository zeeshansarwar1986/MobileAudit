package com.example.mobileaudit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.vision.classifier.ImageClassifier
import java.util.Locale

class RedAlertClassifier(private val context: Context) {
    private var classifier: ImageClassifier? = null
    var isModelLoaded: Boolean = false
        private set

    private val weaponKeywords = listOf(
        "rifle", "assault rifle", "revolver", "pistol", "holster", "gun",
        "missile", "projectile", "cannon", "tank", "knife", "cleaver",
        "scabbard", "sword", "bow", "hatchet", "axe", "ammunition", "bullet"
    )

    init {
        try {
            val options = ImageClassifier.ImageClassifierOptions.builder()
                .setMaxResults(5)
                .setScoreThreshold(0.22f)
                .build()
            classifier = ImageClassifier.createFromFileAndOptions(
                context,
                "red_alert_model.tflite",
                options
            )
            isModelLoaded = true
        } catch (_: Exception) {
            isModelLoaded = false
        }
    }

    fun classify(bitmap: Bitmap): String? {
        val activeClassifier = classifier
        if (activeClassifier != null) {
            val scaled = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
            try {
                val tensorImage = TensorImage.fromBitmap(scaled)
                val results = activeClassifier.classify(tensorImage)
                val categories = results.firstOrNull()?.categories ?: emptyList()

                // 1. Check for weapon / hazardous object predictions
                for (cat in categories) {
                    val lbl = cat.label.lowercase(Locale.ROOT)
                    if (weaponKeywords.any { wk -> lbl.contains(wk) }) {
                        return "[WEAPON AI] ${cat.label} (${(cat.score * 100).toInt()}%)"
                    }
                }
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        }

        // 2. Fast on-device YCbCr skin-exposure heuristic for adult / indecent content flagging
        val skinRatio = estimateSkinExposureRatio(bitmap)
        if (skinRatio >= 0.52f) {
            return "[EXPOSURE / ADULT] High skin ratio (${(skinRatio * 100).toInt()}%)"
        }

        return null
    }

    private fun estimateSkinExposureRatio(bitmap: Bitmap): Float {
        val thumb = Bitmap.createScaledBitmap(bitmap, 48, 48, false)
        return try {
            var skinPixels = 0
            val total = 48 * 48
            for (y in 0 until 48) {
                for (x in 0 until 48) {
                    val p = thumb.getPixel(x, y)
                    val r = Color.red(p)
                    val g = Color.green(p)
                    val b = Color.blue(p)
                    val cb = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b
                    val cr = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b
                    if (cb in 77.0..127.0 && cr in 133.0..173.0 && r > 60 && r > g && r > b) {
                        skinPixels++
                    }
                }
            }
            skinPixels.toFloat() / total.toFloat()
        } finally {
            if (thumb !== bitmap) thumb.recycle()
        }
    }

    fun close() {
        classifier?.close()
        classifier = null
    }
}
