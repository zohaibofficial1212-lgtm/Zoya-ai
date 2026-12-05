package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val REST_TAG = "DirectGeminiRest"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class GeminiRestException(
    val httpCode: Int,
    override val message: String,
    val isTransient: Boolean
) : Exception(message)

class DirectGeminiRestClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun validateApiKey(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please paste your Gemini API key first."))
        }
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/models?key=$cleanKey")
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(response.code, body))
                }
                val json = JSONObject(body)
                val modelsArray = json.optJSONArray("models") ?: JSONArray()
                val supported = mutableListOf<String>()
                for (i in 0 until modelsArray.length()) {
                    val m = modelsArray.optJSONObject(i) ?: continue
                    val fullName = m.optString("name")
                    val shortName = fullName.removePrefix("models/")
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    val supportsGen = (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                    if (supportsGen && shortName.contains("gemini", ignoreCase = true) &&
                        !shortName.contains("1.0") && !shortName.contains("1.5") && !shortName.contains("2.0")
                    ) {
                        supported.add(shortName)
                    }
                }
                val prioritized = prioritizeFreeModels(supported)
                Result.success(prioritized.ifEmpty { DEFAULT_FREE_GEMINI_MODELS })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(REST_TAG, "Key validation error", e)
            Result.failure(e)
        }
    }

    fun streamChat(
        apiKey: String,
        modelId: String,
        systemInstructionText: String,
        historyTurns: List<Pair<String, String>>,
        userPrompt: String
    ): Flow<String> = flow {
        val cleanModel = modelId.removePrefix("models/").ifBlank { DEFAULT_FREE_GEMINI_MODEL }
        val payload = buildChatPayload(systemInstructionText, historyTurns, userPrompt)
        val modelsToTry = listOf(cleanModel, FALLBACK_FREE_GEMINI_MODEL).distinct()

        var lastError: Exception? = null
        for ((idx, model) in modelsToTry.withIndex()) {
            try {
                val url = "$GEMINI_BASE_URL/models/$model:streamGenerateContent?alt=sse&key=${apiKey.trim()}"
                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                val buffer = StringBuilder()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        throw mapHttpError(response.code, errBody)
                    }
                    val source = response.body?.source()
                        ?: throw GeminiRestException(500, "Empty response stream from Gemini API.", true)

                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val jsonLine = line.removePrefix("data:").trim()
                        if (jsonLine.isBlank() || jsonLine == "[DONE]") continue
                        val chunkText = extractTextFromResponseJson(jsonLine)
                        if (chunkText.isNotEmpty()) {
                            buffer.append(chunkText)
                            emit(buffer.toString())
                        }
                    }
                }
                if (buffer.isBlank()) {
                    throw GeminiRestException(500, "Gemini returned an empty response.", false)
                }
                return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiRestException) {
                lastError = e
                if (!e.isTransient || idx == modelsToTry.lastIndex) throw e
                Log.w(REST_TAG, "Transient REST error on $model (${e.httpCode}), failing over", e)
            } catch (e: Exception) {
                lastError = e
                if (idx == modelsToTry.lastIndex) throw e
            }
        }
        throw (lastError ?: IllegalStateException("Gemini API request failed."))
    }.flowOn(Dispatchers.IO)

    suspend fun generateVision(
        apiKey: String,
        modelId: String,
        bitmap: Bitmap,
        prompt: String,
        systemInstructionText: String
    ): String = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    put(JSONObject().put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", b64)
                    }))
                    put(JSONObject().put("text", prompt))
                })
            }))
        }

        executeUnaryWithFallback(apiKey, modelId, bodyJson)
    }

    suspend fun generateStructuredJson(
        apiKey: String,
        modelId: String,
        prompt: String,
        schemaJson: JSONObject,
        systemInstructionText: String? = null,
        bitmap: Bitmap? = null
    ): String = withContext(Dispatchers.IO) {
        val parts = JSONArray()
        if (bitmap != null) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            parts.put(JSONObject().put("inlineData", JSONObject().apply {
                put("mimeType", "image/jpeg")
                put("data", b64)
            }))
        }
        parts.put(JSONObject().put("text", prompt))

        val bodyJson = JSONObject().apply {
            if (!systemInstructionText.isNullOrBlank()) {
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
                })
            }
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schemaJson)
                put("maxOutputTokens", 2048)
            })
        }

        executeUnaryWithFallback(apiKey, modelId, bodyJson)
    }

    suspend fun generateText(
        apiKey: String,
        modelId: String,
        prompt: String,
        systemInstructionText: String
    ): String = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
        }
        executeUnaryWithFallback(apiKey, modelId, bodyJson)
    }

    private fun executeUnaryWithFallback(
        apiKey: String,
        modelId: String,
        bodyJson: JSONObject
    ): String {
        val cleanModel = modelId.removePrefix("models/").ifBlank { DEFAULT_FREE_GEMINI_MODEL }
        val modelsToTry = listOf(cleanModel, FALLBACK_FREE_GEMINI_MODEL).distinct()
        var lastError: Exception? = null
        for ((idx, model) in modelsToTry.withIndex()) {
            try {
                val url = "$GEMINI_BASE_URL/models/$model:generateContent?key=${apiKey.trim()}"
                val request = Request.Builder()
                    .url(url)
                    .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { response ->
                    val respBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw mapHttpError(response.code, respBody)
                    }
                    val text = extractTextFromResponseJson(respBody)
                    if (text.isBlank()) {
                        throw GeminiRestException(500, "Gemini returned empty text.", false)
                    }
                    return text
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiRestException) {
                lastError = e
                if (!e.isTransient || idx == modelsToTry.lastIndex) throw e
            } catch (e: Exception) {
                lastError = e
                if (idx == modelsToTry.lastIndex) throw e
            }
        }
        throw (lastError ?: IllegalStateException("Gemini API request failed."))
    }

    private fun buildChatPayload(
        systemInstructionText: String,
        historyTurns: List<Pair<String, String>>,
        userPrompt: String
    ): JSONObject {
        val contents = JSONArray()
        historyTurns.takeLast(12).forEach { (role, text) ->
            if (text.isNotBlank()) {
                contents.put(JSONObject().apply {
                    put("role", if (role == "user") "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                })
            }
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
        })
        return JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
            })
            put("contents", contents)
        }
    }

    private fun extractTextFromResponseJson(jsonStr: String): String {
        val obj = JSONObject(jsonStr)
        val candidates = obj.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val content = first.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val t = part.optString("text", "")
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString()
    }

    private fun mapHttpError(code: Int, rawBody: String): GeminiRestException {
        val apiMsg = try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val cleanDetail = apiMsg.ifBlank { "HTTP $code" }
        return when (code) {
            400, 401, 403 -> GeminiRestException(
                code,
                "Gemini API Key rejected ($code): $cleanDetail. Check your key in Settings -> Free Gemini API Key.",
                isTransient = false
            )
            429 -> GeminiRestException(
                code,
                "Free-tier Gemini API rate/quota limit reached (429): $cleanDetail",
                isTransient = true
            )
            408, 500, 502, 503, 504 -> GeminiRestException(
                code,
                "Gemini API temporarily busy ($code): $cleanDetail",
                isTransient = true
            )
            else -> GeminiRestException(code, "Gemini API error ($code): $cleanDetail", isTransient = false)
        }
    }

    private fun prioritizeFreeModels(models: List<String>): List<String> {
        val preferredOrder = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-3-flash-preview",
            "gemini-3.5-flash-lite"
        )
        val sorted = mutableListOf<String>()
        preferredOrder.forEach { pref ->
            models.firstOrNull { it.equals(pref, ignoreCase = true) }?.let { sorted.add(it) }
        }
        models.filterNot { it in sorted }.sorted().forEach { sorted.add(it) }
        return sorted.take(12)
    }
}
