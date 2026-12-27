package com.magma.player.weather

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File

internal class WeatherCache(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "magma-weather.json"))

    fun read(): CachedWeather? = runCatching {
        val json = JSONObject(file.readFully().toString(Charsets.UTF_8))
        val place = WeatherPlace(json.getString("label"), json.getDouble("latitude"), json.getDouble("longitude"))
        CachedWeather(json.getString("source"), OpenMeteo.parse(place, json.getLong("updated"), json.getJSONObject("forecast")))
    }.getOrNull()

    fun write(source: String, snapshot: WeatherSnapshot, forecast: JSONObject) {
        val bytes = JSONObject()
            .put("source", source)
            .put("updated", snapshot.fetchedAt)
            .put("label", snapshot.place.label)
            .put("latitude", snapshot.place.latitude)
            .put("longitude", snapshot.place.longitude)
            .put("forecast", forecast)
            .toString().toByteArray(Charsets.UTF_8)
        val output = file.startWrite()
        try {
            output.write(bytes)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    fun clear() = file.delete()
}

internal data class CachedWeather(val source: String, val snapshot: WeatherSnapshot)
