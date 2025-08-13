package com.example.wavesound.data.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.*
import androidx.core.app.ActivityCompat
import com.example.wavesound.data.dsp.SpectrumProcessor
import com.example.wavesound.domain.model.SplitSpectrum
import kotlinx.coroutines.*

class AudioRepository(
    private val context: Context,
    private val sampleRate: Int = 44100,
    private val n: Int = 2048,
    private val barsPerHalf: Int = 128
) {
    private var audioRecord: AudioRecord? = null
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)
    private val processor = SpectrumProcessor(sampleRate, n, barsPerHalf)

    private val _spectrum = kotlinx.coroutines.flow.MutableStateFlow<SplitSpectrum?>(null)
    val spectrum: kotlinx.coroutines.flow.StateFlow<SplitSpectrum?> = _spectrum

    fun start() {
        if (job?.isActive == true) return
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) return

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = kotlin.math.max(minBuffer, n * 2)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) return

        processor.resetNoise() // reset noise floor khi bắt đầu
        audioRecord?.startRecording()

        job = scope.launch {
            val readBuf = ByteArray(n * 2)
            val frame = ShortArray(n)
            while (isActive) {
                val read = audioRecord?.read(readBuf, 0, readBuf.size) ?: 0
                if (read <= 0) continue

                var si = 0; var fi = 0
                while (si + 1 < read && fi < n) {
                    val s = ((readBuf[si + 1].toInt() shl 8) or (readBuf[si].toInt() and 0xFF)).toShort()
                    frame[fi++] = s; si += 2
                }
                while (fi < n) frame[fi++] = 0

                val split = processor.computeSplitSpectrum(frame)
                _spectrum.value = split
            }
        }
    }

    suspend fun stop() {
        job?.cancelAndJoin()
        job = null
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
    }
}
