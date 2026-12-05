package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ActiveKeyConfig
import com.example.ai.AiProviderMode
import com.example.ai.GeminiApiKeyState
import com.example.ai.GeminiApiKeyStore
import com.example.ai.OfflineZoyaBrain
import com.example.ai.ParsedAutomationIntent
import com.example.ai.WebAndWeatherService
import com.example.ai.ZoyaAiBrain
import com.example.automation.AutomationOutcome
import com.example.automation.ZoyaAutomationEngine
import com.example.data.local.CachedNoteEntity
import com.example.data.local.ZoyaLocalDatabase
import com.example.data.model.AutomationActionType
import com.example.data.model.AutomationRecord
import com.example.data.model.AutomationStatus
import com.example.data.model.ChatMessage
import com.example.data.model.ConversationSession
import com.example.data.model.GestureAction
import com.example.data.model.GestureMapping
import com.example.data.model.GestureType
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MessageMode
import com.example.data.model.NoteCategory
import com.example.data.model.SmartReminder
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.ZoyaLanguage
import com.example.data.model.ZoyaNote
import com.example.data.repository.ZoyaFirestoreRepository
import com.example.ui.state.DashboardExtrasState
import com.example.ui.state.GestureScreenState
import com.example.ui.state.PendingConfirmation
import com.example.ui.state.VisionScreenState
import com.example.ui.state.ZoyaTab
import com.example.vision.LiveHandTelemetry
import com.example.vision.OnDeviceVisionScanner
import com.example.voice.ZoyaVoiceEngine
import com.google.android.gms.location.LocationServices
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "ZoyaViewModel"
private const val STOP_TIMEOUT_MS = 5000L

class ZoyaViewModel(
    appContext: Context,
    private val repository: ZoyaFirestoreRepository,
    private val currentUserId: String,
    private val displayName: String
) : ViewModel() {

    private val context = appContext.applicationContext
    private val aiBrain = ZoyaAiBrain()
    private val offlineBrain = OfflineZoyaBrain(context)
    private val webAndWeather = WebAndWeatherService()
    private val localDb = ZoyaLocalDatabase.getInstance(context)
    private val apiKeyStore = GeminiApiKeyStore(context)
    val voiceEngine = ZoyaVoiceEngine(context)
    val automationEngine = ZoyaAutomationEngine(context)
    private val visionScanner = OnDeviceVisionScanner()

    val apiKeyState: StateFlow<GeminiApiKeyState> = apiKeyStore.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GeminiApiKeyState())

    private val _isValidatingKey = MutableStateFlow(false)
    val isValidatingKey: StateFlow<Boolean> = _isValidatingKey.asStateFlow()

    private val _keyStatusMessage = MutableStateFlow<String?>(null)
    val keyStatusMessage: StateFlow<String?> = _keyStatusMessage.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _continuousVoiceMode = MutableStateFlow(false)
    val continuousVoiceMode: StateFlow<Boolean> = _continuousVoiceMode.asStateFlow()

    private val _forceOfflineMode = MutableStateFlow(false)
    val forceOfflineMode: StateFlow<Boolean> = _forceOfflineMode.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _toastBanner = MutableStateFlow<String?>(null)
    val toastBanner: StateFlow<String?> = _toastBanner.asStateFlow()

    private val _visionState = MutableStateFlow(VisionScreenState())
    val visionState: StateFlow<VisionScreenState> = _visionState.asStateFlow()

    private val _gestureState = MutableStateFlow(GestureScreenState())
    val gestureState: StateFlow<GestureScreenState> = _gestureState.asStateFlow()

    private val _dashboardExtras = MutableStateFlow(DashboardExtrasState())
    val dashboardExtras: StateFlow<DashboardExtrasState> = _dashboardExtras.asStateFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .wrapUiState("profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val conversationsState: StateFlow<UiState<List<ConversationSession>>> = repository.observeConversations(currentUserId)
        .wrapUiState("conversations")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(currentUserId, convId)
        }
        .wrapUiState("messages")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> = repository.observeMemories(currentUserId)
        .wrapUiState("memories")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val notesState: StateFlow<UiState<List<ZoyaNote>>> = repository.observeNotes(currentUserId)
        .wrapUiState("notes")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val cachedOfflineNotes: StateFlow<List<CachedNoteEntity>> = localDb.cachedNoteDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val remindersState: StateFlow<UiState<List<SmartReminder>>> = repository.observeReminders(currentUserId)
        .wrapUiState("reminders")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val automationsState: StateFlow<UiState<List<AutomationRecord>>> = repository.observeAutomations(currentUserId)
        .wrapUiState("automations")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val gestureMappingsState: StateFlow<UiState<List<GestureMapping>>> = repository.observeGestureMappings(currentUserId)
        .wrapUiState("gesture_mappings")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, displayName)
            repository.ensureDefaultGestures(currentUserId)
            refreshDeviceTelemetryAndApps()
        }
        // Sync notes into Room offline cache whenever Firestore notes arrive
        viewModelScope.launch {
            notesState.collect { state ->
                if (state is UiState.Success) {
                    val entities = state.data.map {
                        CachedNoteEntity(
                            id = it.id,
                            title = it.title,
                            content = it.content,
                            category = it.category,
                            updatedAtMillis = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                    localDb.cachedNoteDao().upsertAll(entities)
                }
            }
        }
        // Keep voice settings synced to TTS engine
        viewModelScope.launch {
            userProfileState.collect { state ->
                if (state is UiState.Success && state.data != null) {
                    val p = state.data
                    voiceEngine.applyVoiceSettings(
                        voiceId = p.voiceName,
                        speed = p.voiceSpeed.toFloat(),
                        pitch = p.voicePitch.toFloat()
                    )
                }
            }
        }
    }

    private fun <T> Flow<T>.wrapUiState(label: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }

    fun currentProfile(): UserProfile =
        (userProfileState.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = displayName
        )

    fun currentLanguage(): ZoyaLanguage = ZoyaLanguage.fromRaw(currentProfile().preferredLanguage)

    fun clearBanner() {
        _toastBanner.value = null
        _aiError.value = null
    }

    fun setForceOfflineMode(enabled: Boolean) {
        _forceOfflineMode.value = enabled
        _toastBanner.value = if (enabled) "Offline Basic Mode enabled." else "Cloud Gemini AI Mode restored."
    }

    private suspend fun activeKeyConfig(): ActiveKeyConfig {
        val st = apiKeyState.value
        val decrypted = if (st.hasSavedKey && st.providerMode != AiProviderMode.FIREBASE_FREE) {
            apiKeyStore.getDecryptedApiKey()
        } else null
        return ActiveKeyConfig(
            providerMode = st.providerMode,
            apiKey = decrypted,
            customModelId = st.customModelId
        )
    }

    fun verifyAndSaveGeminiApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isBlank()) {
            _keyStatusMessage.value = "Please paste a free Gemini API key from Google AI Studio first."
            return
        }
        viewModelScope.launch {
            _isValidatingKey.value = true
            _keyStatusMessage.value = "Verifying key against Google AI Studio..."
            val result = aiBrain.validateFreeApiKey(clean)
            result.onSuccess { discoveredModels ->
                apiKeyStore.saveApiKey(clean, discoveredModels)
                _isValidatingKey.value = false
                val summary = "Key verified & encrypted on device! Active models: ${discoveredModels.take(3).joinToString(", ")}"
                _keyStatusMessage.value = summary
                _toastBanner.value = "Free Gemini API key saved securely."
            }.onFailure { err ->
                _isValidatingKey.value = false
                _keyStatusMessage.value = err.localizedMessage ?: "API key verification failed."
            }
        }
    }

    fun removeGeminiApiKey() {
        viewModelScope.launch {
            apiKeyStore.clearApiKey()
            _keyStatusMessage.value = "Saved API key removed from device. Using Keyless Firebase AI."
            _toastBanner.value = "Gemini API key cleared."
        }
    }

    fun setAiProviderMode(mode: AiProviderMode) {
        viewModelScope.launch {
            apiKeyStore.setProviderMode(mode)
            _toastBanner.value = "AI Mode set to ${mode.title}."
        }
    }

    fun setCustomGeminiModel(modelId: String) {
        viewModelScope.launch {
            apiKeyStore.setCustomModelId(modelId)
            _toastBanner.value = "Model switched to $modelId."
        }
    }

    fun setContinuousVoiceMode(enabled: Boolean) {
        _continuousVoiceMode.value = enabled
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun startNewConversation() {
        _activeConversationId.value = null
    }

    // --- Voice & Text AI Conversation ---

    fun startVoiceListening(onNavigateToVoice: (() -> Unit)? = null) {
        onNavigateToVoice?.invoke()
        val lang = currentLanguage()
        voiceEngine.startListening(
            language = lang,
            onResult = { spokenText ->
                sendUserMessage(spokenText, isVoiceInput = true)
            },
            onError = { errMsg ->
                _toastBanner.value = errMsg
            }
        )
    }

    fun sendUserMessage(
        rawText: String,
        isVoiceInput: Boolean = false
    ) {
        val text = rawText.trim()
        if (text.isBlank()) return

        viewModelScope.launch {
            _aiError.value = null
            _isThinking.value = true
            _streamingReply.value = ""

            val profile = currentProfile()
            val language = ZoyaLanguage.fromRaw(profile.preferredLanguage)
            val telemetry = offlineBrain.getDeviceTelemetrySummary()
            _dashboardExtras.update { it.copy(telemetry = telemetry) }

            val convId = ensureActiveConversation(text.take(48), language)
            val mode = when {
                _forceOfflineMode.value || !telemetry.isOnline -> MessageMode.OFFLINE
                isVoiceInput -> MessageMode.VOICE
                else -> MessageMode.TEXT
            }

            if (convId != null) {
                repository.addMessageToConversation(currentUserId, convId, "user", text, language, mode)
            }

            // Offline Basic Assistant Mode
            if (_forceOfflineMode.value || !telemetry.isOnline) {
                val offlineReply = offlineBrain.processOffline(text, language)
                _isThinking.value = false
                if (convId != null) {
                    repository.addMessageToConversation(currentUserId, convId, "zoya", offlineReply.replyText, language, MessageMode.OFFLINE)
                }
                offlineReply.detectedAction?.let { handleParsedAutomation(it, text) }
                speakZoyaReply(offlineReply.replyText, language, isVoiceInput)
                return@launch
            }

            // Online Gemini AI Brain
            try {
                // Check if utterance looks like an action command or custom voice command
                val customMatch = (automationsState.value as? UiState.Success)?.data.orEmpty()
                    .firstOrNull {
                        it.actionType == AutomationActionType.CUSTOM_VOICE.name &&
                            it.commandTrigger.isNotBlank() &&
                            text.contains(it.commandTrigger, ignoreCase = true)
                    }
                if (customMatch != null) {
                    val outcome = executeAutomationPayload(
                        AutomationActionType.OPEN_APP,
                        customMatch.targetPayload,
                        customMatch.title
                    )
                    val reply = if (outcome.success) {
                        "Ji, aapki custom command '${customMatch.title}' execute kar di hai."
                    } else {
                        outcome.message
                    }
                    _isThinking.value = false
                    if (convId != null) {
                        repository.addMessageToConversation(currentUserId, convId, "zoya", reply, language, MessageMode.AUTOMATION)
                    }
                    speakZoyaReply(reply, language, isVoiceInput)
                    return@launch
                }

                // Check if user wants live weather or web search injected as context
                val webContext = buildOptionalLiveContext(text)

                val keyConfig = activeKeyConfig()

                // Check command intent if voice or action keywords present
                if (isVoiceInput || looksLikePhoneAction(text)) {
                    val classified = aiBrain.classifyVoiceCommand(text, language, keyConfig)
                    if (classified.isAutomationCommand) {
                        val reply = classified.conversationalReply.ifBlank { "Ji, main abhi ${classified.title} kar rahi hoon." }
                        _isThinking.value = false
                        if (convId != null) {
                            repository.addMessageToConversation(currentUserId, convId, "zoya", reply, language, MessageMode.AUTOMATION)
                        }
                        handleParsedAutomation(
                            ParsedAutomationIntent(
                                actionType = classified.actionType,
                                title = classified.title,
                                targetPayload = classified.targetPayload,
                                requiresConfirmation = classified.requiresConfirmation,
                                confirmationPrompt = "Confirm action: ${classified.title} (${classified.targetPayload})?"
                            ),
                            text
                        )
                        speakZoyaReply(reply, language, isVoiceInput)
                        return@launch
                    }
                }

                val historyTurns = (activeMessagesState.value as? UiState.Success)?.data.orEmpty()
                    .takeLast(10)
                    .map { it.role to it.content }

                val memoryFacts = if (profile.memoryConsentEnabled) {
                    (memoriesState.value as? UiState.Success)?.data.orEmpty().map { "${it.category}: ${it.content}" }
                } else {
                    emptyList()
                }

                var finalReply = ""
                aiBrain.streamReply(text, historyTurns, language, memoryFacts, webContext, keyConfig)
                    .collect { partial ->
                        finalReply = partial
                        _streamingReply.value = partial
                    }

                _isThinking.value = false
                _streamingReply.value = ""
                if (finalReply.isNotBlank()) {
                    if (convId != null) {
                        repository.addMessageToConversation(currentUserId, convId, "zoya", finalReply, language, mode)
                    }
                    speakZoyaReply(finalReply, language, isVoiceInput)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini timed out", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _aiError.value = "Zoya AI timed out. Please try again or enable Offline Basic Mode."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini error", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _aiError.value = e.localizedMessage ?: "AI request failed."
            }
        }
    }

    private fun speakZoyaReply(text: String, language: ZoyaLanguage, shouldAutoContinue: Boolean) {
        voiceEngine.speak(text, language) {
            if (shouldAutoContinue && _continuousVoiceMode.value) {
                viewModelScope.launch {
                    startVoiceListening()
                }
            }
        }
    }

    private suspend fun ensureActiveConversation(title: String, language: ZoyaLanguage): String? {
        val current = _activeConversationId.value
        if (!current.isNullOrBlank()) return current
        val res = repository.createConversation(currentUserId, title, language)
        val newId = res.getOrNull()
        if (newId != null) _activeConversationId.value = newId
        return newId
    }

    private fun looksLikePhoneAction(text: String): Boolean {
        val lower = text.lowercase()
        val keywords = listOf(
            "open ", "kholo", "alarm", "remind", "reminder", "note ", "likho",
            "music", "song", "gaana", "play ", "pause ", "navigate", "directions",
            "setting", "wifi", "bluetooth", "notification", "calendar", "schedule",
            "delete ", "pay ", "send message", "search web", "google "
        )
        return keywords.any { it in lower }
    }

    private suspend fun buildOptionalLiveContext(text: String): String? {
        val lower = text.lowercase()
        return when {
            "weather" in lower || "mausam" in lower || "temperature" in lower -> {
                val w = webAndWeather.fetchWeather(null, null, null).getOrNull()
                w?.let { "Current weather in ${it.locationName}: ${it.temperatureC}°C, ${it.conditionLabel}, wind ${it.windSpeedKmh} km/h." }
            }
            "search " in lower || "latest " in lower || "news " in lower || "wikipedia" in lower -> {
                val q = text.replace(Regex("(?i)(zoya|search|for|about|tell me)"), "").trim()
                if (q.isNotBlank()) {
                    val res = webAndWeather.searchWebSummary(q).getOrNull()
                    res?.let { "Web Search (${it.title}): ${it.summary} [Source: ${it.sourceUrl}]" }
                } else null
            }
            else -> null
        }
    }

    // --- Automation Execution & Confirmation ---

    private fun handleParsedAutomation(intent: ParsedAutomationIntent, triggerText: String) {
        if (intent.requiresConfirmation) {
            _pendingConfirmation.value = PendingConfirmation(
                title = intent.title,
                description = intent.confirmationPrompt.ifBlank { "Confirm sensitive action: ${intent.title}?" },
                intent = intent
            )
            return
        }
        viewModelScope.launch {
            val outcome = executeAutomationPayload(intent.actionType, intent.targetPayload, intent.title)
            repository.logAutomation(
                userId = currentUserId,
                title = intent.title,
                actionType = intent.actionType,
                commandTrigger = triggerText,
                targetPayload = intent.targetPayload,
                status = if (outcome.success) AutomationStatus.SUCCESS else AutomationStatus.FAILED,
                requiresConfirmation = false
            )
            _toastBanner.value = outcome.message
        }
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            val outcome = executeAutomationPayload(
                pending.intent.actionType,
                pending.intent.targetPayload,
                pending.intent.title
            )
            repository.logAutomation(
                userId = currentUserId,
                title = pending.title,
                actionType = pending.intent.actionType,
                commandTrigger = "Confirmed by user",
                targetPayload = pending.intent.targetPayload,
                status = if (outcome.success) AutomationStatus.CONFIRMED else AutomationStatus.FAILED,
                requiresConfirmation = true
            )
            _toastBanner.value = outcome.message
        }
    }

    fun cancelPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            repository.logAutomation(
                userId = currentUserId,
                title = pending.title,
                actionType = pending.intent.actionType,
                commandTrigger = "Cancelled by user",
                targetPayload = pending.intent.targetPayload,
                status = AutomationStatus.CANCELLED,
                requiresConfirmation = true
            )
            _toastBanner.value = "Action cancelled for your safety."
        }
    }

    private suspend fun executeAutomationPayload(
        type: AutomationActionType,
        payload: String,
        title: String
    ): AutomationOutcome {
        return when (type) {
            AutomationActionType.OPEN_APP -> automationEngine.openAppByNameOrPackage(payload)
            AutomationActionType.SETTINGS -> automationEngine.openSystemSettings(payload)
            AutomationActionType.MEDIA -> automationEngine.controlMedia(payload)
            AutomationActionType.ALARM -> automationEngine.setAlarm(payload, title)
            AutomationActionType.NAVIGATION -> automationEngine.startNavigation(payload)
            AutomationActionType.WEB -> automationEngine.openWebsite(payload)
            AutomationActionType.NOTE -> {
                repository.addNote(currentUserId, title, payload, NoteCategory.NOTE)
                AutomationOutcome(true, "Saved note '$title'.")
            }
            AutomationActionType.REMINDER -> {
                repository.addReminder(currentUserId, title, payload, System.currentTimeMillis() + 3_600_000L)
                AutomationOutcome(true, "Saved smart reminder '$title'.")
            }
            AutomationActionType.ROUTINE, AutomationActionType.CUSTOM_VOICE -> {
                automationEngine.openAppByNameOrPackage(payload)
            }
        }
    }

    fun runQuickAutomation(
        title: String,
        type: AutomationActionType,
        payload: String,
        requiresConfirmation: Boolean = false
    ) {
        if (requiresConfirmation) {
            _pendingConfirmation.value = PendingConfirmation(
                title = title,
                description = "Sensitive action requested: $title ($payload). Confirm to continue.",
                intent = ParsedAutomationIntent(type, title, payload, true)
            )
            return
        }
        viewModelScope.launch {
            val outcome = executeAutomationPayload(type, payload, title)
            repository.logAutomation(
                userId = currentUserId,
                title = title,
                actionType = type,
                commandTrigger = "Dashboard Trigger",
                targetPayload = payload,
                status = if (outcome.success) AutomationStatus.SUCCESS else AutomationStatus.FAILED,
                requiresConfirmation = false
            )
            _toastBanner.value = outcome.message
        }
    }

    fun saveCustomVoiceRoutine(triggerPhrase: String, title: String, targetAppOrUrl: String) {
        if (triggerPhrase.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            repository.logAutomation(
                userId = currentUserId,
                title = title,
                actionType = AutomationActionType.CUSTOM_VOICE,
                commandTrigger = triggerPhrase,
                targetPayload = targetAppOrUrl,
                status = AutomationStatus.ROUTINE_READY,
                requiresConfirmation = false
            )
            _toastBanner.value = "Custom voice command '$triggerPhrase' saved."
        }
    }

    // --- Vision & OCR ---

    fun analyzeCameraBitmap(bitmap: Bitmap, question: String, speakOut: Boolean = true) {
        viewModelScope.launch {
            _visionState.update {
                it.copy(isScanning = true, lastCapturedBitmap = bitmap, error = null)
            }
            val onDevice = visionScanner.scanBitmap(bitmap)
            _visionState.update { it.copy(onDeviceResult = onDevice) }

            val telemetry = offlineBrain.getDeviceTelemetrySummary()
            if (_forceOfflineMode.value || !telemetry.isOnline) {
                val offlineSummary = buildString {
                    append("On-device scan complete. ")
                    if (onDevice.detectedLabels.isNotEmpty()) {
                        append("Objects: ${onDevice.detectedLabels.joinToString()}. ")
                    }
                    if (onDevice.extractedText.isNotBlank()) {
                        append("Detected text: ${onDevice.extractedText}")
                    } else if (onDevice.detectedLabels.isEmpty()) {
                        append("No clear labels or text detected.")
                    }
                }
                _visionState.update { it.copy(isScanning = false, aiDescription = offlineSummary) }
                if (speakOut) voiceEngine.speak(offlineSummary, currentLanguage())
                return@launch
            }

            try {
                val promptQuestion = buildString {
                    append(question.ifBlank { "Identify what is in this image, read any visible text, and describe the scene clearly." })
                    if (onDevice.extractedText.isNotBlank()) {
                        append("\nOn-device OCR already spotted: ${onDevice.extractedText}")
                    }
                }
                val description = aiBrain.analyzeVisionFrame(bitmap, promptQuestion, currentLanguage(), activeKeyConfig())
                _visionState.update { it.copy(isScanning = false, aiDescription = description) }
                if (speakOut) voiceEngine.speak(description, currentLanguage())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _visionState.update {
                    it.copy(isScanning = false, error = e.localizedMessage ?: "Vision AI failed.")
                }
            }
        }
    }

    // --- Hand Gesture Telemetry, Calibration & Navigation Triggers ---

    fun updateLiveHandTelemetry(
        telemetry: LiveHandTelemetry,
        onNavigateTab: (ZoyaTab) -> Unit
    ) {
        _gestureState.update { it.copy(liveTelemetry = telemetry) }
        val gesture = telemetry.liveGesture ?: return

        // Handle calibration target if active
        val calibTarget = _gestureState.value.calibrationTarget
        if (calibTarget == gesture) {
            viewModelScope.launch {
                repository.updateGestureMapping(
                    userId = currentUserId,
                    gestureId = calibTarget.name.lowercase(),
                    calibrated = true
                )
                _gestureState.update {
                    it.copy(
                        calibrationTarget = null,
                        lastTriggeredBanner = "Calibrated ${calibTarget.label}!"
                    )
                }
            }
            return
        }

        // Open palm activates gesture mode if inactive
        if (gesture == GestureType.OPEN_PALM && !_gestureState.value.gestureModeActive) {
            _gestureState.update {
                it.copy(
                    gestureModeActive = true,
                    lastTriggeredBanner = "Gesture Mode Activated (Open Palm)"
                )
            }
            return
        }

        if (!_gestureState.value.gestureModeActive) return

        val mappings = (gestureMappingsState.value as? UiState.Success)?.data.orEmpty()
        val mapping = mappings.firstOrNull { it.gestureKey == gesture.name && it.enabled } ?: return
        val action = GestureAction.fromRaw(mapping.actionKey)

        _gestureState.update { it.copy(lastTriggeredBanner = "${gesture.label} -> ${action.label}") }
        when (action) {
            GestureAction.ACTIVATE_GESTURE_MODE -> _gestureState.update { it.copy(gestureModeActive = true) }
            GestureAction.CONFIRM_ACTION -> confirmPendingAction()
            GestureAction.OPEN_VOICE -> onNavigateTab(ZoyaTab.VOICE)
            GestureAction.OPEN_VISION -> onNavigateTab(ZoyaTab.VISION)
            GestureAction.NEXT_SCREEN -> onNavigateTab(ZoyaTab.AUTOMATION)
            GestureAction.PREV_SCREEN -> onNavigateTab(ZoyaTab.DASHBOARD)
            GestureAction.PLAY_PAUSE_MEDIA -> automationEngine.controlMedia("PLAY_PAUSE")
            GestureAction.MINIMIZE_BUBBLE -> automationEngine.stopFloatingBubble()
        }
    }

    fun toggleGestureMode(active: Boolean) {
        _gestureState.update { it.copy(gestureModeActive = active) }
    }

    fun startGestureCalibration(gesture: GestureType?) {
        _gestureState.update { it.copy(calibrationTarget = gesture) }
    }

    fun verifyGestureWithGemini(bitmap: Bitmap) {
        viewModelScope.launch {
            _gestureState.update { it.copy(isVerifyingWithAi = true) }
            try {
                val res = aiBrain.classifyHandGesture(bitmap, activeKeyConfig())
                val msg = if (res.detected && res.gesture != null) {
                    "Gemini Vision confirmed: ${res.gesture.label} (${(res.confidence * 100).toInt()}%) - ${res.explanation}"
                } else {
                    "No gesture confirmed: ${res.explanation}"
                }
                _gestureState.update { it.copy(isVerifyingWithAi = false, aiVerificationText = msg) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _gestureState.update {
                    it.copy(isVerifyingWithAi = false, aiVerificationText = e.localizedMessage ?: "Verification failed.")
                }
            }
        }
    }

    fun updateGestureMappingConfig(
        gestureId: String,
        action: GestureAction? = null,
        enabled: Boolean? = null,
        sensitivity: Double? = null
    ) {
        viewModelScope.launch {
            repository.updateGestureMapping(currentUserId, gestureId, action, enabled, sensitivity = sensitivity)
        }
    }

    // --- Weather, Web Search, Telemetry, Notes, Reminders, Memory, Settings ---

    fun refreshDeviceTelemetryAndApps() {
        val telemetry = offlineBrain.getDeviceTelemetrySummary()
        val apps = automationEngine.getInstalledLaunchableApps()
        _dashboardExtras.update { it.copy(telemetry = telemetry, installedApps = apps) }
    }

    @SuppressLint("MissingPermission")
    fun refreshWeather(hasLocationPermission: Boolean) {
        viewModelScope.launch {
            _dashboardExtras.update { it.copy(weatherLoading = true, weatherError = null) }
            var lat: Double? = null
            var lon: Double? = null
            if (hasLocationPermission) {
                try {
                    val fused = LocationServices.getFusedLocationProviderClient(context)
                    val loc = fused.lastLocation.await()
                    if (loc != null) {
                        lat = loc.latitude
                        lon = loc.longitude
                    }
                } catch (_: Exception) {
                }
            }
            val result = webAndWeather.fetchWeather(lat, lon, null)
            result.onSuccess { report ->
                _dashboardExtras.update { it.copy(weather = report, weatherLoading = false) }
            }.onFailure { err ->
                _dashboardExtras.update {
                    it.copy(weatherLoading = false, weatherError = err.localizedMessage ?: "Weather unavailable")
                }
            }
        }
    }

    fun runWebSearch(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _dashboardExtras.update { it.copy(webSearching = true) }
            webAndWeather.searchWebSummary(query).onSuccess { res ->
                _dashboardExtras.update { it.copy(webSearchResult = res, webSearching = false) }
            }.onFailure { err ->
                _dashboardExtras.update { it.copy(webSearching = false) }
                _toastBanner.value = err.localizedMessage ?: "Web search failed."
            }
        }
    }

    fun generateAiDocument(topic: String, docType: String, saveAsNote: Boolean = true) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            _dashboardExtras.update { it.copy(isGeneratingDocument = true) }
            try {
                val doc = aiBrain.generateDocument(topic, docType, currentLanguage(), activeKeyConfig())
                _dashboardExtras.update { it.copy(generatedDocument = doc, isGeneratingDocument = false) }
                if (saveAsNote) {
                    val cat = if (docType.contains("Code", true)) NoteCategory.CODE else NoteCategory.DOCUMENT
                    repository.addNote(currentUserId, topic.take(80), doc, cat)
                    _toastBanner.value = "Generated & saved '$topic'."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _dashboardExtras.update { it.copy(isGeneratingDocument = false) }
                _toastBanner.value = e.localizedMessage ?: "Generation failed."
            }
        }
    }

    fun addNote(title: String, content: String, category: NoteCategory) {
        viewModelScope.launch {
            repository.addNote(currentUserId, title, content, category)
                .onSuccess { _toastBanner.value = "Note saved." }
                .onFailure { _toastBanner.value = it.localizedMessage }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch { repository.deleteNote(currentUserId, noteId) }
    }

    fun addReminder(title: String, details: String, dueAtMillis: Long, addToCalendar: Boolean) {
        viewModelScope.launch {
            repository.addReminder(currentUserId, title, details, dueAtMillis)
                .onSuccess { _toastBanner.value = "Smart reminder saved." }
            if (addToCalendar) {
                automationEngine.addCalendarEvent(title, dueAtMillis, details)
            }
        }
    }

    fun toggleReminder(reminderId: String, completed: Boolean) {
        viewModelScope.launch { repository.toggleReminderCompleted(currentUserId, reminderId, completed) }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch { repository.deleteReminder(currentUserId, reminderId) }
    }

    fun addMemory(category: MemoryCategory, content: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.addMemory(currentUserId, category, content, pinned)
                .onSuccess { _toastBanner.value = "Memory saved." }
                .onFailure { _toastBanner.value = it.localizedMessage }
        }
    }

    fun toggleMemoryPinned(memoryId: String, pinned: Boolean) {
        viewModelScope.launch { repository.toggleMemoryPinned(currentUserId, memoryId, pinned) }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch { repository.deleteMemory(currentUserId, memoryId) }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) _activeConversationId.value = null
            repository.deleteConversation(currentUserId, conversationId)
        }
    }

    fun updateProfileSettings(
        displayName: String? = null,
        preferredLanguage: ZoyaLanguage? = null,
        voiceName: String? = null,
        voiceSpeed: Double? = null,
        voicePitch: Double? = null,
        memoryConsentEnabled: Boolean? = null,
        biometricLockEnabled: Boolean? = null,
        offlineFallbackEnabled: Boolean? = null,
        darkThemeEnabled: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateUserProfile(
                userId = currentUserId,
                displayName = displayName,
                preferredLanguage = preferredLanguage,
                voiceName = voiceName,
                voiceSpeed = voiceSpeed,
                voicePitch = voicePitch,
                memoryConsentEnabled = memoryConsentEnabled,
                biometricLockEnabled = biometricLockEnabled,
                offlineFallbackEnabled = offlineFallbackEnabled,
                darkThemeEnabled = darkThemeEnabled
            )
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            repository.clearCollection(currentUserId, "memories")
                .onSuccess { _toastBanner.value = "All memories permanently deleted." }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _activeConversationId.value = null
            repository.clearAllConversations(currentUserId)
                .onSuccess { _toastBanner.value = "Conversation history cleared." }
        }
    }

    fun clearAllAutomations() {
        viewModelScope.launch {
            repository.clearCollection(currentUserId, "automations")
                .onSuccess { _toastBanner.value = "Automation logs cleared." }
        }
    }

    fun clearOfflineCache() {
        viewModelScope.launch {
            localDb.cachedNoteDao().clearAll()
            _toastBanner.value = "Local offline cache cleared."
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        visionScanner.close()
    }
}
