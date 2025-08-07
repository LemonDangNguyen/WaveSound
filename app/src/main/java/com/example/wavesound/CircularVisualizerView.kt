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
    private val barCount = 256
    private val innerRadius = 110f
    private val barMaxLength = 120f
    private val barWidth = 8f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var animAngle = 0f

    // Định nghĩa dải tần số cho vocal (nửa dưới)
    private val vocalFrequencyBands = arrayOf(
        80f to 250f,     // Vocal fundamentals - bass vocal
        250f to 500f,    // Vocal body - mid vocal
        500f to 1000f,   // Vocal clarity - mid-high vocal
        1000f to 2000f,  // Vocal presence - high vocal
        2000f to 4000f,  // Vocal brightness - very high vocal
        4000f to 8000f   // Vocal air - breath sounds
    )

    // Định nghĩa dải tần số cho nhạc cụ (nửa trên)
    private val instrumentFrequencyBands = arrayOf(
        20f to 80f,      // Sub-bass - kick drum, bass guitar low
        80f to 200f,     // Bass - bass guitar, piano low
        200f to 800f,    // Mid-low - guitar, piano mid
        800f to 2500f,   // Mid - guitar, piano, snare
        2500f to 6000f,  // Mid-high - guitar harmonics, cymbals
        6000f to 20000f  // High - cymbals, hi-hat, violin harmonics
    )

    // Màu sắc cho vocal (warm colors)
    private val vocalColors = intArrayOf(
        Color.parseColor("#FF6B35"), // Orange-red
        Color.parseColor("#F7931E"), // Orange
        Color.parseColor("#FFD23F"), // Yellow-orange
        Color.parseColor("#FFF700"), // Yellow
        Color.parseColor("#ADFF2F"), // Yellow-green
        Color.parseColor("#00FF7F")  // Spring green
    )

    // Màu sắc cho nhạc cụ (cool colors)
    private val instrumentColors = intArrayOf(
        Color.parseColor("#8B0000"), // Dark red
        Color.parseColor("#FF1493"), // Deep pink
        Color.parseColor("#9932CC"), // Dark orchid
        Color.parseColor("#4169E1"), // Royal blue
        Color.parseColor("#00CED1"), // Dark turquoise
        Color.parseColor("#FFFFFF")  // White
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = audioBytes ?: return
        val cx = width / 2f
        val cy = height / 2f

        // Animation
        animAngle = (animAngle + 1) % 360

        // Chia hình tròn thành 2 nửa
        val totalBars = barCount
        val barsPerHalf = totalBars / 2

        // Nửa dưới cho vocal (180° đến 360°)
        drawVocalSection(canvas, data, cx, cy, barsPerHalf, 180f)

        // Nửa trên cho nhạc cụ (0° đến 180°)
        drawInstrumentSection(canvas, data, cx, cy, barsPerHalf, 0f)

        postInvalidateOnAnimation()
    }

    private fun drawVocalSection(canvas: Canvas, data: ByteArray, cx: Float, cy: Float,
                                 barCount: Int, startAngle: Float) {
        val angleStep = 180f / barCount

        for (i in 0 until barCount) {
            val angle = Math.toRadians((startAngle + i * angleStep - 90).toDouble())
            val index = (i * data.size) / barCount
            val value = data.getOrNull(index) ?: 0
            val magnitude = (value + 128).toFloat() / 255f

            // Tính tần số cho vocal
            val frequency = getFrequencyForBar(i, barCount, 22050) // Nửa dải tần
            val bandIndex = getVocalFrequencyBand(frequency)
            val bandMultiplier = getVocalBandMultiplier(bandIndex)

            // Vocal thường có năng lượng trong khoảng 80Hz-8kHz
            val vocalResponse = getVocalFrequencyResponse(frequency)

            val barLength = 15f + magnitude * barMaxLength * bandMultiplier * vocalResponse

            val startX = cx + innerRadius * Math.cos(angle).toFloat()
            val startY = cy + innerRadius * Math.sin(angle).toFloat()
            val stopX = cx + (innerRadius + barLength) * Math.cos(angle).toFloat()
            val stopY = cy + (innerRadius + barLength) * Math.sin(angle).toFloat()

            val color = getAnimatedColor(vocalColors[bandIndex], magnitude)
            paint.color = color
            paint.strokeWidth = barWidth
            paint.strokeCap = Paint.Cap.ROUND

            canvas.drawLine(startX, startY, stopX, stopY, paint)
        }
    }

    private fun drawInstrumentSection(canvas: Canvas, data: ByteArray, cx: Float, cy: Float,
                                      barCount: Int, startAngle: Float) {
        val angleStep = 180f / barCount

        for (i in 0 until barCount) {
            val angle = Math.toRadians((startAngle + i * angleStep - 90).toDouble())
            val index = ((i + barCount) * data.size) / (barCount * 2)
            val value = data.getOrNull(index) ?: 0
            val magnitude = (value + 128).toFloat() / 255f

            // Tính tần số cho nhạc cụ
            val frequency = getFrequencyForBar(i, barCount, 22050)
            val bandIndex = getInstrumentFrequencyBand(frequency)
            val bandMultiplier = getInstrumentBandMultiplier(bandIndex)

            // Nhạc cụ có dải tần rộng hơn từ 20Hz-20kHz
            val instrumentResponse = getInstrumentFrequencyResponse(frequency)

            val barLength = 15f + magnitude * barMaxLength * bandMultiplier * instrumentResponse

            val startX = cx + innerRadius * Math.cos(angle).toFloat()
            val startY = cy + innerRadius * Math.sin(angle).toFloat()
            val stopX = cx + (innerRadius + barLength) * Math.cos(angle).toFloat()
            val stopY = cy + (innerRadius + barLength) * Math.sin(angle).toFloat()

            val color = getAnimatedColor(instrumentColors[bandIndex], magnitude)
            paint.color = color
            paint.strokeWidth = barWidth
            paint.strokeCap = Paint.Cap.ROUND

            canvas.drawLine(startX, startY, stopX, stopY, paint)
        }
    }

    private fun getFrequencyForBar(barIndex: Int, totalBars: Int, maxFreq: Int): Float {
        return (barIndex.toFloat() / totalBars) * maxFreq
    }

    // Xác định dải tần số vocal
    private fun getVocalFrequencyBand(frequency: Float): Int {
        for (i in vocalFrequencyBands.indices) {
            val (minFreq, maxFreq) = vocalFrequencyBands[i]
            if (frequency >= minFreq && frequency < maxFreq) {
                return i
            }
        }
        return vocalFrequencyBands.size - 1
    }

    // Xác định dải tần số nhạc cụ
    private fun getInstrumentFrequencyBand(frequency: Float): Int {
        for (i in instrumentFrequencyBands.indices) {
            val (minFreq, maxFreq) = instrumentFrequencyBands[i]
            if (frequency >= minFreq && frequency < maxFreq) {
                return i
            }
        }
        return instrumentFrequencyBands.size - 1
    }

    // Hệ số nhân cho vocal
    private fun getVocalBandMultiplier(bandIndex: Int): Float {
        return when (bandIndex) {
            0 -> 1.2f  // Vocal fundamentals
            1 -> 1.4f  // Vocal body - quan trọng nhất
            2 -> 1.3f  // Vocal clarity
            3 -> 1.2f  // Vocal presence
            4 -> 1.0f  // Vocal brightness
            5 -> 0.8f  // Vocal air
            else -> 1.0f
        }
    }

    // Hệ số nhân cho nhạc cụ
    private fun getInstrumentBandMultiplier(bandIndex: Int): Float {
        return when (bandIndex) {
            0 -> 1.6f  // Sub-bass - kick drum
            1 -> 1.4f  // Bass - bass guitar
            2 -> 1.1f  // Mid-low
            3 -> 1.3f  // Mid - snare, guitar
            4 -> 1.2f  // Mid-high - harmonics
            5 -> 1.0f  // High - cymbals
            else -> 1.0f
        }
    }

    // Phản hồi tần số vocal
    private fun getVocalFrequencyResponse(frequency: Float): Float {
        return when {
            frequency in 100f..300f -> 1.3f   // Vocal warmth
            frequency in 300f..1000f -> 1.5f  // Vocal intelligibility
            frequency in 1000f..3000f -> 1.4f // Vocal presence
            frequency in 3000f..8000f -> 1.1f // Vocal clarity
            else -> 0.9f
        }
    }

    // Phản hồi tần số nhạc cụ
    private fun getInstrumentFrequencyResponse(frequency: Float): Float {
        return when {
            frequency in 40f..80f -> 1.5f     // Kick drum punch
            frequency in 80f..200f -> 1.4f    // Bass guitar warmth
            frequency in 200f..800f -> 1.2f   // Guitar/piano body
            frequency in 2000f..5000f -> 1.3f // Guitar/piano attack
            frequency in 8000f..12000f -> 1.2f // Cymbal shimmer
            else -> 1.0f
        }
    }

    // Màu sắc động
    private fun getAnimatedColor(baseColor: Int, magnitude: Float): Int {
        val alpha = (255 * magnitude).toInt().coerceIn(50, 255)
        return Color.argb(
            alpha,
            Color.red(baseColor),
            Color.green(baseColor),
            Color.blue(baseColor)
        )
    }

    fun updateFFT(bytes: ByteArray) {
        this.audioBytes = bytes
        invalidate()
    }
}
