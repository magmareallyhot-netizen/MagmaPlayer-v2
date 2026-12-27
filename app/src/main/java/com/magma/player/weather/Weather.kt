package com.magma.player.weather

import com.magma.player.weather.WeatherCondition.*
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.sin

enum class WeatherCondition(val label: String) {
    CLEAR("Sereno"), MOSTLY_CLEAR("Prevalentemente sereno"), PARTLY_CLOUDY("Parzialmente nuvoloso"),
    CLOUDY("Nuvoloso"), OVERCAST("Molto nuvoloso"), FOG("Nebbia"), DENSE_FOG("Nebbia intensa"),
    DRIZZLE("Pioviggine"), LIGHT_RAIN("Pioggia leggera"), RAIN("Pioggia moderata"), HEAVY_RAIN("Pioggia intensa"),
    THUNDER("Temporale"), HEAVY_THUNDER("Temporale con pioggia intensa"),
    LIGHT_SNOW("Neve leggera"), SNOW("Neve moderata"), HEAVY_SNOW("Neve intensa"),
    SLEET("Pioggia mista a neve"), WIND("Vento forte"), UNKNOWN("Condizione non disponibile"),
}

enum class SkyPhase { DAY, DAWN, DUSK, NIGHT }

data class WeatherPlace(val label: String, val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
    }
}

data class ForecastHour(val time: Long, val condition: WeatherCondition, val precipitationChance: Int?)

data class WeatherSnapshot(
    val place: WeatherPlace,
    val fetchedAt: Long,
    val observedAt: Long,
    val code: Int,
    val condition: WeatherCondition,
    val temperature: Double,
    val rainRate: Double,
    val snowRate: Double,
    val clouds: Int,
    val humidity: Int,
    val wind: Double,
    val windDegrees: Double,
    val gusts: Double,
    val pressure: Double?,
    val zone: ZoneId,
    val solarDays: List<SolarDay>,
    val isDay: Boolean,
    val next: List<ForecastHour>,
) {
    fun phase(now: Long): Pair<SkyPhase, Float> {
        val solar = solarFor(now)
        if (solar != null) {
            val dawn = abs(now - solar.sunrise)
            val dusk = abs(now - solar.sunset)
            if (dawn < TWILIGHT) return SkyPhase.DAWN to (1f - dawn.toFloat() / TWILIGHT)
            if (dusk < TWILIGHT) return SkyPhase.DUSK to (1f - dusk.toFloat() / TWILIGHT)
            return (if (now in solar.sunrise..solar.sunset) SkyPhase.DAY else SkyPhase.NIGHT) to 0f
        }
        if (abs(now - observedAt) < 7200) return (if (isDay) SkyPhase.DAY else SkyPhase.NIGHT) to 0f
        return localPhase(now, zone)
    }

    fun daylight(now: Long): Float {
        val solar = solarFor(now) ?: return if (phase(now).first == SkyPhase.NIGHT) 0f else 1f
        val rising = ((now - solar.sunrise + TWILIGHT).toFloat() / (2 * TWILIGHT)).coerceIn(0f, 1f)
        val setting = ((solar.sunset - now + TWILIGHT).toFloat() / (2 * TWILIGHT)).coerceIn(0f, 1f)
        val fraction = minOf(rising, setting)
        return fraction * fraction * (3f - 2f * fraction)
    }

    fun sunElevation(now: Long): Float {
        val solar = solarFor(now) ?: return if (phase(now).first == SkyPhase.NIGHT) -.2f else .55f
        val relative = (now - solar.sunrise).toDouble() / (solar.sunset - solar.sunrise)
        if (relative !in 0.0..1.0) {
            val distance = minOf(abs(now - solar.sunrise), abs(now - solar.sunset))
            return -(distance / 7200f).coerceIn(0f, .35f)
        }
        // Approximate height along the daylight arc using provider sunrise and sunset.
        return sin(relative * PI).toFloat()
    }

    fun daylightProgress(now: Long): Float {
        val solar = solarFor(now) ?: return .5f
        return ((now - solar.sunrise).toFloat() / (solar.sunset - solar.sunrise)).coerceIn(0f, 1f)
    }

    private fun solarFor(now: Long): SolarDay? {
        val date = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
        return solarDays.firstOrNull {
            Instant.ofEpochSecond(it.sunrise).atZone(zone).toLocalDate() == date
        }
    }

    companion object {
        private const val TWILIGHT = 2700L

        fun localPhase(now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<SkyPhase, Float> {
            val hour = Instant.ofEpochSecond(now).atZone(zone).hour
            return (if (hour in 7..19) SkyPhase.DAY else SkyPhase.NIGHT) to 0f
        }
    }
}

data class SolarDay(val sunrise: Long, val sunset: Long)

internal object WeatherClassifier {
    fun classify(
        code: Int,
        clouds: Int = 0,
        rain: Double = 0.0,
        snow: Double = 0.0,
        visibility: Double? = null,
        gusts: Double = 0.0,
    ): WeatherCondition {
        return when {
            code == 99 || (code in 95..99 && rain >= 7.5) -> HEAVY_THUNDER
            code == 95 || code == 96 -> THUNDER
            rain > 0.0 && snow > 0.0 -> SLEET
            code == 45 || code == 48 -> if (visibility != null && visibility < 200) DENSE_FOG else FOG
            code in setOf(51, 53, 55, 56, 57) -> DRIZZLE
            code == 75 || code == 86 || snow >= 2.0 -> HEAVY_SNOW
            code == 73 || snow >= 0.5 -> SNOW
            code in setOf(71, 77, 85) || snow > 0 -> LIGHT_SNOW
            code in setOf(65, 67, 82) || rain >= 7.5 -> HEAVY_RAIN
            code in setOf(63, 81) || rain >= 2.5 -> RAIN
            code in setOf(61, 66, 80) || rain > 0 -> LIGHT_RAIN
            gusts >= 55 -> WIND
            code == 3 && clouds < 90 -> CLOUDY
            code == 3 -> OVERCAST
            code == 2 -> PARTLY_CLOUDY
            code == 1 -> MOSTLY_CLEAR
            code == 0 -> CLEAR
            else -> UNKNOWN
        }
    }
}
