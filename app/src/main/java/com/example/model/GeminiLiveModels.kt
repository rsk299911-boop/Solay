package com.example.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BidiSetupMessage(
    @Json(name = "setup") val setup: BidiSetup
)

@JsonClass(generateAdapter = true)
data class BidiSetup(
    @Json(name = "model") val model: String,
    @Json(name = "generationConfig") val generationConfig: BidiGenerationConfig? = null,
    @Json(name = "systemInstruction") val systemInstruction: BidiContent? = null,
    @Json(name = "tools") val tools: List<BidiTool>? = null
)

@JsonClass(generateAdapter = true)
data class BidiGenerationConfig(
    @Json(name = "responseModalities") val responseModalities: List<String>? = null,
    @Json(name = "speechConfig") val speechConfig: BidiSpeechConfig? = null
)

@JsonClass(generateAdapter = true)
data class BidiSpeechConfig(
    @Json(name = "voiceConfig") val voiceConfig: BidiVoiceConfig
)

@JsonClass(generateAdapter = true)
data class BidiVoiceConfig(
    @Json(name = "prebuiltVoiceConfig") val prebuiltVoiceConfig: BidiPrebuiltVoiceConfig
)

@JsonClass(generateAdapter = true)
data class BidiPrebuiltVoiceConfig(
    @Json(name = "voiceName") val voiceName: String
)

@JsonClass(generateAdapter = true)
data class BidiTool(
    @Json(name = "functionDeclarations") val functionDeclarations: List<BidiFunctionDeclaration>? = null
)

@JsonClass(generateAdapter = true)
data class BidiFunctionDeclaration(
    @Json(name = "name") val name: String,
    @Json(name = "description") val description: String,
    @Json(name = "parameters") val parameters: Map<String, Any>? = null // Usually an object with type/properties, but Any with Moshi is tricky. We'll use Map<String, Any> and custom adapter or just basic structure.
)

@JsonClass(generateAdapter = true)
data class BidiRealtimeInputMessage(
    @Json(name = "realtimeInput") val realtimeInput: BidiRealtimeInput
)

@JsonClass(generateAdapter = true)
data class BidiRealtimeInput(
    @Json(name = "mediaChunks") val mediaChunks: List<BidiMediaChunk>
)

@JsonClass(generateAdapter = true)
data class BidiClientContentMessage(
    @Json(name = "clientContent") val clientContent: BidiClientContent
)

@JsonClass(generateAdapter = true)
data class BidiClientContent(
    @Json(name = "turns") val turns: List<BidiContent>,
    @Json(name = "turnComplete") val turnComplete: Boolean
)

@JsonClass(generateAdapter = true)
data class BidiContent(
    @Json(name = "parts") val parts: List<BidiPart>,
    @Json(name = "role") val role: String? = null
)

@JsonClass(generateAdapter = true)
data class BidiPart(
    @Json(name = "text") val text: String? = null,
    @Json(name = "inlineData") val inlineData: BidiMediaChunk? = null,
    @Json(name = "functionCall") val functionCall: BidiFunctionCall? = null,
    @Json(name = "functionResponse") val functionResponse: BidiFunctionResponse? = null
)

@JsonClass(generateAdapter = true)
data class BidiMediaChunk(
    @Json(name = "mimeType") val mimeType: String,
    @Json(name = "data") val data: String // base64
)

@JsonClass(generateAdapter = true)
data class BidiFunctionCall(
    @Json(name = "name") val name: String,
    @Json(name = "args") val args: Map<String, Any>? = null
)

@JsonClass(generateAdapter = true)
data class BidiFunctionResponse(
    @Json(name = "name") val name: String,
    @Json(name = "response") val response: Map<String, Any>
)

// Server messages
@JsonClass(generateAdapter = true)
data class BidiServerMessage(
    @Json(name = "serverContent") val serverContent: BidiServerContent? = null,
    @Json(name = "toolCall") val toolCall: BidiToolCall? = null
)

@JsonClass(generateAdapter = true)
data class BidiServerContent(
    @Json(name = "modelTurn") val modelTurn: BidiContent? = null,
    @Json(name = "interrupted") val interrupted: Boolean? = null,
    @Json(name = "turnComplete") val turnComplete: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class BidiToolCall(
    @Json(name = "functionCalls") val functionCalls: List<BidiFunctionCall>
)

@JsonClass(generateAdapter = true)
data class BidiToolResponseMessage(
    @Json(name = "toolResponse") val toolResponse: BidiToolResponse
)

@JsonClass(generateAdapter = true)
data class BidiToolResponse(
    @Json(name = "functionResponses") val functionResponses: List<BidiFunctionResponse>
)

