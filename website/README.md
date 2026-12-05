# Zoya AI Website (`website/`)

This is a standalone, fully customizable static website explaining how **Zoya AI** works, featuring an interactive Urdu/English voice & command simulator, dark/light themes, a live **Customize Site** drawer, and an APK download section.

## Customizing the Website
- **Live in Browser**: Click **Customize Site** in the top navigation bar, edit any headline, greeting, colors, or APK download URL, and click **Download config.js** to export your updated configuration.
- **Direct Code Edit**: Open `website/config.js` and edit `window.ZOYA_DEFAULT_CONFIG`.

## Hosting & Linking Your Zoya APK
Because `app-debug.apk` is ~116 MB (with bundled ML Kit and CameraX native libraries):
1. Export the APK from AI Studio (**Export ▾ → Download APK**) or download the `ZoyaAI-debug-apk` artifact from GitHub Actions (`.github/workflows/android-build.yml`).
2. Host the `website/` folder on **GitHub Pages**, **Netlify**, **Vercel**, or **Firebase Hosting**.
3. Upload your APK to **GitHub Releases**, **Google Drive**, or directly alongside `index.html` as `ZoyaAI-debug.apk` (on hosts without a 100 MB per-file limit), and set `apkDownloadUrl` in `website/config.js`.
