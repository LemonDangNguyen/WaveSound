package com.example.wavesound.data.dsp

object FFT {
    // In-place radix-2 Cooley–Tukey
    fun transform(real: FloatArray, imag: FloatArray) {
        val n = real.size
        require(n == imag.size && Integer.bitCount(n) == 1) { "Size must be power of 2" }

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n - 1) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = (-2.0 * Math.PI / len)
            val wlenCos = Math.cos(ang).toFloat()
            val wlenSin = Math.sin(ang).toFloat()
            for (i in 0 until n step len) {
                var wCos = 1f
                var wSin = 0f
                val half = len shr 1
                for (k in 0 until half) {
                    val uReal = real[i + k]
                    val uImag = imag[i + k]
                    val vReal = real[i + k + half] * wCos - imag[i + k + half] * wSin
                    val vImag = real[i + k + half] * wSin + imag[i + k + half] * wCos

                    real[i + k] = uReal + vReal
                    imag[i + k] = uImag + vImag
                    real[i + k + half] = uReal - vReal
                    imag[i + k + half] = uImag - vImag

                    val nextCos = wCos * wlenCos - wSin * wlenSin
                    val nextSin = wCos * wlenSin + wSin * wlenCos
                    wCos = nextCos; wSin = nextSin
                }
            }
            len = len shl 1
        }
    }
}
