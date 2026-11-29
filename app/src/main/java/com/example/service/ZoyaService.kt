package com.example.service

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.media.*
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.network.GeminiLiveClient
import com.example.tools.ToolExecutionEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.example.R
import com.example.model.BidiFunctionResponse
import kotlinx.coroutines.flow.collectLatest

enum class ZoyaState {
    IDLE, LISTENING, THINKING, SPEAKING, ERROR
}

class ZoyaService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var liveClient: GeminiLiveClient
    private lateinit var toolEngine: ToolExecutionEngine
    
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var isRecording = false
    private var isAwake = false

    companion object {
        const val CHANNEL_ID = "ZoyaServiceChannel"
        const val NOTIFICATION_ID = 101
        
        private val _zoyaState = MutableStateFlow(ZoyaState.IDLE)
        val zoyaState = _zoyaState.asStateFlow()
        
        private val _micAmplitude = MutableStateFlow(0f)
        val micAmplitude = _micAmplitude.asStateFlow()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Zoya is waiting for wake-word 'Zoya'"))
        
        val okHttpClient = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS) // No timeout for WebSockets
            .build()
            
        liveClient = GeminiLiveClient(okHttpClient)
        toolEngine = ToolExecutionEngine(this)
        
        setupAudio()
        startBackgroundListening()
        
        // Handle incoming audio
        serviceScope.launch {
            liveClient.audioFlow.collect { pcmData ->
                _zoyaState.value = ZoyaState.SPEAKING
                if (audioTrack?.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack?.play()
                }
                audioTrack?.write(pcmData, 0, pcmData.size)
            }
        }
        
        // Turn complete means Zoya stopped speaking/processing
        serviceScope.launch {
            liveClient.turnCompleteFlow.collect {
                if (_zoyaState.value == ZoyaState.SPEAKING || _zoyaState.value == ZoyaState.THINKING) {
                    _zoyaState.value = ZoyaState.LISTENING
                }
            }
        }
        
        // Handle incoming tool calls
        serviceScope.launch {
            liveClient.toolCallFlow.collectLatest { call ->
                val result = toolEngine.executeTool(call.name, call.args)
                val response = BidiFunctionResponse(
                    name = call.name,
                    response = mapOf("result" to result)
                )
                liveClient.sendToolResponse(listOf(response))
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Zoya Background Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Zoya Assistant")
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, createNotification(text))
    }

    @SuppressLint("MissingPermission")
    private fun setupAudio() {
        val sampleRate = 16000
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

        val trackSampleRate = 24000
        val trackBufferSize = AudioTrack.getMinBufferSize(
            trackSampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(trackSampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(trackBufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun startBackgroundListening() {
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) return
        
        audioRecord?.startRecording()
        isRecording = true
        _zoyaState.value = ZoyaState.IDLE

        serviceScope.launch(Dispatchers.IO) {
            val buffer = ByteArray(1024)
            var consecutiveLoudFrames = 0
            
            while (isRecording && isActive) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    val amplitude = calculateAmplitude(buffer, read)
                    _micAmplitude.value = amplitude
                    
                    if (!isAwake) {
                        // Simulated Wake-Word Detection (Loud noise threshold for 3 consecutive frames)
                        if (amplitude > 800) {
                            consecutiveLoudFrames++
                            if (consecutiveLoudFrames > 3) {
                                // WAKE WORD DETECTED!
                                isAwake = true
                                _zoyaState.value = ZoyaState.LISTENING
                                updateNotification("Zoya is actively listening")
                                liveClient.connect()
                            }
                        } else {
                            consecutiveLoudFrames = 0
                        }
                    } else {
                        // Forward to Gemini
                        liveClient.sendAudio(buffer.copyOfRange(0, read))
                        
                        // Interrupt handling
                        if (amplitude > 800 && _zoyaState.value == ZoyaState.SPEAKING) {
                            audioTrack?.pause()
                            audioTrack?.flush()
                            _zoyaState.value = ZoyaState.LISTENING
                        }
                    }
                }
            }
        }
    }
    
    private fun calculateAmplitude(buffer: ByteArray, read: Int): Float {
        var sum = 0f
        for (i in 0 until read step 2) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val shortSample = sample.toShort()
            sum += Math.abs(shortSample.toInt())
        }
        return sum / (read / 2)
    }

    override fun onDestroy() {
        super.onDestroy()
        isRecording = false
        audioRecord?.stop()
        audioRecord?.release()
        audioTrack?.stop()
        audioTrack?.release()
        liveClient.disconnect()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
