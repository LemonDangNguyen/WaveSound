package com.example.wavesound.ui.view

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.example.wavesound.domain.model.SplitSpectrum
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

class CircularVisualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val totalBars = 256
    private val barsPerHalf = totalBars / 2

    private var spectrum: SplitSpectrum? = null

    // Auto-fit: không tràn
    private var innerRadius = 100f
    private var baseLenTop = 10f
    private var baseLenBottom = 10f
    private var maxLenTop = 0f
    private var maxLenBottom = 0f
    private val edgeMargin = 16f // chừa mép cho tick/nhãn

    // Cột nhảy dài hơn
    private val lengthGammaTop = 0.8f
    private val lengthGammaBottom = 0.8f
    private val barWidth = 7f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // RGB chạy
    private var huePhase = 0f
    private val hueSpeed = 1.8f
    private val hueStepPerBar = 120f / barsPerHalf

    private val lowCount  = barsPerHalf / 3
    private val midCount  = barsPerHalf / 3
    private val highCount = barsPerHalf - lowCount - midCount

    // Thang SPL 0..120 dB (hiển thị)
    private val SPL_MAX = 120f
    private val splTicksTop = floatArrayOf(0f, 20f, 40f, 60f, 80f, 100f, 120f)
    private val splTicksBottom = floatArrayOf(0f, 20f, 40f, 60f, 80f, 100f, 120f)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(140, 200, 200, 220)
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(10f, 12f), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 230, 230, 240)
        textSize = 28f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 255, 255, 255)
        textSize = 26f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val minDim = min(w - paddingLeft - paddingRight, h - paddingTop - paddingBottom).toFloat()
        val availR = minDim / 2f - edgeMargin

        // Vòng tròn nhỏ để cột vươn dài
        innerRadius   = availR * 0.45f
        baseLenTop    = availR * 0.10f
        baseLenBottom = availR * 0.10f

        // đảm bảo không tràn
        maxLenTop     = (availR - (innerRadius + baseLenTop)).coerceAtLeast(0f)
        maxLenBottom  = (availR - (innerRadius + baseLenBottom)).coerceAtLeast(0f)

        // chữ
        textPaint.textSize = minDim * 0.035f
        labelPaint.textSize = minDim * 0.03f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val spec = spectrum ?: return

        val cx = width / 2f
        val cy = height / 2f
        val angleStep = 180f / barsPerHalf

        // Thang SPL trước
        drawSPLScaleTop(canvas, cx, cy)
        drawSPLScaleBottom(canvas, cx, cy)
        drawBandLabels(canvas, cx, cy)

        // Instrument (nửa trên): 270°..450°
        for (i in 0 until barsPerHalf) {
            val unit = spec.instrument[i].coerceIn(0f, 1f)
            if (unit < 0.01f) continue
            val desired = 270f + i * angleStep
            val angle = Math.toRadians((desired - 90f).toDouble())
            val len = baseLenTop + unit.pow(lengthGammaTop) * maxLenTop

            val sx = cx + innerRadius * cos(angle).toFloat()
            val sy = cy + innerRadius * sin(angle).toFloat()
            val ex = cx + (innerRadius + len) * cos(angle).toFloat()
            val ey = cy + (innerRadius + len) * sin(angle).toFloat()

            paint.color = rainbowInstrumentColor(i, unit)
            paint.strokeWidth = barWidth
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(sx, sy, ex, ey, paint)
        }

        // Vocal (nửa dưới): 90°..270°
        for (i in 0 until barsPerHalf) {
            val unit = spec.vocal[i].coerceIn(0f, 1f)
            if (unit < 0.01f) continue
            val desired = 90f + i * angleStep
            val angle = Math.toRadians((desired - 90f).toDouble())
            val len = baseLenBottom + unit.pow(lengthGammaBottom) * maxLenBottom

            val sx = cx + innerRadius * cos(angle).toFloat()
            val sy = cy + innerRadius * sin(angle).toFloat()
            val ex = cx + (innerRadius + len) * cos(angle).toFloat()
            val ey = cy + (innerRadius + len) * sin(angle).toFloat()

            paint.color = rainbowVocalColor(i, unit)
            paint.strokeWidth = barWidth
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(sx, sy, ex, ey, paint)
        }

        huePhase = (huePhase + hueSpeed) % 360f
        postInvalidateOnAnimation()
    }

    // ===== Scale SPL 0..120 dB =====
    private fun drawSPLScaleTop(canvas: Canvas, cx: Float, cy: Float) {
        for (spl in splTicksTop) {
            val u = splToUnit(spl)
            val r = innerRadius + baseLenTop + u * maxLenTop
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)
            canvas.drawArc(rect, 270f, 180f, false, gridPaint)
            canvas.drawText("${spl.toInt()} dB", cx, cy - r - 6f, textPaint)
        }
    }

    private fun drawSPLScaleBottom(canvas: Canvas, cx: Float, cy: Float) {
        for (spl in splTicksBottom) {
            val u = splToUnit(spl)
            val r = innerRadius + baseLenBottom + u * maxLenBottom
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)
            canvas.drawArc(rect, 90f, 180f, false, gridPaint)
            canvas.drawText("${spl.toInt()} dB", cx, cy + r + textPaint.textSize, textPaint)
        }
    }

    private fun drawBandLabels(canvas: Canvas, cx: Float, cy: Float) {
        // Instrument: 270–330 LOW, 330–390 MID, 390–450 HIGH
        drawArcLabel(canvas, cx, cy, innerRadius + maxLenTop + 18f, 270f, 60f, "Instrument LOW")
        drawArcLabel(canvas, cx, cy, innerRadius + maxLenTop + 18f, 330f, 60f, "Instrument MID")
        drawArcLabel(canvas, cx, cy, innerRadius + maxLenTop + 18f, 390f, 60f, "Instrument HIGH")
        // Vocal: 90–150 Warmth, 150–210 Intelligibility, 210–270 Presence/Air
        drawArcLabel(canvas, cx, cy, innerRadius + maxLenBottom + 18f, 90f, 60f, "Vocal Warmth")
        drawArcLabel(canvas, cx, cy, innerRadius + maxLenBottom + 18f, 150f, 60f, "Vocal Intelligibility")
        drawArcLabel(canvas, cx, cy, innerRadius + maxLenBottom + 18f, 210f, 60f, "Vocal Presence/Air")
    }

    private fun drawArcLabel(canvas: Canvas, cx: Float, cy: Float, r: Float, start: Float, sweep: Float, text: String) {
        val mid = Math.toRadians((start + sweep / 2f - 90f).toDouble())
        val tx = cx + r * cos(mid).toFloat()
        val ty = cy + r * sin(mid).toFloat()
        canvas.drawText(text, tx, ty, labelPaint)
    }

    // Màu RGB
    private fun rainbowInstrumentColor(index: Int, unit: Float): Int {
        val (offset, sat, valBase) = when {
            index < lowCount -> Triple(0f, 1f, 0.9f)
            index < lowCount + midCount -> Triple(60f, 0.95f, 0.95f)
            else -> Triple(120f, 1f, 1f)
        }
        val hue = (huePhase + offset + index * hueStepPerBar) % 360f
        val value = (valBase * (0.6f + 0.4f * unit)).coerceIn(0f, 1f)
        val alpha = (90 + 165 * unit).toInt().coerceIn(70, 255)
        return hsvColor(hue, sat, value, alpha)
    }

    private fun rainbowVocalColor(index: Int, unit: Float): Int {
        val hue = (huePhase + 180f + index * (hueStepPerBar * 0.8f)) % 360f
        val sat = 0.18f // muốn trắng tinh: 0f
        val value = (0.96f * (0.65f + 0.35f * unit)).coerceIn(0f, 1f)
        val alpha = (95 + 160 * unit).toInt().coerceIn(70, 255)
        return hsvColor(hue, sat, value, alpha)
    }

    private fun hsvColor(h: Float, s: Float, v: Float, a: Int): Int {
        val hsv = floatArrayOf(h, s.coerceIn(0f,1f), v.coerceIn(0f,1f))
        val rgb = Color.HSVToColor(hsv)
        return Color.argb(a.coerceIn(0,255), Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }

    private fun splToUnit(spl: Float): Float = (spl / SPL_MAX).coerceIn(0f, 1f)

    fun updateSpectrum(s: SplitSpectrum) {
        this.spectrum = s
        invalidate()
    }
}
