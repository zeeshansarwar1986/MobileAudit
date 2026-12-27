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

    private var points: List<LocationSnapshot> = emptyList()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_location_bg)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_stroke)
        strokeWidth = 2f
    }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary)
        style = Paint.Style.STROKE
        strokeWidth = 4f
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
    private val oldPinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.white)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }

    fun setLocations(list: List<LocationSnapshot>) {
        points = list
        invalidate()
    }

    fun setLocation(loc: LocationSnapshot?) {
        points = if (loc != null) listOf(loc) else emptyList()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f - 10f

        canvas.drawRoundRect(0f, 0f, w, h, 28f, 28f, bgPaint)

        val step = 56f
        var gx = step
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            gx += step
        }
        var gy = step
        while (gy < h) {
            canvas.drawLine(0f, gy, w, gy, gridPaint)
            gy += step
        }

        if (points.isEmpty()) {
            canvas.drawCircle(cx, cy, 42f, ringPaint)
            canvas.drawCircle(cx, cy, 42f, ringStrokePaint)
            canvas.drawText("No GPS fix", cx, h - 16f, textPaint)
            return
        }

        val minLat = points.minOf { it.lat }
        val maxLat = points.maxOf { it.lat }
        val minLng = points.minOf { it.lng }
        val maxLng = points.maxOf { it.lng }
        val latSpan = (maxLat - minLat).takeIf { it > 0.0001 } ?: 0.002
        val lngSpan = (maxLng - minLng).takeIf { it > 0.0001 } ?: 0.002

        val padX = 56f
        val padTop = 36f
        val padBottom = 44f
        val usableW = (w - padX * 2).coerceAtLeast(40f)
        val usableH = (h - padTop - padBottom).coerceAtLeast(40f)

        val coords = points.map { p ->
            val px = if (points.size == 1) cx else padX + (((p.lng - minLng) / lngSpan) * usableW).toFloat()
            val py = if (points.size == 1) cy else padTop + (((maxLat - p.lat) / latSpan) * usableH).toFloat()
            px to py
        }

        if (coords.size > 1) {
            val trail = Path()
            coords.forEachIndexed { idx, (px, py) ->
                if (idx == 0) trail.moveTo(px, py) else trail.lineTo(px, py)
            }
            canvas.drawPath(trail, pathPaint)
        }

        // Older points
        coords.drop(1).forEach { (px, py) ->
            canvas.drawCircle(px, py, 10f, oldPinPaint)
            canvas.drawCircle(px, py, 4f, centerDotPaint)
        }

        // Latest point (index 0)
        val (lx, ly) = coords.first()
        canvas.drawCircle(lx, ly, 34f, ringPaint)
        canvas.drawCircle(lx, ly, 34f, ringStrokePaint)
        val pinPath = Path().apply {
            moveTo(lx, ly + 6f)
            lineTo(lx - 14f, ly - 18f)
            lineTo(lx + 14f, ly - 18f)
            close()
        }
        canvas.drawPath(pinPath, pinPaint)
        canvas.drawCircle(lx, ly - 22f, 16f, pinPaint)
        canvas.drawCircle(lx, ly - 22f, 6f, centerDotPaint)

        val latest = points.first()
        val label = String.format(
            Locale.US,
            "%.4f, %.4f (±%.0fm) • %d pts",
            latest.lat, latest.lng, latest.accuracyM, points.size
        )
        canvas.drawText(label, cx, h - 14f, textPaint)
    }
}
