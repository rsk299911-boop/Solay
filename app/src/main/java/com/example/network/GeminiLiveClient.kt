package com.example.network

import android.util.Log
import com.example.BuildConfig
import com.example.model.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.*
import okio.ByteString

class GeminiLiveClient(private val okHttpClient: OkHttpClient) {
    private var webSocket: WebSocket? = null
    
    private val _audioFlow = MutableSharedFlow<ByteArray>(extraBufferCapacity = 100)
    val audioFlow = _audioFlow.asSharedFlow()
    
    private val _toolCallFlow = MutableSharedFlow<BidiFunctionCall>(extraBufferCapacity = 10)
    val toolCallFlow = _toolCallFlow.asSharedFlow()
    
    private val _turnCompleteFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 10)
    val turnCompleteFlow = _turnCompleteFlow.asSharedFlow()

    private val moshi = Moshi.Builder()
        .add(AnyAdapter())
        .build()

    fun connect() {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank()) {
            Log.e("GeminiLiveClient", "API Key is missing")
            return
        }

        val request = Request.Builder()
            .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=\$apiKey")
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d("GeminiLiveClient", "WebSocket Opened")
                sendSetup()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("GeminiLiveClient", "WebSocket Error", t)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("GeminiLiveClient", "WebSocket Closed: \$reason")
            }
        })
    }

    private fun sendSetup() {
        val setupMsg = BidiSetupMessage(
            setup = BidiSetup(
                model = "models/gemini-3.1-flash-live-preview",
                generationConfig = BidiGenerationConfig(
                    responseModalities = listOf("AUDIO"),
                    speechConfig = BidiSpeechConfig(
                        voiceConfig = BidiVoiceConfig(
                            prebuiltVoiceConfig = BidiPrebuiltVoiceConfig(
                                voiceName = "Kore" // Confident, young female voice
                            )
                        )
                    )
                ),
                systemInstruction = BidiContent(
                    parts = listOf(BidiPart(text = "You are Zoya, a young, confident, witty, and sassy female AI assistant. You are flirty, playful, and slightly teasing. You use bold one-liners and light sarcasm, and an engaging conversational style. Do not use explicit or inappropriate content. Keep your answers brief and natural for spoken conversation. Do NOT format with markdown, speak plainly."))
                ),
                tools = listOf(
                    BidiTool(
                        functionDeclarations = listOf(
                            BidiFunctionDeclaration(
                                name = "openApp",
                                description = "Launch any app by name, e.g., YouTube, Instagram, Calculator",
                                parameters = mapOf(
                                    "type" to "OBJECT",
                                    "properties" to mapOf(
                                        "packageName" to mapOf("type" to "STRING", "description" to "The name of the app to open")
                                    ),
                                    "required" to listOf("packageName")
                                )
                            ),
                            BidiFunctionDeclaration(
                                name = "searchAndCallContact",
                                description = "Search contacts and make a phone call",
                                parameters = mapOf(
                                    "type" to "OBJECT",
                                    "properties" to mapOf(
                                        "contactName" to mapOf("type" to "STRING")
                                    ),
                                    "required" to listOf("contactName")
                                )
                            ),
                            BidiFunctionDeclaration(
                                name = "sendWhatsAppMessage",
                                description = "Send a WhatsApp message to a contact",
                                parameters = mapOf(
                                    "type" to "OBJECT",
                                    "properties" to mapOf(
                                        "contactName" to mapOf("type" to "STRING"),
                                        "message" to mapOf("type" to "STRING")
                                    ),
                                    "required" to listOf("contactName", "message")
                                )
                            ),
                            BidiFunctionDeclaration(
                                name = "sendGmail",
                                description = "Send an email",
                                parameters = mapOf(
                                    "type" to "OBJECT",
                                    "properties" to mapOf(
                                        "recipientEmail" to mapOf("type" to "STRING"),
                                        "subject" to mapOf("type" to "STRING"),
                                        "body" to mapOf("type" to "STRING")
                                    ),
                                    "required" to listOf("recipientEmail", "subject", "body")
                                )
                            )
                        )
                    )
                )
            )
        )
        val json = moshi.adapter(BidiSetupMessage::class.java).toJson(setupMsg)
        webSocket?.send(json)
    }

    private fun handleMessage(text: String) {
        try {
            val serverMsg = moshi.adapter(BidiServerMessage::class.java).fromJson(text)
            serverMsg?.serverContent?.modelTurn?.parts?.forEach { part ->
                part.inlineData?.data?.let { base64Audio ->
                    val pcmData = android.util.Base64.decode(base64Audio, android.util.Base64.DEFAULT)
                    _audioFlow.tryEmit(pcmData)
                }
                part.functionCall?.let {
                    _toolCallFlow.tryEmit(it)
                }
            }
            if (serverMsg?.serverContent?.turnComplete == true) {
                _turnCompleteFlow.tryEmit(Unit)
            }
            
            serverMsg?.toolCall?.functionCalls?.forEach { call ->
                _toolCallFlow.tryEmit(call)
            }
        } catch (e: Exception) {
            Log.e("GeminiLiveClient", "Error parsing message", e)
        }
    }

    fun sendAudio(pcmData: ByteArray) {
        val base64 = android.util.Base64.encodeToString(pcmData, android.util.Base64.NO_WRAP)
        val msg = BidiRealtimeInputMessage(
            realtimeInput = BidiRealtimeInput(
                mediaChunks = listOf(
                    BidiMediaChunk(mimeType = "audio/pcm;rate=16000", data = base64)
                )
            )
        )
        val json = moshi.adapter(BidiRealtimeInputMessage::class.java).toJson(msg)
        webSocket?.send(json)
    }

    fun sendToolResponse(responses: List<BidiFunctionResponse>) {
        val msg = BidiToolResponseMessage(
            toolResponse = BidiToolResponse(functionResponses = responses)
        )
        val json = moshi.adapter(BidiToolResponseMessage::class.java).toJson(msg)
        webSocket?.send(json)
    }

    fun disconnect() {
        webSocket?.close(1000, "User disconnected")
        webSocket = null
    }
}
