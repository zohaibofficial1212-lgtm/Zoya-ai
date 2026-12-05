package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WeatherReport(
    val locationName: String,
    val temperatureC: Double,
    val windSpeedKmh: Double,
    val conditionLabel: String,
    val isFallbackLocation: Boolean
)

data class WebSearchResult(
    val query: String,
    val title: String,
    val summary: String,
    val sourceUrl: String
)

class WebAndWeatherService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeather(
        latitude: Double?,
        longitude: Double?,
        locationLabel: String?
    ): Result<WeatherReport> = withContext(Dispatchers.IO) {
        try {
            val isFallback = latitude == null || longitude == null
            val lat = latitude ?: 33.6844 // Islamabad default if location permission not granted
            val lon = longitude ?: 73.0479
            val label = locationLabel?.takeIf { it.isNotBlank() }
                ?: if (isFallback) "Islamabad (Default)" else "Current Location"

            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Weather HTTP ${response.code}"))
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val current = json.getJSONObject("current_weather")
                val temp = current.getDouble("temperature")
                val wind = current.getDouble("windspeed")
                val code = current.optInt("weathercode", 0)
                Result.success(
                    WeatherReport(
                        locationName = label,
                        temperatureC = temp,
                        windSpeedKmh = wind,
                        conditionLabel = decodeWmoWeatherCode(code),
                        isFallbackLocation = isFallback
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchWebSummary(query: String): Result<WebSearchResult> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", "ZoyaAI-Android/1.0")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val abstractText = json.optString("AbstractText").trim()
                        val heading = json.optString("Heading").trim()
                        val url = json.optString("AbstractURL").trim()
                        if (abstractText.isNotBlank()) {
                            return@withContext Result.success(
                                WebSearchResult(
                                    query = query,
                                    title = heading.ifBlank { query },
                                    summary = abstractText,
                                    sourceUrl = url.ifBlank { "https://duckduckgo.com/?q=$encoded" }
                                )
                            )
                        }
                    }
                }
            }

            // Fallback to Wikipedia REST summary
            val wikiSlug = URLEncoder.encode(query.trim().replace(" ", "_"), "UTF-8")
            val wikiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$wikiSlug"
            val wikiReq = Request.Builder()
                .url(wikiUrl)
                .header("User-Agent", "ZoyaAI-Android/1.0")
                .get()
                .build()

            client.newCall(wikiReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val extract = json.optString("extract").trim()
                    val title = json.optString("title").trim()
                    val pageUrl = json.optJSONObject("content_urls")
                        ?.optJSONObject("desktop")
                        ?.optString("page")
                        .orEmpty()
                    if (extract.isNotBlank()) {
                        return@withContext Result.success(
                            WebSearchResult(
                                query = query,
                                title = title.ifBlank { query },
                                summary = extract,
                                sourceUrl = pageUrl.ifBlank { "https://duckduckgo.com/?q=$encoded" }
                            )
                        )
                    }
                }
            }

            Result.success(
                WebSearchResult(
                    query = query,
                    title = query,
                    summary = "Live instant summary unavailable for this exact phrase. Tap 'Open in Browser' or ask Zoya with Gemini.",
                    sourceUrl = "https://duckduckgo.com/?q=$encoded"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeWmoWeatherCode(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light Drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Clear"
    }
}
