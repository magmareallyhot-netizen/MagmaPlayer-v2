package com.magma.player.weather

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.time.ZoneId
import javax.net.ssl.HttpsURLConnection

internal object OpenMeteo {
    suspend fun cities(name: String): List<WeatherPlace> {
        val query = Uri.parse("https://geocoding-api.open-meteo.com/v1/search").buildUpon()
            .appendQueryParameter("name", name)
            .appendQueryParameter("count", "12")
            .appendQueryParameter("language", "it")
            .build()
        return request(query).optJSONArray("results").objects()
            .filter { it.optString("feature_code").startsWith("PPL") }
            .take(8)
            .map {
                val label = listOf(it.getString("name"), it.optString("admin1"), it.optString("country"))
                    .filter(String::isNotBlank).distinct().joinToString(", ")
                WeatherPlace(label, it.getDouble("latitude"), it.getDouble("longitude"))
            }
    }

    suspend fun forecast(place: WeatherPlace): JSONObject {
        val query = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
            .appendQueryParameter("latitude", place.latitude.toString())
            .appendQueryParameter("longitude", place.longitude.toString())
            .appendQueryParameter("timezone", "auto")
            .appendQueryParameter("timeformat", "unixtime")
            .appendQueryParameter("forecast_days", "3")
            .appendQueryParameter("current", "temperature_2m,relative_humidity_2m,is_day,rain,showers," +
                "snowfall,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m")
            .appendQueryParameter("hourly", "weather_code,precipitation_probability,visibility")
            .appendQueryParameter("daily", "sunrise,sunset")
            .build()
        return request(query)
    }

    fun parse(place: WeatherPlace, fetchedAt: Long, response: JSONObject): WeatherSnapshot {
        val current = response.getJSONObject("current")
        val code = current.getInt("weather_code")
        val observedAt = current.getLong("time")
        val interval = current.getInt("interval").also { require(it in 1..3600) }
        val rate = 3600.0 / interval
        val rain = (current.getDouble("rain") + current.getDouble("showers")) * rate
        val snow = current.getDouble("snowfall") * rate
        val gusts = current.getDouble("wind_gusts_10m")
        val clouds = current.getInt("cloud_cover")
        val hourly = response.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val visibility = hourly.optJSONArray("visibility")
        val hourIndex = (0 until times.length()).lastOrNull { times.getLong(it) <= observedAt }
        val condition = WeatherClassifier.classify(code, clouds, rain, snow,
            hourIndex?.let { visibility?.optDouble(it)?.takeIf(Double::isFinite) }, gusts)
        val hourlyCodes = hourly.getJSONArray("weather_code")
        val chances = hourly.optJSONArray("precipitation_probability")
        val forecast = (0 until times.length()).asSequence()
            .filter { times.getLong(it) > observedAt && !hourlyCodes.isNull(it) }
            .take(24)
            .map { index ->
                val hourlyCode = hourlyCodes.getInt(index)
                ForecastHour(times.getLong(index), WeatherClassifier.classify(hourlyCode, clouds = 100),
                    chances?.optInt(index, -1)?.takeIf { it in 0..100 })
            }.toList()
        val daily = response.getJSONObject("daily")
        val rises = daily.getJSONArray("sunrise")
        val sets = daily.getJSONArray("sunset")
        val solar = (0 until rises.length()).mapNotNull { index ->
            val start = rises.optLong(index)
            val end = sets.optLong(index)
            if (start > 0 && end > start) SolarDay(start, end) else null
        }
        return WeatherSnapshot(place, fetchedAt, observedAt, code, condition,
            current.getDouble("temperature_2m"), rain, snow, clouds,
            current.getInt("relative_humidity_2m"), current.getDouble("wind_speed_10m"),
            current.getDouble("wind_direction_10m"), gusts,
            current.optDouble("surface_pressure").takeIf(Double::isFinite),
            ZoneId.of(response.getString("timezone")), solar, current.getInt("is_day") == 1, forecast)
    }

    private suspend fun request(uri: Uri): JSONObject = runInterruptible(Dispatchers.IO) {
        val connection = URL(uri.toString()).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status !in 200..299) {
                val retry = connection.getHeaderField("Retry-After")?.let { value ->
                    value.toLongOrNull() ?: runCatching {
                        java.time.Duration.between(java.time.Instant.now(),
                            java.time.ZonedDateTime.parse(value, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
                                .toInstant()).seconds
                    }.getOrNull()
                }
                throw WeatherHttpError(status, retry)
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
                .also { if (it.optBoolean("error")) throw IOException("Open-Meteo error") }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { getJSONObject(it) }
}

internal class WeatherHttpError(val status: Int, val retrySeconds: Long?) : IOException("HTTP " + status)
