(function () {
  const STORAGE_KEY = "zoya_website_custom_config_v1";

  const MODULE_DOCS = {
    voice: {
      badge: "MODULE 1 • PAKISTANI URDU VOICE",
      title: "Natural Female Pakistani Urdu, Roman Urdu, Hindi & English Voice",
      summary:
        "Zoya prioritizes natural conversational speech without requiring any paid third-party TTS APIs. It selects the highest-quality on-device Urdu/South Asian female voice available, adds conversational phrasing pauses, and supports hands-free SpeechRecognizer continuous listening.",
      steps: [
        {
          title: "Smart Voice Selection (ZoyaVoiceEngine)",
          desc: "Scans Android TextToSpeech installed voices, prioritizing ur-PK, ur-IN, and natural female South Asian profiles."
        },
        {
          title: "Natural Pauses & Speed/Pitch Tuning",
          desc: "Splits punctuation cleanly and lets you tune Speaking Speed (0.7x–1.6x) and Pitch (0.8x–1.3x) live in Account & Settings."
        },
        {
          title: "Continuous Hands-Free Loop",
          desc: "When enabled on the Voice Console, Zoya listens after finishing her reply so you can converse naturally."
        }
      ],
      code: `// Voice Engine Priority (ZoyaVoiceEngine.kt)
1. Prefer Google/System ur-PK female offline voice pack
2. Fallback gracefully to ur / hi-IN / en-PK / en-US
3. SpeechRecognizer listens in ur-PK, hi-IN, or en-US
4. Zero paid TTS API keys required`
    },
    brain: {
      badge: "MODULE 2 • HYBRID AI + FREE API KEY",
      title: "Firebase AI Logic + Encrypted Free Gemini Key + Offline Brain",
      summary:
        "Zoya gives you three flexible modes: built-in keyless Firebase AI Logic (Gemini 4 Hydrogen with Gemini 3.5 Flash-Lite failover), your own free Google AI Studio Gemini API Key encrypted locally via Android Keystore AES-256-GCM, or an Offline Basic Mode when disconnected.",
      steps: [
        {
          title: "Keyless Default + Free API Key Option",
          desc: "Verify & save any free Google AI Studio key in Settings -> Free Gemini API Key System, or switch to Smart Auto Hybrid."
        },
        {
          title: "Live Web Search & Open-Meteo Weather",
          desc: "Injects real-time local weather and Wikipedia/DuckDuckGo context before streaming Gemini responses."
        },
        {
          title: "Offline Basic Assistant (OfflineZoyaBrain)",
          desc: "Answers Urdu/English greetings, battery & connectivity checks, time/date, arithmetic math, and local app/alarm commands without internet."
        }
      ],
      code: `// Routing Pipeline (ZoyaAiBrain.kt)
- FIREBASE_FREE -> Firebase.ai (App Check attested)
- CUSTOM_GEMINI_KEY -> generativelanguage.googleapis.com (SSE)
- AUTO_HYBRID -> Free API Key first -> Firebase failover
- OFFLINE -> OfflineZoyaBrain (local time, math, battery, intents)`
    },
    gestures: {
      badge: "MODULE 3 • CAMERAX HAND GESTURES",
      title: "Real-Time Hand Tracking, Calibration & Shortcut Mapping",
      summary:
        "Using Android CameraX ImageAnalysis, Zoya tracks hand posture, motion, and finger spread in real time. Each gesture can be calibrated to your lighting/hand size and mapped to assistant actions.",
      steps: [
        {
          title: "Six Supported Gestures",
          desc: "Open Palm (activate gesture mode), Thumbs Up (confirm pending action), Peace Sign (voice shortcut), Swipe Left/Right (navigate), Pinch (media play/pause)."
        },
        {
          title: "Calibration & Gemini Vision Verification",
          desc: "Calibrate individual gestures and optionally snap a frame to double-check posture with Gemini Vision."
        },
        {
          title: "Honest Permission Handling",
          desc: "Displays an explicit unavailability notice when camera hardware is missing or Camera permission is denied."
        }
      ],
      code: `// Supported Gesture Mappings (ZoyaModels.kt)
OPEN_PALM   -> ACTIVATE_GESTURE_MODE
THUMBS_UP   -> CONFIRM_ACTION
PEACE_SIGN  -> OPEN_VOICE
SWIPE_LEFT  -> NEXT_SCREEN
SWIPE_RIGHT -> PREV_SCREEN
PINCH       -> PLAY_PAUSE_MEDIA`
    },
    vision: {
      badge: "MODULE 4 • CAMERA VISION & OCR",
      title: "User-Controlled CameraX + ML Kit OCR + Multimodal Gemini Vision",
      summary:
        "Zoya combines fast on-device ML Kit Text Recognition & Image Labeling with Gemini multimodal reasoning so you can ask questions about surroundings, documents, or images chosen with the zero-permission Android Photo Picker.",
      steps: [
        {
          title: "Visible Live Indicator",
          desc: "Camera preview only activates on user request and always shows a clear live camera active badge."
        },
        {
          title: "On-Device OCR + Cloud Vision",
          desc: "Works offline via ML Kit labels/text extraction, and enriches answers with Gemini Vision when online."
        },
        {
          title: "Strict Medical Honesty",
          desc: "Never claims to perform medical X-rays or diagnose diseases through a phone camera."
        }
      ],
      code: `// Vision Stack (ZoyaVisionAnalyzer.kt)
1. CameraX Preview + ImageCapture OR Photo Picker (0 storage perms)
2. On-device ML Kit TextRecognition + ImageLabeler
3. Scale bitmap <= 1024px -> Gemini Vision multimodal Q&A
4. Spoken response read aloud in chosen language`
    },
    automation: {
      badge: "MODULE 5 • PHONE AUTOMATION",
      title: "Android Intents, Accessibility Actions & Sensitive Safety Guard",
      summary:
        "Execute real phone tasks via official Android APIs and user-approved services—while strictly enforcing confirmation dialogs before sensitive actions.",
      steps: [
        {
          title: "Apps, Settings, Media, Alarms, Calendar & Maps",
          desc: "Launches installed apps, opens Wi-Fi/Bluetooth/TTS settings, dispatches media keys, sets Clock alarms, opens Calendar composer, and starts Maps navigation."
        },
        {
          title: "Optional Accessibility & Notification Services",
          desc: "When enabled by you in Android Settings, supports Home/Back/Recents/Screenshot actions and reads recent notification summaries."
        },
        {
          title: "Confirmation Dialog Guard",
          desc: "Requests involving payments, sending messages, deleting files, or changing security settings always pause for explicit confirmation."
        }
      ],
      code: `// Safety Guardrail (OfflineZoyaBrain + ZoyaAiBrain)
if (action in [PAYMENT, SEND_MESSAGE, DELETE_FILE, SECURITY]) {
    requiresConfirmation = true // Displays modal confirmation dialog
}`
    },
    privacy: {
      badge: "MODULE 6 • FLOATING ORB & PRIVACY",
      title: "Draggable Floating Bubble, Biometric Lock & Zero-Trust Cloud Sync",
      summary:
        "Keep Zoya accessible anywhere on your phone via an overlay orb, while protecting your conversations, notes, memories, and API key with industry-standard Android security.",
      steps: [
        {
          title: "Floating Assistant Orb (ZoyaFloatingService)",
          desc: "Foreground service (`specialUse`) with `SYSTEM_ALERT_WINDOW` permission—drag anywhere, tap to expand quick HUD, or minimize cleanly."
        },
        {
          title: "Google Sign-In + Zero-Trust Firestore Rules",
          desc: "Uses Credential Manager Google Sign-In and strict per-user Firestore rules (`request.auth.uid == userId`)."
        },
        {
          title: "Biometric Lock & AES-256 Key Encryption",
          desc: "Optional BiometricPrompt lock on launch, AES-256-GCM local encryption for personal Gemini keys, and one-tap wipe buttons."
        }
      ],
      code: `// Security Layers
- Auth: Jetpack Credential Manager (Google Sign-In)
- Cloud DB: Zero-trust Firestore rules per authenticated UID
- API Key: AndroidKeyStore AES/GCM/NoPadding (never in Firestore)
- Device Lock: BiometricPrompt (Fingerprint / Face / PIN)`
    }
  };

  function loadConfig() {
    const base = structuredClone(window.ZOYA_DEFAULT_CONFIG);
    if (window.location.hostname.endsWith(".github.io")) {
      const owner = window.location.hostname.split(".")[0];
      const segments = window.location.pathname.split("/").filter(Boolean);
      const repoSlug = segments[0] ? `${owner}/${segments[0]}` : "";
      if (repoSlug) {
        if (!base.githubRepoUrl || base.githubRepoUrl === "https://github.com/") {
          base.githubRepoUrl = `https://github.com/${repoSlug}`;
        }
        if (!base.apkDownloadUrl || base.apkDownloadUrl === "./ZoyaAI-debug.apk") {
          base.apkDownloadUrl = `https://github.com/${repoSlug}/releases/download/latest/ZoyaAI-debug.apk`;
        }
      }
    }
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved) {
        return { ...base, ...JSON.parse(saved) };
      }
    } catch (_) {}
    return base;
  }

  let currentConfig = loadConfig();

  function applyConfig(cfg) {
    document.body.classList.toggle("theme-light", cfg.themeMode === "light");
    const root = document.documentElement.style;
    root.setProperty("--accent-primary", cfg.accentPrimary);
    root.setProperty("--accent-secondary", cfg.accentSecondary);
    if (cfg.themeMode !== "light") {
      root.setProperty("--bg-deep", cfg.backgroundDeep || "#040916");
    }

    document.getElementById("navBrand").textContent = cfg.brandName;
    document.getElementById("footerBrand").textContent = cfg.brandName;
    document.getElementById("heroTagline").textContent = cfg.tagline;
    document.getElementById("heroTitle").textContent = cfg.heroTitle;
    document.getElementById("heroGreeting").textContent = cfg.heroGreeting;
    document.getElementById("heroSubtitle").textContent = cfg.heroSubtitle;
    document.getElementById("heroMeta").textContent = `${cfg.apkRequirements} • ${cfg.apkSizeLabel}`;
    document.getElementById("apkVersionBadge").textContent = cfg.apkVersion;
    document.getElementById("apkMetaLine").textContent = `${cfg.apkRequirements} • ${cfg.apkSizeLabel}`;

    const apkBtn = document.getElementById("apkDownloadAnchor");
    apkBtn.href = cfg.apkDownloadUrl || "#download-apk";

    const ghBtn = document.getElementById("githubAnchor");
    ghBtn.href = cfg.githubRepoUrl || "https://github.com/";

    const emailEl = document.getElementById("footerEmail");
    emailEl.href = `mailto:${cfg.contactEmail}`;
    emailEl.textContent = cfg.contactEmail;

    renderFeatures(cfg.features);
    syncCustomizerInputs(cfg);
  }

  function renderFeatures(features) {
    const grid = document.getElementById("featuresGrid");
    grid.innerHTML = "";
    features.forEach((f) => {
      const card = document.createElement("article");
      card.className = "card";
      card.innerHTML = `
        <span class="card-badge">${escapeHtml(f.badge)}</span>
        <h3>${escapeHtml(f.icon)} ${escapeHtml(f.title)}</h3>
        <p>${escapeHtml(f.summary)}</p>
      `;
      grid.appendChild(card);
    });
  }

  function renderModule(moduleKey) {
    const mod = MODULE_DOCS[moduleKey] || MODULE_DOCS.voice;
    document.getElementById("modBadge").textContent = mod.badge;
    document.getElementById("modTitle").textContent = mod.title;
    document.getElementById("modSummary").textContent = mod.summary;
    document.getElementById("modCode").textContent = mod.code;

    const stepsWrap = document.getElementById("modSteps");
    stepsWrap.innerHTML = "";
    mod.steps.forEach((s, idx) => {
      const div = document.createElement("div");
      div.className = "flow-step";
      div.innerHTML = `
        <div class="step-num">${idx + 1}</div>
        <div><strong>${escapeHtml(s.title)}:</strong> ${escapeHtml(s.desc)}</div>
      `;
      stepsWrap.appendChild(div);
    });
  }

  function speakText(text, langKey) {
    const ring = document.getElementById("coreRingWrap");
    if (!("speechSynthesis" in window)) return;
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(text);
    const voices = window.speechSynthesis.getVoices();

    const targetBcp = langKey === "URDU" || langKey === "ROMAN_URDU"
      ? "ur-PK"
      : langKey === "HINDI"
        ? "hi-IN"
        : "en-US";
    utter.lang = targetBcp;
    const match =
      voices.find((v) => v.lang.toLowerCase().startsWith(targetBcp.toLowerCase())) ||
      voices.find((v) => v.lang.toLowerCase().startsWith(targetBcp.slice(0, 2))) ||
      voices.find((v) => /female|woman|zira|samantha|heera|kalpana|uzma|asad/i.test(v.name));
    if (match) utter.voice = match;
    utter.pitch = 1.06;
    utter.rate = 0.98;

    utter.onstart = () => ring.classList.add("speaking");
    utter.onend = () => ring.classList.remove("speaking");
    utter.onerror = () => ring.classList.remove("speaking");
    window.speechSynthesis.speak(utter);
  }

  function evaluateDemoCommand(input, lang) {
    const trimmed = (input || "").trim();
    const lower = trimmed.toLowerCase();

    if (/pay|transfer|send message|delete|security|paise|bhejo/.test(lower)) {
      const reply = {
        URDU: "یہ ایک حساس عمل ہے، براہ کرم تصدیق کریں تاکہ میں آگے بڑھ سکوں۔",
        HINDI: "यह एक संवेदनशील कार्य है, कृपया आगे बढ़ने से पहले पुष्टि करें।",
        ENGLISH: "This is a sensitive action. Please confirm in the safety dialog before I proceed.",
        ROMAN_URDU: "Yeh aik sensitive action hai. Aap confirm karein to main aagay barhoon."
      }[lang];
      return { reply, badge: "SAFETY GUARD: Confirmation dialog required before execution" };
    }

    if (/kya haal|kaise ho|kaisi ho|salam|assalam|hello|hi|hey|namaste/.test(lower)) {
      const reply = {
        URDU: "میں بالکل ٹھیک ہوں! آج آپ کی کیا مدد کر سکتی ہوں؟",
        HINDI: "मैं बिल्कुल ठीक हूँ! आज मैं आपकी क्या मदद कर सकती हूँ?",
        ENGLISH: "I am doing great! How can I assist you today?",
        ROMAN_URDU: "Main bilkul theek hoon! Aaj aapki kya madad kar sakti hoon?"
      }[lang];
      return { reply, badge: "VOICE PERSONALITY: Pakistani Urdu conversational reply" };
    }

    const mathMatch = lower.replace(/what is|calculate|solve/g, "").trim().match(/^(-?\d+(?:\.\d+)?)\s*([+\-*/x])\s*(-?\d+(?:\.\d+)?)$/);
    if (mathMatch) {
      const a = parseFloat(mathMatch[1]);
      const op = mathMatch[2] === "x" ? "*" : mathMatch[2];
      const b = parseFloat(mathMatch[3]);
      const ans = op === "+" ? a + b : op === "-" ? a - b : op === "*" ? a * b : b !== 0 ? a / b : "undefined";
      const reply = {
        URDU: `اس حساب کا جواب ${ans} ہے۔`,
        HINDI: `इसका उत्तर ${ans} है।`,
        ENGLISH: `The answer is ${ans}.`,
        ROMAN_URDU: `Iska jawab ${ans} hai.`
      }[lang];
      return { reply, badge: "OFFLINE MATH ENGINE: Instant local computation" };
    }

    if (/alarm|wake me|uthana/.test(lower)) {
      const reply = {
        URDU: "جی، میں 06:30 کا الارم سیٹ کر رہی ہوں۔",
        HINDI: "जी, मैं 06:30 का अलार्म सेट कर रही हूँ।",
        ENGLISH: "Opening Clock to set an alarm for 06:30 AM.",
        ROMAN_URDU: "Ji, main 06:30 ka alarm set kar rahi hoon."
      }[lang];
      return { reply, badge: "AUTOMATION INTENT: AlarmClock.ACTION_SET_ALARM (06:30)" };
    }

    const fallback = {
      URDU: "سمجھ گئی! اینڈرائیڈ ایپ میں Gemini AI اس سوال کا مکمل جواب دے گا اور ضروری فون ایکشن چلائے گا۔",
      HINDI: "समझ गई! Android ऐप में Gemini AI इसका पूरा उत्तर देगा और फ़ोन कमांड चलाएगा।",
      ENGLISH: "Got it! Inside the Zoya Android app, Gemini AI answers this live and triggers any matching phone automation.",
      ROMAN_URDU: "Samajh gayi! Zoya Android app mein Gemini AI iska mukammal jawab dega aur phone action execute karega."
    }[lang];
    return { reply: fallback, badge: "ONLINE GEMINI PIPELINE: Ready in Zoya Android App" };
  }

  function syncCustomizerInputs(cfg) {
    document.getElementById("cfgBrandName").value = cfg.brandName;
    document.getElementById("cfgTagline").value = cfg.tagline;
    document.getElementById("cfgHeroTitle").value = cfg.heroTitle;
    document.getElementById("cfgHeroGreeting").value = cfg.heroGreeting;
    document.getElementById("cfgHeroSubtitle").value = cfg.heroSubtitle;
    document.getElementById("cfgApkUrl").value = cfg.apkDownloadUrl;
    document.getElementById("cfgApkVersion").value = cfg.apkVersion;
    document.getElementById("cfgGithubUrl").value = cfg.githubRepoUrl;
    document.getElementById("cfgEmail").value = cfg.contactEmail;
    document.getElementById("cfgAccentPrimary").value = cfg.accentPrimary;
    document.getElementById("cfgAccentSecondary").value = cfg.accentSecondary;
  }

  function saveConfig(next) {
    currentConfig = next;
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
    } catch (_) {}
    applyConfig(next);
  }

  function escapeHtml(str) {
    return String(str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  // Event Wiring
  document.addEventListener("DOMContentLoaded", () => {
    applyConfig(currentConfig);
    renderModule("voice");

    document.querySelectorAll(".tab-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
        btn.classList.add("active");
        renderModule(btn.dataset.module);
      });
    });

    document.getElementById("themeToggleBtn").addEventListener("click", () => {
      saveConfig({
        ...currentConfig,
        themeMode: currentConfig.themeMode === "light" ? "dark" : "light"
      });
    });

    document.getElementById("heroSpeakBtn").addEventListener("click", () => {
      speakText(currentConfig.heroGreeting, "ROMAN_URDU");
    });

    const runDemo = (text) => {
      const lang = document.getElementById("demoLangSelect").value;
      const out = evaluateDemoCommand(text, lang);
      document.getElementById("demoReplyText").textContent = out.reply;
      document.getElementById("demoIntentBadge").textContent = out.badge;
      speakText(out.reply, lang);
    };

    document.getElementById("demoSendBtn").addEventListener("click", () => {
      const val = document.getElementById("demoCommandInput").value;
      runDemo(val || "Zoya, kya haal hai?");
    });

    document.querySelectorAll(".quick-prompt").forEach((btn) => {
      btn.addEventListener("click", () => {
        const p = btn.dataset.prompt;
        document.getElementById("demoCommandInput").value = p;
        runDemo(p);
      });
    });

    document.getElementById("demoMicBtn").addEventListener("click", () => {
      const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
      if (!SpeechRec) {
        document.getElementById("demoIntentBadge").textContent =
          "Browser SpeechRecognition unavailable here; use Chrome or type your command above.";
        return;
      }
      const rec = new SpeechRec();
      const lang = document.getElementById("demoLangSelect").value;
      rec.lang = lang === "HINDI" ? "hi-IN" : lang === "ENGLISH" ? "en-US" : "ur-PK";
      rec.onresult = (e) => {
        const transcript = e.results[0][0].transcript;
        document.getElementById("demoCommandInput").value = transcript;
        runDemo(transcript);
      };
      rec.start();
    });

    document.getElementById("checkApkHostBtn").addEventListener("click", () => {
      const box = document.getElementById("apkHostHelp");
      box.style.display = box.style.display === "none" ? "block" : "none";
    });

    const backdrop = document.getElementById("customizerBackdrop");
    document.getElementById("openCustomizerBtn").addEventListener("click", () => {
      backdrop.classList.add("open");
      backdrop.setAttribute("aria-hidden", "false");
    });
    document.getElementById("closeCustomizerBtn").addEventListener("click", () => {
      backdrop.classList.remove("open");
      backdrop.setAttribute("aria-hidden", "true");
    });

    const bindings = [
      ["cfgBrandName", "brandName"],
      ["cfgTagline", "tagline"],
      ["cfgHeroTitle", "heroTitle"],
      ["cfgHeroGreeting", "heroGreeting"],
      ["cfgHeroSubtitle", "heroSubtitle"],
      ["cfgApkUrl", "apkDownloadUrl"],
      ["cfgApkVersion", "apkVersion"],
      ["cfgGithubUrl", "githubRepoUrl"],
      ["cfgEmail", "contactEmail"],
      ["cfgAccentPrimary", "accentPrimary"],
      ["cfgAccentSecondary", "accentSecondary"]
    ];
    bindings.forEach(([elId, key]) => {
      document.getElementById(elId).addEventListener("input", (e) => {
        saveConfig({ ...currentConfig, [key]: e.target.value });
      });
    });

    document.getElementById("downloadConfigBtn").addEventListener("click", () => {
      const content =
        "window.ZOYA_DEFAULT_CONFIG = " + JSON.stringify(currentConfig, null, 2) + ";\n";
      const blob = new Blob([content], { type: "application/javascript" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "config.js";
      a.click();
      URL.revokeObjectURL(url);
    });

    document.getElementById("resetConfigBtn").addEventListener("click", () => {
      localStorage.removeItem(STORAGE_KEY);
      currentConfig = structuredClone(window.ZOYA_DEFAULT_CONFIG);
      applyConfig(currentConfig);
    });
  });
})();
