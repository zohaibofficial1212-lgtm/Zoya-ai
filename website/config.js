/**
 * ZOYA AI WEBSITE CONFIGURATION
 * Edit any value below—or use the live "Customize Site" panel on the website
 * and click "Download config.js" to save your changes!
 */
window.ZOYA_DEFAULT_CONFIG = {
  brandName: "ZOYA AI",
  tagline: "Personal JARVIS-Inspired Android AI Assistant",
  heroTitle: "Meet Zoya — Your Natural Pakistani Urdu AI Companion",
  heroGreeting: "Assalam-o-Alaikum! Main bilkul theek hoon — aaj aapki kya madad kar sakti hoon?",
  heroSubtitle:
    "Natural Pakistani Urdu & English voice, Hybrid Gemini AI + Free API Key system, CameraX hand gesture control, Vision OCR, Android phone automation, and a floating JARVIS HUD orb.",

  // Appearance & Theme
  themeMode: "dark", // "dark" | "light"
  accentPrimary: "#00e5ff",
  accentSecondary: "#38bdf8",
  backgroundDeep: "#040916",

  // APK Download & Links
  // After exporting the APK from AI Studio (Export -> Download APK) or GitHub Releases,
  // place ZoyaAI-debug.apk next to index.html on your web host or paste a direct URL below:
  apkDownloadUrl: "https://github.com/zohaibofficial1212-lgtm/Zoya-ai/releases/download/latest/ZoyaAI-debug.apk",
  apkVersion: "v1.0.0 (Debug Build)",
  apkRequirements: "Android 7.0+ (API 24+) • Recommended Android 12+",
  apkSizeLabel: "~115 MB (Universal ABI + ML Kit + CameraX)",
  githubRepoUrl: "https://github.com/zohaibofficial1212-lgtm/Zoya-ai",
  contactEmail: "zohaibofficial1212@gmail.com",

  // Feature Highlights (Customizable)
  features: [
    {
      icon: "🎙️",
      badge: "ZERO PAID VOICE APIS",
      title: "Natural Female Pakistani Urdu Voice",
      summary:
        "Speaks Urdu (ur-PK), Roman Urdu, Hindi, and English with natural pacing, voice selector, pitch/speed sliders, and continuous hands-free conversation."
    },
    {
      icon: "🧠",
      badge: "HYBRID + OFFLINE",
      title: "Gemini AI Brain & Free API Key System",
      summary:
        "Works out-of-the-box via keyless Firebase AI Logic or your own free Google AI Studio API key (AES-256 encrypted on device), plus instant Offline Basic Mode."
    },
    {
      icon: "🖐️",
      badge: "CAMERAX TRACKING",
      title: "Hand Gesture Scanner & Calibration",
      summary:
        "Open Palm activates gesture mode, Thumbs Up confirms actions, Peace Sign triggers shortcuts, and Swipes/Pinch navigate screens with calibration."
    },
    {
      icon: "👁️",
      badge: "ML KIT + VISION AI",
      title: "Camera Vision & Instant OCR",
      summary:
        "Reads visible text with ML Kit OCR, identifies everyday items, answers questions about camera frames or Photo Picker images, and avoids medical claims."
    },
    {
      icon: "⚡",
      badge: "SAFETY GUARDED",
      title: "Full Android Phone Automation",
      summary:
        "Launches apps, toggles settings, controls media, sets alarms/calendar events, starts Maps navigation, reads permitted notifications, and confirms sensitive actions."
    },
    {
      icon: "🫧",
      badge: "FLOATING HUD",
      title: "Always-Ready Floating Orb & Privacy",
      summary:
        "Draggable overlay bubble with quick HUD panel, Google Sign-In zero-trust cloud sync, optional Biometric lock, and one-tap data deletion."
    }
  ]
};
