package com.example.wavesound

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class CircularVisualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var audioBytes: ByteArray? = null
    private val barCount = 120
    private val innerRadius = 110f
    private val barMaxLength = 90f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var sweepGradient: SweepGradient? = null
    private var animAngle = 0f
    private val colors = intArrayOf(
        Color.RED, Color.MAGENTA, Color.BLUE, Color.CYAN, Color.GREEN, Color.YELLOW, Color.RED
    )

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cx = w / 2f
        val cy = h / 2f
        sweepGradient = SweepGradient(cx, cy, colors, null)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = audioBytes ?: return
        val cx = width / 2f
        val cy = height / 2f
        val angleStep = 360f / barCount
        val gradientMatrix = Matrix()
        animAngle = (animAngle + 2) % 360
        gradientMatrix.postRotate(animAngle, cx, cy)
        sweepGradient?.setLocalMatrix(gradientMatrix)
        paint.shader = sweepGradient

        for (i in 0 until barCount) {
            val angle = Math.toRadians((i * angleStep - 90).toDouble())
            val index = (i * data.size) / barCount
            val value = data.getOrNull(index) ?: 0
            val magnitude = (value + 128).toFloat() / 255f
            val barLength = 12f + magnitude * barMaxLength
            val startX = cx + innerRadius * Math.cos(angle).toFloat()
            val startY = cy + innerRadius * Math.sin(angle).toFloat()
            val stopX = cx + (innerRadius + barLength) * Math.cos(angle).toFloat()
            val stopY = cy + (innerRadius + barLength) * Math.sin(angle).toFloat()
            canvas.drawLine(startX, startY, stopX, stopY, paint)
        }
        postInvalidateOnAnimation()
    }

    fun updateFFT(bytes: ByteArray) {
        this.audioBytes = bytes
        invalidate()
    }
}
