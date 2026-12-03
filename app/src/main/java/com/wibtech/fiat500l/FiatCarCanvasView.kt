package com.wibtech.fiat500l

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

class FiatCarCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var headlightsOn: Boolean = true
        set(value) { field = value; invalidate() }

    var dpfRegenActive: Boolean = false
        set(value) { field = value; invalidate() }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66000000")
        maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
    }
    private val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111319")
    }
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A3242")
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF6B74")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val tailLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF2A36")
    }
    private val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val regenGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f + 12f
        val carW = min(width * 0.44f, 124f)
        val carH = min(height * 0.74f, 218f)

        val left = cx - carW / 2f
        val top = cy - carH / 2f
        val right = cx + carW / 2f
        val bottom = cy + carH / 2f

        // Ground drop shadow
        canvas.drawRoundRect(left - 6f, top + 8f, right + 6f, bottom + 10f, 32f, 32f, shadowPaint)

        // Headlight beams
        if (headlightsOn) {
            val beamHeight = carH * 0.34f
            headlightPaint.shader = LinearGradient(
                cx, top, cx, top - beamHeight,
                Color.parseColor("#77E8F4FF"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            val leftBeam = Path().apply {
                moveTo(left + 14f, top + 6f)
                lineTo(left - 20f, top - beamHeight)
                lineTo(left + 36f, top - beamHeight)
                lineTo(left + 28f, top + 6f)
                close()
            }
            val rightBeam = Path().apply {
                moveTo(right - 14f, top + 6f)
                lineTo(right + 20f, top - beamHeight)
                lineTo(right - 36f, top - beamHeight)
                lineTo(right - 28f, top + 6f)
                close()
            }
            canvas.drawPath(leftBeam, headlightPaint)
            canvas.drawPath(rightBeam, headlightPaint)
        }

        // DPF Regen exhaust glow
        if (dpfRegenActive) {
            regenGlowPaint.shader = RadialGradient(
                cx, bottom + 14f, 48f,
                Color.parseColor("#BBFF6B00"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, bottom + 14f, 48f, regenGlowPaint)
        }

        // Rosso Red Metallic Body Gradient
        bodyPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(Color.parseColor("#F02432"), Color.parseColor("#B8141E"), Color.parseColor("#E31E2B")),
            null,
            Shader.TileMode.CLAMP
        )

        // Side mirrors
        canvas.drawRoundRect(left - 11f, top + carH * 0.27f, left + 2f, top + carH * 0.34f, 5f, 5f, bodyPaint)
        canvas.drawRoundRect(right - 2f, top + carH * 0.27f, right + 11f, top + carH * 0.34f, 5f, 5f, bodyPaint)

        // Main 500L silhouette
        val bodyRect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(bodyRect, 30f, 30f, bodyPaint)
        canvas.drawRoundRect(bodyRect, 30f, 30f, outlinePaint)

        // Bonnet crease lines
        val creasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#44000000")
            strokeWidth = 2f
        }
        canvas.drawLine(left + 22f, top + 14f, left + 26f, top + carH * 0.19f, creasePaint)
        canvas.drawLine(right - 22f, top + 14f, right - 26f, top + carH * 0.19f, creasePaint)

        // Panoramic glass & windows
        val glassRect = RectF(left + 11f, top + carH * 0.19f, right - 11f, bottom - carH * 0.11f)
        canvas.drawRoundRect(glassRect, 20f, 20f, glassPaint)

        // Gloss Black Floating Roof
        val roofRect = RectF(left + 15f, top + carH * 0.32f, right - 15f, bottom - carH * 0.21f)
        canvas.drawRoundRect(roofRect, 15f, 15f, roofPaint)

        // Rear LED Taillights
        canvas.drawRoundRect(left + 12f, bottom - 10f, left + 30f, bottom - 3f, 4f, 4f, tailLightPaint)
        canvas.drawRoundRect(right - 30f, bottom - 10f, right - 12f, bottom - 3f, 4f, 4f, tailLightPaint)
    }
}
