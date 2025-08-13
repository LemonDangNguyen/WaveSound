package com.example.wavesound.domain.model

data class SplitSpectrum(
    val vocal: FloatArray,       // size = barsPerHalf
    val instrument: FloatArray   // size = barsPerHalf
)
