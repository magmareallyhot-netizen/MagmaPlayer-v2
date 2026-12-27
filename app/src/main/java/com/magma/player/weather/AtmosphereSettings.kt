package com.magma.player.weather

import android.content.SharedPreferences

enum class AtmosphereTheme(val label: String) {
    AUTO("Automatico"), CLASSIC("Classico MAGMA"), CLEAR("Sereno"), CLOUDS("Nuvoloso"),
    PARTLY_CLOUDY("Parzialmente nuvoloso"), FOG("Nebbia"), DRIZZLE("Pioviggine"),
    RAIN("Pioggia"), STORM("Temporale"), SNOW("Neve"), DAWN("Alba"), DUSK("Tramonto"), NIGHT("Notte"),
}

enum class AtmosphereDaylight { AUTO, DAWN, DAY, DUSK, NIGHT }

enum class SurfaceWeather(val strength: Float) { OFF(0f), LIGHT(.48f), FULL(1f) }

enum class AtmosphereEffect(val label: String) {
    CLOUDS("Nuvole"), RAIN("Pioggia"), SNOW("Neve"), FOG("Nebbia"), LIGHTNING("Fulmini"),
    PARTICLES("Particelle"), LIGHT("Illuminazione dinamica"), DEPTH("Profondità"),
}

data class AtmosphereSettings(
    val theme: AtmosphereTheme = AtmosphereTheme.AUTO,
    val enabled: Boolean = true,
    val daylight: AtmosphereDaylight = AtmosphereDaylight.AUTO,
    val surfaceWeather: SurfaceWeather = SurfaceWeather.LIGHT,
    val refreshAutomatically: Boolean = true,
    val useLocation: Boolean = false,
    val city: WeatherPlace? = null,
    val intensity: Float = .75f,
    val speed: Float = 1f,
    val parallax: Float = .55f,
    val reduceMotion: Boolean = false,
    val reducePerformance: Boolean = false,
    val effects: Set<AtmosphereEffect> = AtmosphereEffect.entries.toSet(),
) {
    internal val sourceKey: String?
        get() = if (useLocation) "location" else city?.let { "city:${it.latitude},${it.longitude}" }

    internal fun save(prefs: SharedPreferences) {
        prefs.edit()
            .putString("theme", theme.name)
            .putBoolean("enabled", enabled)
            .putString("daylight", daylight.name)
            .putString("surfaceWeather", surfaceWeather.name)
            .putBoolean("refresh", refreshAutomatically)
            .putBoolean("location", useLocation)
            .putString("city", city?.label)
            .putString("latitude", city?.latitude?.toString())
            .putString("longitude", city?.longitude?.toString())
            .putFloat("intensity", intensity)
            .putFloat("speed", speed)
            .putFloat("parallax", parallax)
            .putBoolean("reduceMotion", reduceMotion)
            .putBoolean("reducePerformance", reducePerformance)
            .putStringSet("effects", effects.map { it.name }.toSet())
            .apply()
    }

    companion object {
        internal fun load(prefs: SharedPreferences): AtmosphereSettings {
            val city = runCatching {
                WeatherPlace(prefs.getString("city", null)!!,
                    prefs.getString("latitude", null)!!.toDouble(),
                    prefs.getString("longitude", null)!!.toDouble())
            }.getOrNull()
            val theme = AtmosphereTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) }
            val effects = prefs.getStringSet("effects", null)?.let { names ->
                AtmosphereEffect.entries.filter { it.name in names }.toSet()
            }
            return AtmosphereSettings(
                theme = theme ?: AtmosphereTheme.AUTO,
                enabled = prefs.getBoolean("enabled", true),
                daylight = AtmosphereDaylight.entries.firstOrNull { it.name == prefs.getString("daylight", null) }
                    ?: AtmosphereDaylight.AUTO,
                surfaceWeather = SurfaceWeather.entries.firstOrNull { it.name == prefs.getString("surfaceWeather", null) }
                    ?: SurfaceWeather.LIGHT,
                refreshAutomatically = prefs.getBoolean("refresh", true),
                useLocation = prefs.getBoolean("location", false),
                city = city,
                intensity = prefs.getFloat("intensity", .75f).coerceIn(0f, 1f),
                speed = prefs.getFloat("speed", 1f).coerceIn(.35f, 1.65f),
                parallax = prefs.getFloat("parallax", .55f).coerceIn(0f, 1f),
                reduceMotion = prefs.getBoolean("reduceMotion", false),
                reducePerformance = prefs.getBoolean("reducePerformance", false),
                effects = effects ?: AtmosphereEffect.entries.toSet(),
            )
        }
    }
}
