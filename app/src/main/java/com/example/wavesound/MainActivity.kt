package com.example.wavesound

import android.Manifest
import android.content.pm.PackageManager
import android.media.*
import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.sqrt

class MainActivity : AppCompatActivity() {
    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private var recordingThread: Thread? = null
    private lateinit var visualizer: CircularVisualizerView
    private val PERMISSION_CODE = 1001
    private var previousBuffer: ByteArray? = null
    private val smoothingFactor = 0.3f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        visualizer = findViewById(R.id.visualizer)
        findViewById<Button>(R.id.btnStart).setOnClickListener { startListening() }
        findViewById<Button>(R.id.btnStop).setOnClickListener { stopListening() }
        requestAudioPermission()
    }

    private fun requestAudioPermission() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION_CODE
            )
        }
    }

    private fun startListening() {
        if (isRecording) return

        val sampleRate = 44100
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ) * 2  // Tăng buffer size để có độ phân giải tốt hơn

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            requestAudioPermission()
            return
        }

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            return
        }

        audioRecord?.startRecording()
        isRecording = true

        recordingThread = Thread {
            val buffer = ByteArray(bufferSize)
            while (isRecording) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    val amplitude = calculateAmplitude(buffer, read)
                    runOnUiThread {
                        if (amplitude > 500) {  // Giảm threshold để nhạy hơn
                            // Áp dụng smoothing để cột sóng mượt hơn
                            val smoothedBuffer = applySmoothingFilter(buffer)
                            val finalBuffer = applyTemporalSmoothing(smoothedBuffer)
                            visualizer.updateFFT(finalBuffer)
                        } else {
                            // Fade out thay vì tắt ngay
                            val fadeBuffer = applyFadeOut()
                            visualizer.updateFFT(fadeBuffer)
                        }
                    }
                }
            }
        }
        recordingThread?.start()
    }

    private fun stopListening() {
        isRecording = false
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        recordingThread = null
        previousBuffer = null
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }

    private fun calculateAmplitude(buffer: ByteArray, read: Int): Int {
        var sum = 0.0
        var i = 0
        while (i < read - 1) {
            val s = (buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xff)
            sum += s * s
            i += 2
        }
        return sqrt(sum / (read / 2)).toInt()
    }

    // Bộ lọc làm mượt không gian
    private fun applySmoothingFilter(buffer: ByteArray): ByteArray {
        val smoothed = ByteArray(buffer.size)
        for (i in 2 until buffer.size - 2) {
            smoothed[i] = ((buffer[i-2] + buffer[i-1] * 2 + buffer[i] * 3 +
                    buffer[i+1] * 2 + buffer[i+2]) / 9).toByte()
        }
        // Xử lý các điểm biên
        smoothed[0] = buffer[0]
        smoothed[1] = ((buffer[0] + buffer[1] + buffer[2]) / 3).toByte()
        smoothed[buffer.size - 2] = ((buffer[buffer.size - 3] + buffer[buffer.size - 2] +
                buffer[buffer.size - 1]) / 3).toByte()
        smoothed[buffer.size - 1] = buffer[buffer.size - 1]
        return smoothed
    }

    // Làm mượt theo thời gian
    private fun applyTemporalSmoothing(currentBuffer: ByteArray): ByteArray {
        val previous = previousBuffer
        if (previous == null || previous.size != currentBuffer.size) {
            previousBuffer = currentBuffer.copyOf()
            return currentBuffer
        }

        val smoothed = ByteArray(currentBuffer.size)
        for (i in currentBuffer.indices) {
            val current = currentBuffer[i].toInt() and 0xFF
            val prev = previous[i].toInt() and 0xFF
            smoothed[i] = (prev * smoothingFactor + current * (1 - smoothingFactor)).toInt().toByte()
        }

        previousBuffer = smoothed.copyOf()
        return smoothed
    }

    // Hiệu ứng fade out
    private fun applyFadeOut(): ByteArray {
        val previous = previousBuffer ?: return ByteArray(1024) { 0 }
        val faded = ByteArray(previous.size)
        for (i in previous.indices) {
            val value = previous[i].toInt() and 0xFF
            faded[i] = (value * 0.7f).toInt().toByte()  // Giảm 30% mỗi frame
        }
        previousBuffer = faded
        return faded
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted
            }
        }
    }
}
