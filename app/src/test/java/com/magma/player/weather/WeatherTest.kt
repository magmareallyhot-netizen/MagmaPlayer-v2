package com.magma.player.weather

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WeatherTest {
    @Test fun precipitationClassificationUsesCodeAndMeasuredRates() {
        assertEquals(WeatherCondition.CLEAR, WeatherClassifier.classify(0))
        assertEquals(WeatherCondition.MOSTLY_CLEAR, WeatherClassifier.classify(1))
        assertEquals(WeatherCondition.PARTLY_CLOUDY, WeatherClassifier.classify(2))
        assertEquals(WeatherCondition.CLOUDY, WeatherClassifier.classify(3, clouds = 80))
        assertEquals(WeatherCondition.OVERCAST, WeatherClassifier.classify(3, clouds = 98))
        assertEquals(WeatherCondition.FOG, WeatherClassifier.classify(48, visibility = 400.0))
        assertEquals(WeatherCondition.DENSE_FOG, WeatherClassifier.classify(45, visibility = 120.0))
        for (code in listOf(51, 53, 55, 56, 57)) {
            assertEquals(WeatherCondition.DRIZZLE, WeatherClassifier.classify(code))
        }
        assertEquals(WeatherCondition.LIGHT_RAIN, WeatherClassifier.classify(61, rain = .8))
        assertEquals(WeatherCondition.RAIN, WeatherClassifier.classify(61, rain = 3.0))
        assertEquals(WeatherCondition.HEAVY_RAIN, WeatherClassifier.classify(63, rain = 8.0))
        assertEquals(WeatherCondition.THUNDER, WeatherClassifier.classify(95, rain = 2.0))
        assertEquals(WeatherCondition.HEAVY_THUNDER, WeatherClassifier.classify(95, rain = 8.0))
        assertEquals(WeatherCondition.LIGHT_SNOW, WeatherClassifier.classify(71))
        assertEquals(WeatherCondition.SNOW, WeatherClassifier.classify(71, snow = .7))
        assertEquals(WeatherCondition.HEAVY_SNOW, WeatherClassifier.classify(73, snow = 2.2))
        assertEquals(WeatherCondition.SLEET, WeatherClassifier.classify(71, rain = .3, snow = .4))
        assertEquals(WeatherCondition.WIND, WeatherClassifier.classify(0, gusts = 61.0))
        assertEquals(WeatherCondition.UNKNOWN, WeatherClassifier.classify(101))
    }

    @Test fun solarPhaseUsesForecastLocationAndRealSunTimes() {
        fun seconds(text: String) = Instant.parse("2026-12-26T" + text + ":00Z").epochSecond
        val forecast = WeatherSnapshot(
            place = WeatherPlace("Roma", 41.89, 12.51), fetchedAt = seconds("10:00"),
            observedAt = seconds("10:00"), code = 0, condition = WeatherCondition.CLEAR,
            temperature = 10.0, rainRate = 0.0, snowRate = 0.0, clouds = 0, humidity = 50,
            wind = 6.0, windDegrees = 90.0, gusts = 10.0, pressure = null, zone = ZoneId.of("Europe/Rome"),
            solarDays = listOf(SolarDay(seconds("06:30"), seconds("15:45"))), isDay = true, next = emptyList(),
        )
        assertEquals(SkyPhase.NIGHT, forecast.phase(seconds("04:00")).first)
        assertEquals(SkyPhase.DAWN, forecast.phase(seconds("06:15")).first)
        assertEquals(1f, forecast.phase(seconds("06:30")).second)
        assertEquals(SkyPhase.DAY, forecast.phase(seconds("10:00")).first)
        assertEquals(SkyPhase.DUSK, forecast.phase(seconds("16:00")).first)
        assertEquals(SkyPhase.NIGHT, forecast.phase(seconds("18:00")).first)
        assertTrue(forecast.daylight(seconds("06:10")) < forecast.daylight(seconds("06:50")))
        assertTrue(forecast.daylight(seconds("15:25")) > forecast.daylight(seconds("16:05")))
        assertEquals(0f, forecast.sunElevation(seconds("06:30")), .0001f)
        assertTrue(forecast.sunElevation(seconds("10:00")) > .8f)
        assertTrue(forecast.sunElevation(seconds("18:00")) < 0f)
    }
}
