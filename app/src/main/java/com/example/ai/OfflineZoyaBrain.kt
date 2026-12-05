package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.example.data.model.AutomationActionType
import com.example.data.model.ZoyaLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OfflineReply(
    val replyText: String,
    val detectedAction: ParsedAutomationIntent? = null
)

data class ParsedAutomationIntent(
    val actionType: AutomationActionType,
    val title: String,
    val targetPayload: String,
    val requiresConfirmation: Boolean = false,
    val confirmationPrompt: String = ""
)

class OfflineZoyaBrain(private val context: Context) {

    fun getDeviceTelemetrySummary(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(network)
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val connectionType = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> if (isOnline) "Connected" else "Offline"
        }

        return DeviceTelemetry(
            batteryPercent = pct,
            isCharging = isCharging,
            isOnline = isOnline,
            connectionType = connectionType
        )
    }

    fun processOffline(input: String, language: ZoyaLanguage): OfflineReply {
        val trimmed = input.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        val telemetry = getDeviceTelemetrySummary()

        // 1. Sensitive confirmation guard
        if (containsAny(lower, "pay", "payment", "transfer", "send message", "whatsapp msg", "delete file", "security setting", "bhejo", "paise")) {
            val action = ParsedAutomationIntent(
                actionType = AutomationActionType.SETTINGS,
                title = "Sensitive Action Request",
                targetPayload = trimmed,
                requiresConfirmation = true,
                confirmationPrompt = "This involves a sensitive action ($trimmed). Confirm before proceeding."
            )
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.URDU -> "یہ ایک حساس عمل ہے، براہ کرم تصدیق کریں تاکہ میں آگے بڑھ سکوں۔"
                    ZoyaLanguage.HINDI -> "यह एक संवेदनशील कार्य है, कृपया आगे बढ़ने से पहले पुष्टि करें।"
                    ZoyaLanguage.ENGLISH -> "This is a sensitive action. Please confirm before I proceed."
                    ZoyaLanguage.ROMAN_URDU -> "Yeh aik sensitive action hai. Aap confirm karein to main aagay barhoon."
                },
                detectedAction = action
            )
        }

        // 2. Greetings & Zoya personality
        if (containsAny(lower, "kya haal", "kaise ho", "kaisi ho", "salam", "assalam", "hello", "hi zoya", "hey zoya", "namaste", "کیسی ہو", "کیا حال")) {
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.URDU -> "میں بالکل ٹھیک ہوں! آج آپ کی کیا مدد کر سکتی ہوں؟"
                    ZoyaLanguage.HINDI -> "मैं बिल्कुल ठीक हूँ! आज मैं आपकी क्या मदद कर सकती हूँ?"
                    ZoyaLanguage.ENGLISH -> "I am doing great! How can I assist you today?"
                    ZoyaLanguage.ROMAN_URDU -> "Main bilkul theek hoon! Aaj aapki kya madad kar sakti hoon?"
                }
            )
        }

        // 3. Time & Date
        if (containsAny(lower, "time", "waqt", "kitne baje", "date", "tareekh", "aaj din", "وقت", "تاریخ")) {
            val timeStr = SimpleDateFormat("hh:mm a, EEE d MMM yyyy", Locale.getDefault()).format(Date())
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.URDU -> "اس وقت $timeStr ہو رہے ہیں۔"
                    ZoyaLanguage.HINDI -> "अभी $timeStr हो रहा है।"
                    ZoyaLanguage.ENGLISH -> "The current time is $timeStr."
                    ZoyaLanguage.ROMAN_URDU -> "Is waqt $timeStr ho rahe hain."
                }
            )
        }

        // 4. Battery & Connectivity
        if (containsAny(lower, "battery", "charge", "internet", "wifi", "network", "connectivity", "بیٹری")) {
            val chargeText = if (telemetry.isCharging) "charging" else "on battery"
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.URDU -> "فون کی بیٹری ${telemetry.batteryPercent}% ہے اور کنکشن ${telemetry.connectionType} ہے۔"
                    ZoyaLanguage.HINDI -> "फ़ोन की बैटरी ${telemetry.batteryPercent}% है और कनेक्शन ${telemetry.connectionType} है।"
                    ZoyaLanguage.ENGLISH -> "Battery is at ${telemetry.batteryPercent}% ($chargeText), and connectivity is ${telemetry.connectionType}."
                    ZoyaLanguage.ROMAN_URDU -> "Phone ki battery ${telemetry.batteryPercent}% hai aur network ${telemetry.connectionType} par hai."
                }
            )
        }

        // 5. Offline Math evaluation (simple expressions like 25 * 4 + 10)
        val mathResult = tryEvaluateSimpleMath(trimmed)
        if (mathResult != null) {
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.URDU -> "اس حساب کا جواب $mathResult ہے۔"
                    ZoyaLanguage.HINDI -> "इसका उत्तर $mathResult है।"
                    ZoyaLanguage.ENGLISH -> "The answer is $mathResult."
                    ZoyaLanguage.ROMAN_URDU -> "Iska jawab $mathResult hai."
                }
            )
        }

        // 6. Offline Automation Intents
        if (containsAny(lower, "alarm", "wake me", "uthana", "الارم")) {
            val hourMin = extractHourMinute(lower)
            val payload = if (hourMin != null) "${hourMin.first}:${hourMin.second}" else "07:00"
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.URDU -> "جی، میں $payload کا الارم سیٹ کر رہی ہوں۔"
                    ZoyaLanguage.ENGLISH -> "Setting an alarm for $payload."
                    else -> "Ji, main $payload ka alarm set kar rahi hoon."
                },
                detectedAction = ParsedAutomationIntent(
                    actionType = AutomationActionType.ALARM,
                    title = "Set Alarm ($payload)",
                    targetPayload = payload
                )
            )
        }

        if (containsAny(lower, "open ", "kholo", "launch ", "start ")) {
            val target = lower
                .replace("zoya", "")
                .replace("please", "")
                .replace("open", "")
                .replace("kholo", "")
                .replace("launch", "")
                .replace("start", "")
                .trim()
            if (target.isNotBlank()) {
                val isSettings = containsAny(target, "setting", "wifi", "bluetooth", "display", "sound")
                return OfflineReply(
                    replyText = when (language) {
                        ZoyaLanguage.URDU -> "جی، میں $target کھول رہی ہوں۔"
                        ZoyaLanguage.ENGLISH -> "Opening $target now."
                        else -> "Ji bilkul, main $target khol rahi hoon."
                    },
                    detectedAction = ParsedAutomationIntent(
                        actionType = if (isSettings) AutomationActionType.SETTINGS else AutomationActionType.OPEN_APP,
                        title = "Open $target",
                        targetPayload = target
                    )
                )
            }
        }

        if (containsAny(lower, "music", "play", "pause", "next song", "gaana", "song")) {
            val mediaCmd = when {
                "next" in lower || "agla" in lower -> "NEXT"
                "prev" in lower || "pichla" in lower -> "PREVIOUS"
                "pause" in lower || "stop" in lower || "band" in lower -> "PAUSE"
                else -> "PLAY_PAUSE"
            }
            return OfflineReply(
                replyText = when (language) {
                    ZoyaLanguage.ENGLISH -> "Controlling media playback ($mediaCmd)."
                    else -> "Ji, music playback control kar rahi hoon."
                },
                detectedAction = ParsedAutomationIntent(
                    actionType = AutomationActionType.MEDIA,
                    title = "Media: $mediaCmd",
                    targetPayload = mediaCmd
                )
            )
        }

        if (containsAny(lower, "navigate", "directions", "route", "map", "rasta")) {
            val dest = trimmed.replace(Regex("(?i)(zoya|navigate to|directions to|map|rasta batao|take me to)"), "").trim()
            return OfflineReply(
                replyText = if (language == ZoyaLanguage.ENGLISH) "Starting navigation to $dest." else "Ji, $dest ki navigation shuru kar rahi hoon.",
                detectedAction = ParsedAutomationIntent(
                    actionType = AutomationActionType.NAVIGATION,
                    title = "Navigate to ${dest.ifBlank { "destination" }}",
                    targetPayload = dest.ifBlank { "Islamabad" }
                )
            )
        }

        // Default offline fallback message
        return OfflineReply(
            replyText = when (language) {
                ZoyaLanguage.URDU -> "میں اس وقت آف لائن موڈ میں ہوں۔ میں وقت، بیٹری، حساب، الارم، ایپس کھولنے اور مقامی کمانڈز میں مدد کر سکتی ہوں۔ مکمل Gemini AI کے لیے انٹرنیٹ سے منسلک ہوں۔"
                ZoyaLanguage.HINDI -> "मैं अभी ऑफ़लाइन मोड में हूँ। मैं समय, बैटरी, गणित, अलार्म और लोकल कमांड में मदद कर सकती हूँ।"
                ZoyaLanguage.ENGLISH -> "I am currently in Offline Basic Mode. I can check time, battery, math, alarms, media, and open apps. Connect to the internet for full Gemini AI."
                ZoyaLanguage.ROMAN_URDU -> "Main is waqt Offline Basic Mode mein hoon. Main time, battery, math, alarm aur apps open karne mein madad kar sakti hoon. Full Gemini AI ke liye internet connect karein."
            }
        )
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }

    private fun extractHourMinute(text: String): Pair<Int, Int>? {
        val match = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje)?\b""").find(text) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val meridiem = match.groupValues[3]
        if (meridiem == "pm" && hour in 1..11) hour += 12
        if (meridiem == "am" && hour == 12) hour = 0
        return if (hour in 0..23 && minute in 0..59) hour to minute else null
    }

    private fun tryEvaluateSimpleMath(expr: String): String? {
        val cleaned = expr.lowercase(Locale.ROOT)
            .replace("what is", "")
            .replace("calculate", "")
            .replace("solve", "")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("x", "*")
            .replace("divided by", "/")
            .replace("?", "")
            .trim()
        val match = Regex("""^(-?\d+(?:\.\d+)?)\s*([+\-*/])\s*(-?\d+(?:\.\d+)?)$""").matchEntire(cleaned)
            ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "undefined (division by zero)"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
    }
}

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isOnline: Boolean,
    val connectionType: String
)
