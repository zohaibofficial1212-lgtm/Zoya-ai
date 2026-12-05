package com.example.ui.state

import android.graphics.Bitmap
import com.example.ai.DeviceTelemetry
import com.example.ai.ParsedAutomationIntent
import com.example.ai.WeatherReport
import com.example.ai.WebSearchResult
import com.example.automation.InstalledAppInfo
import com.example.data.model.GestureType
import com.example.vision.LiveHandTelemetry
import com.example.vision.VisionOcrAndLabelResult

enum class ZoyaTab(val route: String, val title: String) {
    DASHBOARD("dashboard", "Core"),
    VOICE("voice", "Voice"),
    VISION("vision", "Vision"),
    GESTURES("gestures", "Gestures"),
    AUTOMATION("automation", "Automate"),
    HISTORY("history", "History"),
    MEMORY("memory", "Memory"),
    PRIVACY("privacy", "Privacy"),
    SETTINGS("settings", "Settings")
}

data class PendingConfirmation(
    val title: String,
    val description: String,
    val intent: ParsedAutomationIntent
)

data class VisionScreenState(
    val isScanning: Boolean = false,
    val lastCapturedBitmap: Bitmap? = null,
    val onDeviceResult: VisionOcrAndLabelResult? = null,
    val aiDescription: String = "",
    val error: String? = null
)

data class GestureScreenState(
    val cameraAvailable: Boolean = true,
    val gestureModeActive: Boolean = false,
    val calibrationTarget: GestureType? = null,
    val liveTelemetry: LiveHandTelemetry = LiveHandTelemetry(
        handDetected = false,
        boundingBoxNormalized = null,
        liveGesture = null,
        confidence = 0f,
        spreadScore = 0f,
        motionDeltaX = 0f
    ),
    val lastTriggeredBanner: String = "",
    val aiVerificationText: String = "",
    val isVerifyingWithAi: Boolean = false
)

data class DashboardExtrasState(
    val telemetry: DeviceTelemetry = DeviceTelemetry(100, false, true, "Wi-Fi"),
    val weather: WeatherReport? = null,
    val weatherLoading: Boolean = false,
    val weatherError: String? = null,
    val webSearchResult: WebSearchResult? = null,
    val webSearching: Boolean = false,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val generatedDocument: String = "",
    val isGeneratingDocument: Boolean = false
)
