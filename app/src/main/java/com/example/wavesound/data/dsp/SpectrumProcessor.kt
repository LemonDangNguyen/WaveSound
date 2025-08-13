package com.example.wavesound.data.dsp

import com.example.wavesound.domain.model.SplitSpectrum
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class SpectrumProcessor(
    private val sampleRate: Int = 44100,
    private val n: Int = 2048,
    private val barsPerHalf: Int = 128
) {
    private val hann: FloatArray = FloatArray(n) { i ->
        (0.5f * (1 - Math.cos(2.0 * Math.PI * i / (n - 1))).toFloat())
    }

    // Dải tần (không chồng lấp cơ bản)
    private val vocalMin = 100f
    private val vocalMax = 3400f
    private val instrLowMin = 20f
    private val instrLowMax = 100f
    private val instrMidMin = 300f
    private val instrMidMax = 3000f
    private val instrHighMin = 3400f
    private val instrHighMax = 20000f

    // MID nhạc cụ trừ bớt speech
    private val vocalSubtractFactor = 0.8f

    // dBFS mapping (nội bộ DSP) → unit [0..1]; View hiển thị SPL 0..120
    private val dbFloor = -80f
    private val epsilon = 1e-12f

    // Noise floor thích ứng (per-bar)
    private val noiseVocal = FloatArray(barsPerHalf) { 1e-6f }
    private val noiseInstr = FloatArray(barsPerHalf) { 1e-6f }
    private val noiseAlphaGrow = 0.02f  // khi năng lượng nhỏ → cập nhật nhanh
    private val noiseAlphaHold = 0.002f // khi năng lượng lớn → cập nhật chậm
    private val noiseMul = 1.2f         // mức trừ nền

    // VAD thô (0..1). 1 = speech-dominant
    private var vadSmooth = 0f
    private val vadAlpha = 0.15f

    private fun fToBin(f: Float): Int = ((f / sampleRate) * n).toInt().coerceIn(0, n / 2 - 1)

    fun computeSplitSpectrum(framePcm16: ShortArray): SplitSpectrum {
        require(framePcm16.size == n) { "Frame must be size N=$n" }

        // Window + FFT
        val real = FloatArray(n) { i -> (framePcm16[i] / 32768f) * hann[i] }
        val imag = FloatArray(n) { 0f }
        FFT.transform(real, imag)

        // Power spectrum (0..N/2)
        val powSpec = FloatArray(n / 2) { k ->
            val mag = hypot(real[k].toDouble(), imag[k].toDouble()).toFloat()
            mag * mag
        }

        // Chia bar instrument
        val lowCount  = barsPerHalf / 3
        val midCount  = barsPerHalf / 3
        val highCount = barsPerHalf - lowCount - midCount

        // Power theo bar
        val vocalPow = FloatArray(barsPerHalf)
        val lowPow   = FloatArray(lowCount)
        val midPow   = FloatArray(midCount)
        val highPow  = FloatArray(highCount)

        binRangeToBarsPower(powSpec, fToBin(vocalMin), fToBin(vocalMax), vocalPow)
        binRangeToBarsPower(powSpec, fToBin(instrLowMin),  fToBin(instrLowMax),  lowPow)
        binRangeToBarsPower(powSpec, fToBin(instrMidMin),  fToBin(instrMidMax),  midPow)
        binRangeToBarsPower(powSpec, fToBin(instrHighMin), fToBin(instrHighMax), highPow)

        // Trừ speech khỏi MID instrument
        val vocalMidPow = FloatArray(midCount)
        binRangeToBarsPower(powSpec, fToBin(instrMidMin), fToBin(instrMidMax), vocalMidPow)
        for (i in 0 until midCount) {
            midPow[i] = max(0f, midPow[i] - vocalSubtractFactor * vocalMidPow[i])
        }

        // Ghép instrument
        val instrPow = FloatArray(barsPerHalf)
        for (i in 0 until lowCount)  instrPow[i] = lowPow[i]
        for (i in 0 until midCount)  instrPow[i + lowCount] = midPow[i]
        for (i in 0 until highCount) instrPow[i + lowCount + midCount] = highPow[i]

        // Noise floor thích ứng + trừ nền (per-bar)
        for (i in 0 until barsPerHalf) {
            val pv = vocalPow[i]; val nv = noiseVocal[i]
            val av = if (pv < nv) noiseAlphaGrow else noiseAlphaHold
            noiseVocal[i] = (1 - av) * nv + av * pv
            vocalPow[i] = max(0f, pv - noiseMul * noiseVocal[i])

            val pi = instrPow[i]; val ni = noiseInstr[i]
            val ai = if (pi < ni) noiseAlphaGrow else noiseAlphaHold
            noiseInstr[i] = (1 - ai) * ni + ai * pi
            instrPow[i] = max(0f, pi - noiseMul * noiseInstr[i])
        }

        // VAD: nếu speech-dominant → giảm mạnh instrument (đặc biệt high)
        val sumVocal = vocalPow.sum()
        val sumInstr = instrPow.sum()
        val total = sumVocal + sumInstr + 1e-9f
        val speechRatio = (sumVocal / total).coerceIn(0f, 1f)
        vadSmooth = (1 - vadAlpha) * vadSmooth + vadAlpha * speechRatio
        if (vadSmooth > 0.7f) {
            val lowCount  = barsPerHalf / 3
            val midCount  = barsPerHalf / 3
            val startHigh = lowCount + midCount
            for (i in 0 until barsPerHalf) instrPow[i] *= 0.25f
            for (i in startHigh until barsPerHalf) instrPow[i] *= 0.6f
        }

        // Power → dBFS → unit [0..1]
        val vocalUnit = FloatArray(barsPerHalf) { i -> dbToUnit(powerToDb(vocalPow[i])) }
        val instrUnit = FloatArray(barsPerHalf) { i -> dbToUnit(powerToDb(instrPow[i])) }

        // Mượt + gate nhỏ
        smoothHorizontal(vocalUnit, 0.4f)
        smoothHorizontal(instrUnit, 0.4f)
        applySoftGate(vocalUnit, 0.03f)
        applySoftGate(instrUnit, 0.03f)

        // Nén nhẹ cho trực quan
        compressNonLinear(vocalUnit, 0.85f)
        compressNonLinear(instrUnit, 0.85f)

        return SplitSpectrum(vocalUnit, instrUnit)
    }

    /** Gộp mean power từng bucket vào bars */
    private fun binRangeToBarsPower(powSpec: FloatArray, startBin: Int, endBin: Int, bars: FloatArray) {
        if (endBin <= startBin || bars.isEmpty()) {
            if (bars.isNotEmpty()) java.util.Arrays.fill(bars, 0f); return
        }
        val s = max(0, startBin)
        val e = min(powSpec.size - 1, endBin)
        val bins = e - s + 1
        val step = bins.toFloat() / bars.size
        var base = s.toFloat()
        for (b in bars.indices) {
            val bi = base.toInt()
            val bj = min(powSpec.size - 1, (base + step).toInt())
            var acc = 0f; var c = 0
            for (k in bi..bj) { acc += powSpec[k]; c++ }
            bars[b] = if (c > 0) acc / c else 0f
            base += step
        }
    }

    private fun powerToDb(power: Float): Float {
        val p = max(power, epsilon)
        return 10f * log10(p) // dBFS tương đối
    }

    private fun dbToUnit(db: Float): Float {
        val clamped = db.coerceAtLeast(dbFloor)   // dbFloor..0
        return ((clamped - dbFloor) / (-dbFloor)).coerceIn(0f, 1f)
    }

    private fun applySoftGate(arr: FloatArray, th: Float) { for (i in arr.indices) if (arr[i] < th) arr[i] = 0f }
    private fun compressNonLinear(arr: FloatArray, g: Float) { for (i in arr.indices) arr[i] = arr[i].coerceIn(0f,1f).pow(g) }
    private fun smoothHorizontal(arr: FloatArray, a: Float) {
        var prev = arr[0]
        for (i in 1 until arr.size) { val sm = a * prev + (1 - a) * arr[i]; arr[i] = sm; prev = sm }
    }

    fun resetNoise() {
        java.util.Arrays.fill(noiseVocal, 1e-6f)
        java.util.Arrays.fill(noiseInstr, 1e-6f)
        vadSmooth = 0f
    }
}
