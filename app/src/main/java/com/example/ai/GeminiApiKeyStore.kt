package com.example.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "GeminiApiKeyStore"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "zoya_gemini_api_aes_key"
private const val TRANSFORMATION = "AES/GCM/NoPadding"

private val Context.geminiKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "zoya_gemini_api_config"
)

enum class AiProviderMode(
    val title: String,
    val badgeLabel: String,
    val description: String
) {
    FIREBASE_FREE(
        title = "Firebase AI (No Key)",
        badgeLabel = "GEMINI LIVE",
        description = "Built-in keyless Gemini 4 Hydrogen via Firebase App Check (free tier)."
    ),
    CUSTOM_GEMINI_KEY(
        title = "My Free API Key",
        badgeLabel = "FREE KEY • LIVE",
        description = "Uses your personal Google AI Studio Gemini API key stored encrypted on device."
    ),
    AUTO_HYBRID(
        title = "Smart Auto Hybrid",
        badgeLabel = "HYBRID • LIVE",
        description = "Uses your free Gemini API key first, then fails over to Firebase AI automatically."
    );

    companion object {
        fun fromRaw(raw: String?): AiProviderMode =
            entries.firstOrNull { it.name == raw } ?: FIREBASE_FREE
    }
}

data class GeminiApiKeyState(
    val providerMode: AiProviderMode = AiProviderMode.FIREBASE_FREE,
    val customModelId: String = DEFAULT_FREE_GEMINI_MODEL,
    val hasSavedKey: Boolean = false,
    val maskedKey: String = "",
    val discoveredModels: List<String> = DEFAULT_FREE_GEMINI_MODELS,
    val lastValidatedMillis: Long = 0L
)

const val DEFAULT_FREE_GEMINI_MODEL = "gemini-2.5-flash"
const val FALLBACK_FREE_GEMINI_MODEL = "gemini-2.5-flash-lite"

val DEFAULT_FREE_GEMINI_MODELS = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite"
)

class GeminiApiKeyStore(private val context: Context) {

    private object Keys {
        val PROVIDER_MODE = stringPreferencesKey("provider_mode")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model_id")
        val ENCRYPTED_KEY = stringPreferencesKey("encrypted_gemini_key")
        val KEY_IV = stringPreferencesKey("encrypted_gemini_iv")
        val MASKED_KEY = stringPreferencesKey("masked_gemini_key")
        val DISCOVERED_MODELS = stringPreferencesKey("discovered_models_csv")
        val LAST_VALIDATED_AT = longPreferencesKey("last_validated_at")
    }

    val state: Flow<GeminiApiKeyState> = context.geminiKeyDataStore.data.map { prefs ->
        val encrypted = prefs[Keys.ENCRYPTED_KEY].orEmpty()
        val csv = prefs[Keys.DISCOVERED_MODELS].orEmpty()
        val models = csv.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { DEFAULT_FREE_GEMINI_MODELS }
        GeminiApiKeyState(
            providerMode = AiProviderMode.fromRaw(prefs[Keys.PROVIDER_MODE]),
            customModelId = prefs[Keys.CUSTOM_MODEL]?.takeIf { it.isNotBlank() } ?: DEFAULT_FREE_GEMINI_MODEL,
            hasSavedKey = encrypted.isNotBlank(),
            maskedKey = prefs[Keys.MASKED_KEY].orEmpty(),
            discoveredModels = models,
            lastValidatedMillis = prefs[Keys.LAST_VALIDATED_AT] ?: 0L
        )
    }

    suspend fun getDecryptedApiKey(): String? {
        val prefs = context.geminiKeyDataStore.data.first()
        val encB64 = prefs[Keys.ENCRYPTED_KEY].orEmpty()
        val ivB64 = prefs[Keys.KEY_IV].orEmpty()
        if (encB64.isBlank() || ivB64.isBlank()) return null
        return decrypt(encB64, ivB64)
    }

    suspend fun saveApiKey(
        rawKey: String,
        discoveredModels: List<String> = DEFAULT_FREE_GEMINI_MODELS,
        switchToCustomIfFirebase: Boolean = true
    ) {
        val clean = rawKey.trim()
        require(clean.isNotEmpty()) { "Gemini API key cannot be empty." }
        val (encB64, ivB64) = encrypt(clean)
        val masked = maskKey(clean)
        val modelsCsv = discoveredModels.ifEmpty { DEFAULT_FREE_GEMINI_MODELS }.distinct().joinToString(",")
        context.geminiKeyDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_KEY] = encB64
            prefs[Keys.KEY_IV] = ivB64
            prefs[Keys.MASKED_KEY] = masked
            prefs[Keys.DISCOVERED_MODELS] = modelsCsv
            prefs[Keys.LAST_VALIDATED_AT] = System.currentTimeMillis()
            if (switchToCustomIfFirebase && AiProviderMode.fromRaw(prefs[Keys.PROVIDER_MODE]) == AiProviderMode.FIREBASE_FREE) {
                prefs[Keys.PROVIDER_MODE] = AiProviderMode.AUTO_HYBRID.name
            }
            val currentModel = prefs[Keys.CUSTOM_MODEL].orEmpty()
            if (currentModel.isBlank() || (discoveredModels.isNotEmpty() && currentModel !in discoveredModels)) {
                prefs[Keys.CUSTOM_MODEL] = discoveredModels.firstOrNull() ?: DEFAULT_FREE_GEMINI_MODEL
            }
        }
    }

    suspend fun clearApiKey() {
        context.geminiKeyDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_KEY)
            prefs.remove(Keys.KEY_IV)
            prefs.remove(Keys.MASKED_KEY)
            prefs.remove(Keys.LAST_VALIDATED_AT)
            prefs[Keys.DISCOVERED_MODELS] = DEFAULT_FREE_GEMINI_MODELS.joinToString(",")
            if (AiProviderMode.fromRaw(prefs[Keys.PROVIDER_MODE]) == AiProviderMode.CUSTOM_GEMINI_KEY) {
                prefs[Keys.PROVIDER_MODE] = AiProviderMode.FIREBASE_FREE.name
            }
        }
    }

    suspend fun setProviderMode(mode: AiProviderMode) {
        context.geminiKeyDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_MODE] = mode.name
        }
    }

    suspend fun setCustomModelId(modelId: String) {
        val clean = modelId.trim().removePrefix("models/")
        if (clean.isBlank()) return
        context.geminiKeyDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_MODEL] = clean
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): Pair<String, String> {
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encryptedBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val encB64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        return encB64 to ivB64
    }

    private fun decrypt(encB64: String, ivB64: String): String? {
        return try {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            val plain = cipher.doFinal(Base64.decode(encB64, Base64.NO_WRAP))
            String(plain, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt stored Gemini API key", e)
            null
        }
    }

    companion object {
        fun maskKey(raw: String): String {
            val clean = raw.trim()
            if (clean.length <= 8) return "••••${clean.takeLast(2)}"
            return "${clean.take(4)}••••••••${clean.takeLast(4)}"
        }
    }
}
