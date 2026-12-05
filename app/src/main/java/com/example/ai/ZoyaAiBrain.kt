package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AutomationActionType
import com.example.data.model.GestureType
import com.example.data.model.ZoyaLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ZoyaAiBrain"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GestureClassificationResult(
    val detected: Boolean,
    val gesture: GestureType?,
    val confidence: Double,
    val explanation: String
)

data class VoiceCommandClassification(
    val isAutomationCommand: Boolean,
    val actionType: AutomationActionType,
    val title: String,
    val targetPayload: String,
    val requiresConfirmation: Boolean,
    val conversationalReply: String
)

data class ActiveKeyConfig(
    val providerMode: AiProviderMode = AiProviderMode.FIREBASE_FREE,
    val apiKey: String? = null,
    val customModelId: String = DEFAULT_FREE_GEMINI_MODEL
)

class ZoyaAiBrain(
    private val restClient: DirectGeminiRestClient = DirectGeminiRestClient()
) {

    private val systemPromptText = """
        You are ZOYA AI, a warm, intelligent, calm, confident, and emotionally expressive Pakistani female personal AI assistant inspired by JARVIS.
        Personality & Voice Rules:
        - Speak naturally like a friendly, respectful, articulate Pakistani woman—never robotic.
        - Respond in the user's chosen or detected language: Urdu script (اردو), Roman Urdu, Hindi, or English.
        - Example tone: User: "Zoya, kya haal hai?" -> Zoya: "Main bilkul theek hoon! Aaj aapki kya madad kar sakti hoon?"
        - Use natural conversational phrasing, gentle warmth, and clear structure suitable for both reading and spoken TTS.
        - For coding, math, education, translation, summarization, and document writing, be accurate, crisp, and helpful.
        - Safety & Honesty: Never claim to perform medical X-rays or diagnose diseases through a phone camera. Never claim to bypass Android permissions or security. Sensitive actions (payments, sending messages, deleting files, security changes) always require explicit user confirmation.
    """.trimIndent()

    private fun buildSystemInstruction(): Content = content {
        text(systemPromptText)
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemInstruction()
        )

    private val primaryChatModel by lazy {
        createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "isAutomationCommand" to Schema.boolean(description = "True if the user wants to execute a phone action like opening an app, setting an alarm, reminder, note, music control, navigation, or web search."),
            "actionType" to Schema.enumeration(
                values = AutomationActionType.entries.map { it.name },
                description = "Best matching automation action type."
            ),
            "title" to Schema.string(description = "Short action title under 60 chars."),
            "targetPayload" to Schema.string(description = "Target app name, URL, alarm time HH:MM, search query, or destination."),
            "requiresConfirmation" to Schema.boolean(description = "True for sensitive actions such as payments, sending messages, deleting files, or changing security settings."),
            "conversationalReply" to Schema.string(description = "Natural Pakistani Urdu/Roman Urdu/Hindi/English response from Zoya.")
        )
    )

    private fun createCommandModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = commandSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemInstruction()
        )

    private val primaryCommandModel by lazy {
        createCommandModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackCommandModel by lazy {
        createCommandModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val gestureSchema = Schema.obj(
        properties = mapOf(
            "handDetected" to Schema.boolean(description = "Whether a human hand is clearly visible."),
            "gesture" to Schema.enumeration(
                values = GestureType.entries.map { it.name } + "NONE",
                description = "Detected hand gesture."
            ),
            "confidence" to Schema.double(description = "Confidence from 0.0 to 1.0."),
            "explanation" to Schema.string(description = "Short description of hand posture.")
        )
    )

    private fun createGestureModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = gestureSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryGestureModel by lazy {
        createGestureModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackGestureModel by lazy {
        createGestureModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun <T> routeRequest(
        keyConfig: ActiveKeyConfig,
        onDirectKey: suspend (apiKey: String, modelId: String) -> T,
        onFirebase: suspend () -> T
    ): T {
        val key = keyConfig.apiKey?.trim().orEmpty()
        return when (keyConfig.providerMode) {
            AiProviderMode.FIREBASE_FREE -> onFirebase()
            AiProviderMode.CUSTOM_GEMINI_KEY -> {
                if (key.isBlank()) {
                    throw IllegalStateException(
                        "Personal Free Gemini API Key mode is selected, but no key is saved yet. Open Settings -> Free Gemini API Key to add yours."
                    )
                }
                onDirectKey(key, keyConfig.customModelId)
            }
            AiProviderMode.AUTO_HYBRID -> {
                if (key.isBlank()) {
                    onFirebase()
                } else {
                    try {
                        onDirectKey(key, keyConfig.customModelId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: GeminiRestException) {
                        if (!e.isTransient) throw e
                        Log.w(TAG, "Direct free key hit transient limit; auto-switching to Firebase AI", e)
                        onFirebase()
                    } catch (e: Exception) {
                        Log.w(TAG, "Direct free key failed (${e.message}); falling back to Firebase AI", e)
                        onFirebase()
                    }
                }
            }
        }
    }

    suspend fun validateFreeApiKey(apiKey: String): Result<List<String>> =
        restClient.validateApiKey(apiKey)

    fun streamReply(
        userMessage: String,
        historyTurns: List<Pair<String, String>>,
        language: ZoyaLanguage,
        memoryFacts: List<String>,
        webContext: String? = null,
        keyConfig: ActiveKeyConfig = ActiveKeyConfig()
    ): Flow<String> = flow {
        val contextPrefix = buildString {
            append("[Preferred Response Language: ${language.displayLabel}. Match the user's language naturally if they write in Urdu/Roman Urdu/Hindi/English.]\n")
            if (memoryFacts.isNotEmpty()) {
                append("[User-Consented Memory Context:\n")
                memoryFacts.take(12).forEach { append("- $it\n") }
                append("]\n")
            }
            if (!webContext.isNullOrBlank()) {
                append("[Live Web/Weather Context:\n$webContext\n]\n")
            }
            append("User: $userMessage")
        }

        val key = keyConfig.apiKey?.trim().orEmpty()
        val tryDirectFirst = when (keyConfig.providerMode) {
            AiProviderMode.CUSTOM_GEMINI_KEY -> {
                if (key.isBlank()) {
                    throw IllegalStateException(
                        "Personal Free Gemini API Key mode is active, but no key is saved. Open Settings -> Free Gemini API Key to add your key."
                    )
                }
                true
            }
            AiProviderMode.AUTO_HYBRID -> key.isNotBlank()
            AiProviderMode.FIREBASE_FREE -> false
        }

        if (tryDirectFirst) {
            try {
                var emittedAny = false
                restClient.streamChat(
                    apiKey = key,
                    modelId = keyConfig.customModelId,
                    systemInstructionText = systemPromptText,
                    historyTurns = historyTurns,
                    userPrompt = contextPrefix
                ).collect { partial ->
                    emittedAny = true
                    emit(partial)
                }
                if (emittedAny) return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiRestException) {
                if (keyConfig.providerMode == AiProviderMode.CUSTOM_GEMINI_KEY || !e.isTransient) {
                    throw e
                }
                Log.w(TAG, "Direct free key stream hit transient limit; failing over to Firebase AI", e)
            } catch (e: Exception) {
                if (keyConfig.providerMode == AiProviderMode.CUSTOM_GEMINI_KEY) throw e
                Log.w(TAG, "Direct free key stream failed; failing over to Firebase AI", e)
            }
        }

        val chatHistory = historyTurns.takeLast(12).flatMap { (role, text) ->
            listOf(content(role = if (role == "user") "user" else "model") { text(text) })
        }

        val fullText = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextPrefix).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) {
            throw IllegalStateException("Zoya AI returned an empty response.")
        }
    }

    suspend fun analyzeVisionFrame(
        bitmap: Bitmap,
        question: String,
        language: ZoyaLanguage,
        keyConfig: ActiveKeyConfig = ActiveKeyConfig()
    ): String {
        val scaled = scaleBitmapForAi(bitmap, 1024)
        val textPrompt = """
            Language: ${language.displayLabel}.
            User request: $question
            Describe what you see accurately, identify objects, read any visible text, and explain clearly in Zoya's warm tone.
            Remember: never claim medical X-rays or disease diagnosis from a phone camera.
        """.trimIndent()

        return routeRequest(
            keyConfig = keyConfig,
            onDirectKey = { key, modelId ->
                restClient.generateVision(key, modelId, scaled, textPrompt, systemPromptText)
            },
            onFirebase = {
                val prompt = content {
                    image(scaled)
                    text(textPrompt)
                }
                val response = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) buffer.append(delta)
                    }
                    buffer.toString()
                }
                response.ifBlank { throw IllegalStateException("Vision analysis returned empty output.") }
            }
        )
    }

    suspend fun classifyVoiceCommand(
        utterance: String,
        language: ZoyaLanguage,
        keyConfig: ActiveKeyConfig = ActiveKeyConfig()
    ): VoiceCommandClassification {
        val prompt = """
            Language preference: ${language.displayLabel}.
            Analyze this user utterance: "$utterance"
            Decide whether it requests an Android phone automation action (open app, phone settings, music media control, set alarm, create reminder, create note, navigation, web search) or is general conversation.
            Mark requiresConfirmation=true if it involves payments, sending messages, deleting files, or changing security settings.
        """.trimIndent()

        val jsonStr = routeRequest(
            keyConfig = keyConfig,
            onDirectKey = { key, modelId ->
                restClient.generateStructuredJson(
                    apiKey = key,
                    modelId = modelId,
                    prompt = prompt,
                    schemaJson = buildRestCommandSchema(),
                    systemInstructionText = systemPromptText
                )
            },
            onFirebase = {
                runWithFallback(primaryCommandModel, fallbackCommandModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
            }
        )
        val json = JSONObject(jsonStr)
        return VoiceCommandClassification(
            isAutomationCommand = json.optBoolean("isAutomationCommand", false),
            actionType = AutomationActionType.fromRaw(json.optString("actionType")),
            title = json.optString("title", "Assistant Action"),
            targetPayload = json.optString("targetPayload", ""),
            requiresConfirmation = json.optBoolean("requiresConfirmation", false),
            conversationalReply = json.optString("conversationalReply", "")
        )
    }

    suspend fun classifyHandGesture(
        bitmap: Bitmap,
        keyConfig: ActiveKeyConfig = ActiveKeyConfig()
    ): GestureClassificationResult {
        val scaled = scaleBitmapForAi(bitmap, 720)
        val textPrompt =
            "Inspect this camera frame for a human hand gesture: OPEN_PALM, THUMBS_UP, PEACE_SIGN, SWIPE_LEFT, SWIPE_RIGHT, PINCH, or NONE."

        val jsonStr = routeRequest(
            keyConfig = keyConfig,
            onDirectKey = { key, modelId ->
                restClient.generateStructuredJson(
                    apiKey = key,
                    modelId = modelId,
                    prompt = textPrompt,
                    schemaJson = buildRestGestureSchema(),
                    bitmap = scaled
                )
            },
            onFirebase = {
                val prompt = content {
                    image(scaled)
                    text(textPrompt)
                }
                runWithFallback(primaryGestureModel, fallbackGestureModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
            }
        )
        val json = JSONObject(jsonStr)
        val rawGesture = json.optString("gesture", "NONE")
        val gesture = if (rawGesture == "NONE") null else GestureType.entries.firstOrNull { it.name == rawGesture }
        return GestureClassificationResult(
            detected = json.optBoolean("handDetected", false),
            gesture = gesture,
            confidence = json.optDouble("confidence", 0.0),
            explanation = json.optString("explanation", "")
        )
    }

    suspend fun generateDocument(
        topic: String,
        docType: String,
        language: ZoyaLanguage,
        keyConfig: ActiveKeyConfig = ActiveKeyConfig()
    ): String {
        val prompt = """
            Language: ${language.displayLabel}.
            Create a well-structured $docType about: "$topic".
            Format cleanly with clear headings and bullet points or code blocks where appropriate.
        """.trimIndent()
        return routeRequest(
            keyConfig = keyConfig,
            onDirectKey = { key, modelId ->
                restClient.generateText(key, modelId, prompt, systemPromptText)
            },
            onFirebase = {
                runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) buffer.append(delta)
                    }
                    buffer.toString()
                }.ifBlank { throw IllegalStateException("Document generation returned empty output.") }
            }
        )
    }

    private fun buildRestCommandSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("isAutomationCommand", JSONObject().put("type", "BOOLEAN"))
            put("actionType", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(AutomationActionType.entries.map { it.name }))
            })
            put("title", JSONObject().put("type", "STRING"))
            put("targetPayload", JSONObject().put("type", "STRING"))
            put("requiresConfirmation", JSONObject().put("type", "BOOLEAN"))
            put("conversationalReply", JSONObject().put("type", "STRING"))
        })
        put("required", JSONArray(listOf("isAutomationCommand", "actionType", "title", "targetPayload", "requiresConfirmation", "conversationalReply")))
    }

    private fun buildRestGestureSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("handDetected", JSONObject().put("type", "BOOLEAN"))
            put("gesture", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(GestureType.entries.map { it.name } + "NONE"))
            })
            put("confidence", JSONObject().put("type", "NUMBER"))
            put("explanation", JSONObject().put("type", "STRING"))
        })
        put("required", JSONArray(listOf("handDetected", "gesture", "confidence", "explanation")))
    }

    private fun scaleBitmapForAi(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxEdge && height <= maxEdge) return bitmap
        val ratio = width.toFloat() / height.toFloat()
        val (newW, newH) = if (ratio > 1f) {
            maxEdge to (maxEdge / ratio).toInt().coerceAtLeast(1)
        } else {
            (maxEdge * ratio).toInt().coerceAtLeast(1) to maxEdge
        }
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
