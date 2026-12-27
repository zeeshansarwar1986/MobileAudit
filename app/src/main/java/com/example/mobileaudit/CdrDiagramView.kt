package com.example.mobileaudit

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.cos
import kotlin.math.sin

class CdrDiagramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var buckets: List<CdrBucket> = emptyList()
    private var centerLabel = "THIS PHONE"

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_cdr_bg)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_cdr)
        strokeCap = Paint.Cap.ROUND
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_surface)
    }
    private val nodeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_cdr)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val centerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.white)
        textSize = 23f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = 21f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_cdr)
        textSize = 20f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun setData(topBuckets: List<CdrBucket>, centerText: String) {
        buckets = topBuckets.take(8)
        centerLabel = centerText
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f

        canvas.drawRoundRect(0f, 0f, w, h, 28f, 28f, bgPaint)

        if (buckets.isEmpty()) {
            canvas.drawCircle(cx, cy, 48f, centerPaint)
            canvas.drawText(centerLabel, cx, cy + 8f, centerTextPaint)
            return
        }

        val maxCalls = (buckets.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
        val orbitR = minOf(w, h) * 0.34f
        val n = buckets.size

        // Draw edges first
        buckets.forEachIndexed { idx, b ->
            val angle = -Math.PI / 2.0 + (2.0 * Math.PI * idx / n)
            val nx = cx + (orbitR * cos(angle)).toFloat()
            val ny = cy + (orbitR * sin(angle)).toFloat()
            val ratio = b.total.toFloat() / maxCalls.toFloat()
            linePaint.strokeWidth = 3f + ratio * 11f
            linePaint.alpha = (110 + (ratio * 145)).toInt().coerceIn(80, 255)
            canvas.drawLine(cx, cy, nx, ny, linePaint)
        }

        // Draw center node
        canvas.drawCircle(cx, cy, 50f, centerPaint)
        canvas.drawText(centerLabel.take(10), cx, cy + 7f, centerTextPaint)

        // Draw outer contact nodes
        buckets.forEachIndexed { idx, b ->
            val angle = -Math.PI / 2.0 + (2.0 * Math.PI * idx / n)
            val nx = cx + (orbitR * cos(angle)).toFloat()
            val ny = cy + (orbitR * sin(angle)).toFloat()

            canvas.drawCircle(nx, ny, 34f, nodePaint)
            canvas.drawCircle(nx, ny, 34f, nodeStrokePaint)
            canvas.drawText("${b.total}", nx, ny + 7f, countPaint)

            val rawLabel = b.contactName?.takeIf { it.isNotBlank() } ?: b.number
            val shortNum = if (rawLabel.length > 11) rawLabel.take(10) + ".." else rawLabel
            val labelY = if (ny > cy) ny + 54f else ny - 42f
            canvas.drawText(shortNum, nx, labelY, labelPaint)
        }
    }
}
