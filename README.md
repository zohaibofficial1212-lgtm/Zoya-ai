# Zoya AI — Personal Android Assistant

Zoya AI is a JARVIS-inspired personal Android AI assistant built with Kotlin, Jetpack Compose, Material Design 3, Firebase AI Logic (Gemini), Firebase Firestore + Google Sign-In, CameraX, ML Kit, and Android system automation.

## Downloading the APK
- **In Google AI Studio**: Click **`Export ▾`** in the top-right bar and download the built APK directly to your phone.
- **Standard Gradle Output**: `app/build/outputs/apk/debug/app-debug.apk`

## Key Capabilities
- **Pakistani Urdu & Multilingual Voice (`ur-PK`, Roman Urdu, `hi-IN`, `en-US`)**: Android `TextToSpeech` + `SpeechRecognizer` with natural pauses, voice picker, pitch/speed tuning, and continuous hands-free loop using zero paid voice APIs.
- **Gemini AI Brain + Offline Mode**: Powered by Firebase AI Logic (`gemini-4-hydrogen` with automatic `gemini-3.5-flash-lite` fallback) and Firebase App Check, paired with live Open-Meteo weather, DuckDuckGo/Wikipedia search, consent-based memory, and an offline assistant engine (`OfflineZoyaBrain`) for time, battery/network telemetry, math, greetings, and local automation.
- **Hand Gesture Scanner**: CameraX real-time hand tracking and gesture detection (`Open Palm`, `Thumbs Up`, `Peace Sign`, `Swipe Left`, `Swipe Right`, `Pinch`) with a calibration workflow, custom action bindings, and Gemini Vision frame verification.
- **Camera & Vision AI**: User-controlled CameraX preview with a visible live camera indicator, zero-permission Android Photo Picker, ML Kit OCR + Image Labeling, and Gemini Vision Q&A (includes a non-diagnostic medical disclaimer).
- **Android Phone Automation**: Launch installed apps, open system settings, control media playback, set alarms, compose calendar events, start Maps navigation, inspect recent notifications (`NotificationListenerService`), trigger global Accessibility actions (`ZoyaAccessibilityService`), and require explicit confirmation dialogs for sensitive commands.
- **Floating Assistant Bubble**: Draggable `WindowManager` orb (`ZoyaFloatingService`) with expandable quick HUD when `Display over other apps` is granted.
- **Security & Privacy**: Google Sign-In via Jetpack Credential Manager, zero-trust per-user Firestore rules, optional `BiometricPrompt` lock, and one-tap data deletion in Privacy & Memory settings.

## Build Instructions
1. Open the project in Android Studio (JDK 11+ / AGP 9.x) or run Gradle from the workspace root:
   ```bash
   gradle :app:assembleDebug
   ```
2. Output APK:
   ```
   app/build/outputs/apk/debug/app-debug.apk
   ```

## Installation & Device Setup
1. Download the APK via **Export ▾** in AI Studio (or copy `app/build/outputs/apk/debug/app-debug.apk` after building locally) onto your Android device (Android 7.0 / API 24+, recommended Android 12+).
2. Allow installation from unknown sources when prompted and install the APK.
3. **Pakistani Urdu Voice Setup (Recommended)**: Open Android **Settings → System / General Management → Language & input → Text-to-speech output → Google Speech Recognition and Synthesis → Install voice data**, and ensure **Urdu (Pakistan)** voice data is downloaded for the highest-quality natural Urdu female voice.
4. Grant optional permissions inside **Permissions & Privacy** only for the features you want to use (Microphone, Camera, Location for local weather, Notifications, Accessibility, and Overlay Bubble).

## API & Backend Configuration
- **Two Free AI Modes (User Choice)**:
  1. **Keyless Firebase AI Logic (Default)**: Uses `app/google-services.json` + Firebase App Check — works immediately with zero API key needed.
  2. **Personal Free Gemini API Key (BYO Key / Hybrid Auto)**: Open **Settings → Free Gemini API Key System** inside the app, tap **Get Free Gemini API Key (Google AI Studio)** (`https://aistudio.google.com/apikey`), paste your free key, and tap **Verify & Save Key**. Your key is encrypted locally via Android Keystore (AES-256-GCM) and never uploaded or hardcoded into the APK.
- **Firestore Security Rules**: Defined in `firestore.rules` and verified against `firestore.test.js`.

## Testing
- **JVM Unit & Robolectric Tests**:
  ```bash
  gradle :app:testDebugUnitTest
  ```
- **Firestore Security Rules Tests** (with Firebase Emulator running on `127.0.0.1:8085`):
  ```bash
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  ```
