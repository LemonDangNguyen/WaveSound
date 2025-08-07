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

class MainActivity : AppCompatActivity() {
    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private var recordingThread: Thread? = null
    private lateinit var visualizer: CircularVisualizerView
    private val PERMISSION_CODE = 1001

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
        )
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        audioRecord?.startRecording()
        isRecording = true
        recordingThread = Thread {
            val buffer = ByteArray(bufferSize)
            while (isRecording) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    val amplitude = calculateAmplitude(buffer, read)
                    runOnUiThread {
                        if (amplitude > 1000) {
                            visualizer.updateFFT(buffer)
                        } else {
                            visualizer.updateFFT(ByteArray(buffer.size) { 0 })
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
        return Math.sqrt(sum / (read / 2)).toInt()
    }
}
