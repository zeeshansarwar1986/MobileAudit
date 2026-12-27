package com.example.mobileaudit

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale

class OfflineMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var snapshot: LocationSnapshot? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_location_bg)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_stroke)
        strokeWidth = 2f
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_location)
        alpha = 45
    }
    private val ringStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_location)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_red_alert)
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.white)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = 30f
        textAlign = Paint.Align.CENTER
    }

    fun setLocation(loc: LocationSnapshot?) {
        snapshot = loc
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f - 12f

        canvas.drawRoundRect(0f, 0f, w, h, 28f, 28f, bgPaint)

        // Subtle map grid lines
        val step = 56f
        var x = step
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, gridPaint)
            x += step
        }
        var y = step
        while (y < h) {
            canvas.drawLine(0f, y, w, y, gridPaint)
            y += step
        }

        // Crosshair axes
        canvas.drawLine(0f, cy, w, cy, ringStrokePaint)
        canvas.drawLine(cx, 0f, cx, h, ringStrokePaint)

        // Accuracy halo
        val radius = (minOf(w, h) * 0.25f)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius, ringStrokePaint)

        // Map pin
        val pinPath = Path().apply {
            moveTo(cx, cy + 8f)
            lineTo(cx - 18f, cy - 22f)
            lineTo(cx + 18f, cy - 22f)
            close()
        }
        canvas.drawPath(pinPath, pinPaint)
        canvas.drawCircle(cx, cy - 26f, 20f, pinPaint)
        canvas.drawCircle(cx, cy - 26f, 8f, centerDotPaint)

        val loc = snapshot
        val label = if (loc != null) {
            String.format(Locale.US, "%.5f, %.5f (±%.0fm)", loc.lat, loc.lng, loc.accuracyM)
        } else {
            "—"
        }
        canvas.drawText(label, cx, h - 18f, textPaint)
    }
}
