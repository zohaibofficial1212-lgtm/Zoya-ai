package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.model.ZoyaLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceOption(
    val id: String,
    val displayName: String,
    val localeTag: String,
    val isFemaleHint: Boolean,
    val isOfflineReady: Boolean,
    val qualityScore: Int
)

class ZoyaVoiceEngine(context: Context) {
    private val appContext = context.applicationContext

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isTtsReady = false

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _hasUrduVoicePack = MutableStateFlow(false)
    val hasUrduVoicePack: StateFlow<Boolean> = _hasUrduVoicePack.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _waveformLevel = MutableStateFlow(0f)
    val waveformLevel: StateFlow<Float> = _waveformLevel.asStateFlow()

    private val _sttAvailable = MutableStateFlow(SpeechRecognizer.isRecognitionAvailable(appContext))
    val sttAvailable: StateFlow<Boolean> = _sttAvailable.asStateFlow()

    private val _voiceStatusMessage = MutableStateFlow("Initializing Zoya Voice Engine...")
    val voiceStatusMessage: StateFlow<String> = _voiceStatusMessage.asStateFlow()

    private var currentSpeed: Float = 1.0f
    private var currentPitch: Float = 1.06f
    private var selectedVoiceId: String = ""
    private var continuousModeCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                setupTtsListener()
                refreshVoices()
            } else {
                _voiceStatusMessage.value = "Android TTS engine unavailable on this device."
            }
        }
    }

    private fun setupTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                _waveformLevel.value = 0.65f
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId?.endsWith("_end") == true) {
                    _isSpeaking.value = false
                    _waveformLevel.value = 0f
                    continuousModeCallback?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                _waveformLevel.value = 0f
            }
        })
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val voices = try {
            engine.voices?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val relevant = voices.filter { v ->
            val lang = v.locale.language.lowercase(Locale.ROOT)
            lang in setOf("ur", "hi", "en")
        }.map { v ->
            val nameLower = v.name.lowercase(Locale.ROOT)
            val localeTag = v.locale.toLanguageTag()
            val isFemale = containsFemaleHint(nameLower)
            val isUrduPk = localeTag.equals("ur-PK", ignoreCase = true)
            val isUrdu = v.locale.language.equals("ur", ignoreCase = true)
            val qualityBonus = v.quality / 100
            val score = (if (isUrduPk) 40 else if (isUrdu) 30 else if (v.locale.language == "hi") 20 else 10) +
                (if (isFemale) 15 else 0) +
                (if (!v.isNetworkConnectionRequired) 4 else 0) +
                qualityBonus

            val friendlyLabel = buildString {
                append(v.locale.displayLanguage)
                if (v.locale.country.isNotBlank()) append(" (${v.locale.country})")
                if (isFemale) append(" • Female")
                if (!v.isNetworkConnectionRequired) append(" • Offline")
            }

            VoiceOption(
                id = v.name,
                displayName = friendlyLabel,
                localeTag = localeTag,
                isFemaleHint = isFemale,
                isOfflineReady = !v.isNetworkConnectionRequired,
                qualityScore = score
            )
        }.sortedByDescending { it.qualityScore }

        _availableVoices.value = relevant
        _hasUrduVoicePack.value = relevant.any { it.localeTag.startsWith("ur", ignoreCase = true) }

        if (selectedVoiceId.isBlank() && relevant.isNotEmpty()) {
            applyVoiceSelection(relevant.first().id)
        }
        _voiceStatusMessage.value = if (_hasUrduVoicePack.value) {
            "Pakistani Urdu natural voice ready."
        } else {
            "Using device voice (${relevant.firstOrNull()?.localeTag ?: "default"}). Install Urdu voice data in Android TTS Settings for native ur-PK speech."
        }
    }

    fun applyVoiceSettings(voiceId: String, speed: Float, pitch: Float) {
        currentSpeed = speed.coerceIn(0.6f, 1.8f)
        currentPitch = pitch.coerceIn(0.7f, 1.4f)
        tts?.setSpeechRate(currentSpeed)
        tts?.setPitch(currentPitch)
        if (voiceId.isNotBlank()) {
            applyVoiceSelection(voiceId)
        }
    }

    private fun applyVoiceSelection(voiceId: String) {
        val engine = tts ?: return
        val match: Voice? = try {
            engine.voices?.firstOrNull { it.name == voiceId }
        } catch (_: Exception) {
            null
        }
        if (match != null) {
            engine.voice = match
            selectedVoiceId = match.name
        }
    }

    fun speak(
        text: String,
        language: ZoyaLanguage,
        onComplete: (() -> Unit)? = null
    ) {
        val engine = tts
        if (engine == null || !isTtsReady || text.isBlank()) {
            onComplete?.invoke()
            return
        }

        continuousModeCallback = onComplete

        // Choose best locale matching spoken text if user hasn't forced another voice
        if (selectedVoiceId.isBlank()) {
            val targetLocale = Locale.forLanguageTag(language.bcp47Tag)
            engine.language = targetLocale
        }
        engine.setSpeechRate(currentSpeed)
        engine.setPitch(currentPitch)

        val normalized = normalizeForNaturalSpeech(text, language)
        val segments = splitIntoNaturalClauses(normalized)
        if (segments.isEmpty()) {
            onComplete?.invoke()
            return
        }

        engine.stop()
        val batchId = UUID.randomUUID().toString()
        segments.forEachIndexed { index, clause ->
            val isLast = index == segments.lastIndex
            val uttId = if (isLast) "${batchId}_end" else "${batchId}_$index"
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(clause, queueMode, null, uttId)
            if (!isLast) {
                engine.playSilentUtterance(170L, TextToSpeech.QUEUE_ADD, "${batchId}_pause_$index")
            }
        }
    }

    fun stopSpeaking() {
        continuousModeCallback = null
        tts?.stop()
        _isSpeaking.value = false
        _waveformLevel.value = 0f
    }

    fun startListening(
        language: ZoyaLanguage,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _sttAvailable.value = false
            onError("Speech recognition service is unavailable on this device.")
            return
        }
        stopSpeaking()
        stopListening()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _partialTranscript.value = ""
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                // Normalize dB (-2..12) into 0f..1f for circular waveform visualization
                _waveformLevel.value = ((rmsdB + 2f) / 14f).coerceIn(0.08f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
                _waveformLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _waveformLevel.value = 0f
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Please speak again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                    SpeechRecognizer.ERROR_NETWORK -> "Network needed for cloud speech recognition."
                    else -> "Speech recognition error ($error)."
                }
                onError(msg)
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _waveformLevel.value = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = matches?.firstOrNull().orEmpty().trim()
                if (top.isNotBlank()) {
                    _partialTranscript.value = top
                    onResult(top)
                } else {
                    onError("No speech recognized.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47Tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        _isListening.value = false
        _waveformLevel.value = 0f
    }

    fun openSystemTtsSettings(): Intent =
        Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun release() {
        stopSpeaking()
        stopListening()
        tts?.shutdown()
        tts = null
    }

    private fun containsFemaleHint(name: String): Boolean =
        listOf("female", "f00", "f01", "zoya", "sara", "ayesha", "ur-pk-x-urf", "hi-in-x-hia", "en-us-x-sfg", "network", "wavenet", "neural")
            .any { it in name }

    private fun normalizeForNaturalSpeech(raw: String, language: ZoyaLanguage): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), "Code snippet provided on screen.")
            .replace(Regex("[*_`#>]"), " ")
            .replace("ZOYA AI", "Zoya")
            .replace("AI", if (language == ZoyaLanguage.URDU) "اے آئی" else "A I")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun splitIntoNaturalClauses(text: String): List<String> {
        return text.split(Regex("(?<=[.!؟۔\n])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }
}
