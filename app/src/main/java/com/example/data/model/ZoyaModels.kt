package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ZoyaLanguage(
    val displayLabel: String,
    val bcp47Tag: String,
    val nativeGreeting: String
) {
    URDU("اردو (Urdu)", "ur-PK", "السلام علیکم! میں زویا ہوں، آج آپ کی کیا مدد کر سکتی ہوں؟"),
    ROMAN_URDU("Roman Urdu", "ur-PK", "Assalam-o-Alaikum! Main Zoya hoon, aaj aapki kya madad kar sakti hoon?"),
    HINDI("हिन्दी (Hindi)", "hi-IN", "नमस्ते! मैं ज़ोया हूँ, आज मैं आपकी क्या मदद कर सकती हूँ?"),
    ENGLISH("English", "en-US", "Hello! I am Zoya. How can I assist you today?");

    companion object {
        fun fromRaw(raw: String?): ZoyaLanguage =
            entries.firstOrNull { it.name == raw } ?: ROMAN_URDU
    }
}

enum class MessageMode {
    VOICE, TEXT, VISION, OFFLINE, AUTOMATION;

    companion object {
        fun fromRaw(raw: String?): MessageMode =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    FACT("Personal Fact"),
    ROUTINE("Routine"),
    CONTACT("Important Person"),
    WORK("Work & Study");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: FACT
    }
}

enum class NoteCategory(val label: String) {
    NOTE("Quick Note"),
    DOCUMENT("Document"),
    CODE("Code Snippet"),
    SUMMARY("AI Summary");

    companion object {
        fun fromRaw(raw: String?): NoteCategory =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class AutomationActionType(val label: String) {
    OPEN_APP("Open App"),
    SETTINGS("Phone Settings"),
    MEDIA("Media Control"),
    ALARM("Alarm & Timer"),
    REMINDER("Reminder"),
    NOTE("Note & Document"),
    NAVIGATION("Navigation"),
    WEB("Web Search / URL"),
    ROUTINE("Routine"),
    CUSTOM_VOICE("Custom Voice Command");

    companion object {
        fun fromRaw(raw: String?): AutomationActionType =
            entries.firstOrNull { it.name == raw } ?: OPEN_APP
    }
}

enum class AutomationStatus(val label: String) {
    SUCCESS("Executed"),
    CONFIRMED("Confirmed"),
    CANCELLED("Cancelled"),
    FAILED("Failed"),
    ROUTINE_READY("Routine Saved");

    companion object {
        fun fromRaw(raw: String?): AutomationStatus =
            entries.firstOrNull { it.name == raw } ?: SUCCESS
    }
}

enum class GestureType(val label: String, val instruction: String) {
    OPEN_PALM("Open Palm", "Hold your open hand upright with all fingers visible"),
    THUMBS_UP("Thumbs Up", "Show a clear thumbs-up to confirm an action"),
    PEACE_SIGN("Peace Sign", "Raise index and middle fingers in a V shape"),
    SWIPE_LEFT("Swipe Left", "Sweep your hand smoothly from right to left"),
    SWIPE_RIGHT("Swipe Right", "Sweep your hand smoothly from left to right"),
    PINCH("Pinch", "Bring thumb and index finger tips together");

    companion object {
        fun fromRaw(raw: String?): GestureType =
            entries.firstOrNull { it.name == raw } ?: OPEN_PALM
    }
}

enum class GestureAction(val label: String) {
    ACTIVATE_GESTURE_MODE("Activate Gesture Mode"),
    CONFIRM_ACTION("Confirm Pending Action"),
    OPEN_VOICE("Open Voice Assistant"),
    OPEN_VISION("Open Camera Vision"),
    NEXT_SCREEN("Next Screen / Tab"),
    PREV_SCREEN("Previous Screen / Tab"),
    PLAY_PAUSE_MEDIA("Play / Pause Media"),
    MINIMIZE_BUBBLE("Toggle Floating Bubble");

    companion object {
        fun fromRaw(raw: String?): GestureAction =
            entries.firstOrNull { it.name == raw } ?: ACTIVATE_GESTURE_MODE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Commander",
    val preferredLanguage: String = ZoyaLanguage.ROMAN_URDU.name,
    val voiceName: String = "",
    val voiceSpeed: Double = 1.0,
    val voicePitch: Double = 1.05,
    val memoryConsentEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val offlineFallbackEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val summary: String = "",
    val language: String = ZoyaLanguage.ROMAN_URDU.name,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val content: String = "",
    val language: String = ZoyaLanguage.ROMAN_URDU.name,
    val mode: String = MessageMode.TEXT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.FACT.name,
    val content: String = "",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ZoyaNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = NoteCategory.NOTE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SmartReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val details: String = "",
    val dueAtMillis: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutomationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val actionType: String = AutomationActionType.OPEN_APP.name,
    val commandTrigger: String = "",
    val targetPayload: String = "",
    val status: String = AutomationStatus.SUCCESS.name,
    val requiresConfirmation: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GestureMapping(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gestureKey: String = GestureType.OPEN_PALM.name,
    val actionKey: String = GestureAction.ACTIVATE_GESTURE_MODE.name,
    val enabled: Boolean = true,
    val calibrated: Boolean = false,
    val sensitivity: Double = 0.72,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
