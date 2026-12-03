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

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D91E2A")
        style = Paint.Style.FILL
    }

    private val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#14171F")
        style = Paint.Style.FILL
    }

    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#252B38")
        style = Paint.Style.FILL
    }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5C66")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val regenGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f + 10f
        val carW = min(width * 0.42f, 118f)
        val carH = min(height * 0.72f, 210f)

        val left = cx - carW / 2f
        val top = cy - carH / 2f
        val right = cx + carW / 2f
        val bottom = cy + carH / 2f

        if (headlightsOn) {
            val beamHeight = carH * 0.36f
            headlightPaint.shader = LinearGradient(
                cx, top, cx, top - beamHeight,
                Color.parseColor("#66E8F4FF"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            val leftBeam = Path().apply {
                moveTo(left + 12f, top + 6f)
                lineTo(left - 18f, top - beamHeight)
                lineTo(left + 34f, top - beamHeight)
                lineTo(left + 26f, top + 6f)
                close()
            }
            val rightBeam = Path().apply {
                moveTo(right - 12f, top + 6f)
                lineTo(right + 18f, top - beamHeight)
                lineTo(right - 34f, top - beamHeight)
                lineTo(right - 26f, top + 6f)
                close()
            }
            canvas.drawPath(leftBeam, headlightPaint)
            canvas.drawPath(rightBeam, headlightPaint)
        }

        if (dpfRegenActive) {
            regenGlowPaint.shader = RadialGradient(
                cx, bottom + 12f, 46f,
                Color.parseColor("#AAFF6B00"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, bottom + 12f, 46f, regenGlowPaint)
        }

        canvas.drawRoundRect(left - 10f, top + carH * 0.28f, left + 2f, top + carH * 0.35f, 4f, 4f, bodyPaint)
        canvas.drawRoundRect(right - 2f, top + carH * 0.28f, right + 10f, top + carH * 0.35f, 4f, 4f, bodyPaint)

        val bodyRect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(bodyRect, 28f, 28f, bodyPaint)
        canvas.drawRoundRect(bodyRect, 28f, 28f, outlinePaint)

        val glassRect = RectF(left + 10f, top + carH * 0.18f, right - 10f, bottom - carH * 0.12f)
        canvas.drawRoundRect(glassRect, 18f, 18f, glassPaint)

        val roofRect = RectF(left + 14f, top + carH * 0.32f, right - 14f, bottom - carH * 0.22f)
        canvas.drawRoundRect(roofRect, 14f, 14f, roofPaint)
    }
}
