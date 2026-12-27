package com.magma.player.ui.atmosphere

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.magma.player.weather.AtmosphereDaylight
import com.magma.player.weather.AtmosphereEffect
import com.magma.player.weather.AtmosphereTheme
import com.magma.player.weather.SkyPhase
import com.magma.player.weather.WeatherCondition
import com.magma.player.weather.WeatherSnapshot
import com.magma.player.weather.WeatherUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class AtmosphereProfile(
    val top: Color = Color(0xFF30628B),
    val horizon: Color = Color(0xFF7FA4B7),
    val clouds: Float = .12f,
    val rain: Float = 0f,
    val drizzle: Float = 0f,
    val snow: Float = 0f,
    val fog: Float = 0f,
    val storm: Float = 0f,
    val embers: Float = .34f,
    val wind: Offset = Offset(.12f, .05f),
    val light: Float = .76f,
    val sun: Float = .55f,
    val sunX: Float = .87f,
    val day: Float = 1f,
    val stars: Float = 0f,
) {
    val directSun: Float
        get() {
            if (sun <= -.06f) return 0f
            val obscuration = maxOf(clouds * .90f, fog, rain * 2.7f, snow * 2.7f, drizzle * 1.8f)
            val transmission = (1f - obscuration).coerceIn(0f, 1f)
            return light * transmission * transmission
        }

    fun blend(target: AtmosphereProfile, fraction: Float): AtmosphereProfile {
        fun mix(from: Float, to: Float) = from + (to - from) * fraction
        return AtmosphereProfile(
            top = lerp(top, target.top, fraction),
            horizon = lerp(horizon, target.horizon, fraction),
            clouds = mix(clouds, target.clouds),
            rain = mix(rain, target.rain),
            drizzle = mix(drizzle, target.drizzle),
            snow = mix(snow, target.snow),
            fog = mix(fog, target.fog),
            storm = mix(storm, target.storm),
            embers = mix(embers, target.embers),
            wind = wind + (target.wind - wind) * fraction,
            light = mix(light, target.light),
            sun = mix(sun, target.sun),
            sunX = mix(sunX, target.sunX),
            day = mix(day, target.day),
            stars = mix(stars, target.stars),
        )
    }
}

internal fun atmosphereProfile(state: WeatherUiState): AtmosphereProfile {
    val settings = state.settings
    val weather = state.snapshot
    val neutral = settings.theme == AtmosphereTheme.CLASSIC
    val profile = when (settings.theme) {
        AtmosphereTheme.CLASSIC -> neutralProfile()
        AtmosphereTheme.PARTLY_CLOUDY -> AtmosphereProfile(clouds = .49f)
        AtmosphereTheme.CLOUDS -> AtmosphereProfile(clouds = .94f, fog = .13f, light = .5f)
        AtmosphereTheme.FOG -> AtmosphereProfile(clouds = .58f, fog = 1f, light = .36f)
        AtmosphereTheme.DRIZZLE -> AtmosphereProfile(clouds = .76f, drizzle = .7f, fog = .28f)
        AtmosphereTheme.RAIN -> AtmosphereProfile(clouds = .92f, rain = .68f, fog = .26f, top = Color(0xFF273D54), horizon = Color(0xFF536B7E), wind = Offset(.46f, .13f))
        AtmosphereTheme.STORM -> AtmosphereProfile(top = Color(0xFF222238), horizon = Color(0xFF424358),
            clouds = 1f, rain = .94f, fog = .42f, storm = 1f, wind = Offset(.9f, .25f))
        AtmosphereTheme.SNOW -> AtmosphereProfile(clouds = .76f, snow = .82f, fog = .30f, wind = Offset(-.24f, .16f))
        AtmosphereTheme.AUTO -> weather?.let(::fromWeather) ?: AtmosphereProfile(clouds = 0f, light = .63f)
        else -> AtmosphereProfile()
    }
    val fixedPhase = when (settings.daylight) {
        AtmosphereDaylight.DAWN -> SkyPhase.DAWN
        AtmosphereDaylight.DAY -> SkyPhase.DAY
        AtmosphereDaylight.DUSK -> SkyPhase.DUSK
        AtmosphereDaylight.NIGHT -> SkyPhase.NIGHT
        AtmosphereDaylight.AUTO -> when (settings.theme) {
            AtmosphereTheme.DAWN -> SkyPhase.DAWN
            AtmosphereTheme.DUSK -> SkyPhase.DUSK
            AtmosphereTheme.NIGHT -> SkyPhase.NIGHT
            else -> null
        }
    }
    val (phase, twilight) = if (fixedPhase != null) fixedPhase to 1f
        else weather?.phase(state.now) ?: WeatherSnapshot.localPhase(state.now)
    val daylight = if (fixedPhase != null) when (fixedPhase) {
        SkyPhase.NIGHT -> 0f
        SkyPhase.DAY -> 1f
        else -> .48f
    } else weather?.daylight(state.now) ?: if (phase == SkyPhase.NIGHT) 0f else 1f
    val elevation = if (fixedPhase != null) when (fixedPhase) {
        SkyPhase.DAY -> .62f
        SkyPhase.NIGHT -> -.25f
        else -> .08f
    } else weather?.sunElevation(state.now) ?: if (phase == SkyPhase.NIGHT) -.25f else .62f
    val progress = if (fixedPhase != null) when (fixedPhase) {
        SkyPhase.DAWN -> .04f
        SkyPhase.DUSK -> .96f
        else -> .5f
    } else weather?.daylightProgress(state.now) ?: .62f
    val sky = if (neutral) profile else solarPalette(profile, phase, twilight, daylight, elevation)
        .copy(sunX = .89f + .065f * progress, day = daylight)

    fun effect(effect: AtmosphereEffect, value: Float) =
        if (effect in settings.effects) value * settings.intensity else 0f

    return sky.copy(
        clouds = effect(AtmosphereEffect.CLOUDS, sky.clouds),
        rain = effect(AtmosphereEffect.RAIN, sky.rain),
        drizzle = effect(AtmosphereEffect.RAIN, sky.drizzle),
        snow = effect(AtmosphereEffect.SNOW, sky.snow),
        fog = effect(AtmosphereEffect.FOG, sky.fog),
        storm = effect(AtmosphereEffect.LIGHTNING, sky.storm),
        embers = effect(AtmosphereEffect.PARTICLES, sky.embers),
        light = effect(AtmosphereEffect.LIGHT, sky.light),
        stars = effect(AtmosphereEffect.LIGHT, sky.stars),
    )
}

private fun neutralProfile() = AtmosphereProfile(
    top = Color(0xFF120F1A), horizon = Color(0xFF43281F),
    clouds = 0f, light = .32f, sun = -1f, day = .15f, embers = .24f,
)

private fun fromWeather(weather: WeatherSnapshot): AtmosphereProfile {
    val cloud = (weather.clouds / 100f).coerceIn(0f, 1f)
    val rain = (weather.rainRate.toFloat() / 9f).coerceIn(0f, 1f)
    val snow = (weather.snowRate.toFloat() / 2.8f).coerceIn(0f, 1f)
    // WMO direction is where the wind comes from. Screen Y points south.
    val windSpeed = (maxOf(weather.wind, weather.gusts * .52) / 48).coerceIn(0.0, 1.4)
    val angle = weather.windDegrees * PI / 180
    val base = AtmosphereProfile(clouds = cloud,
        wind = Offset((-sin(angle) * windSpeed).toFloat(), (cos(angle) * windSpeed).toFloat()))
    return when (weather.condition) {
        WeatherCondition.PARTLY_CLOUDY -> base.copy(clouds = cloud.coerceAtLeast(.38f))
        WeatherCondition.CLOUDY, WeatherCondition.OVERCAST -> base.copy(clouds = cloud.coerceAtLeast(.82f), light = .5f)
        WeatherCondition.FOG, WeatherCondition.DENSE_FOG -> base.copy(
            fog = if (weather.condition == WeatherCondition.DENSE_FOG) 1f else .78f, light = .34f, embers = .16f,
        )
        WeatherCondition.DRIZZLE -> base.copy(clouds = cloud.coerceAtLeast(.65f),
            drizzle = (.45f + rain * .5f).coerceAtMost(1f), fog = .28f)
        WeatherCondition.LIGHT_RAIN, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN ->
            base.copy(clouds = cloud.coerceAtLeast(.78f), rain = rain.coerceAtLeast(.2f),
                fog = .14f + rain * .24f, light = .55f, embers = .18f)
        WeatherCondition.THUNDER, WeatherCondition.HEAVY_THUNDER ->
            base.copy(top = Color(0xFF202237), horizon = Color(0xFF414157),
                clouds = cloud.coerceAtLeast(.92f), storm = 1f, fog = .37f,
                rain = rain.coerceAtLeast(if (weather.condition == WeatherCondition.HEAVY_THUNDER) .75f else .5f))
        WeatherCondition.LIGHT_SNOW, WeatherCondition.SNOW, WeatherCondition.HEAVY_SNOW ->
            base.copy(clouds = cloud.coerceAtLeast(.62f), snow = snow.coerceAtLeast(.24f), fog = .28f)
        WeatherCondition.SLEET -> base.copy(clouds = cloud.coerceAtLeast(.7f),
            snow = snow.coerceAtLeast(.17f), rain = rain.coerceAtLeast(.17f), fog = .28f)
        WeatherCondition.WIND -> base.copy(embers = .64f)
        else -> base
    }
}

private fun solarPalette(
    base: AtmosphereProfile, phase: SkyPhase, twilight: Float, daylight: Float, elevation: Float,
): AtmosphereProfile {
    val overcast = (base.clouds * .58f + base.fog * .26f + base.rain * .19f).coerceIn(0f, .85f)
    val top = lerp(Color(0xFF081221), lerp(base.top, Color(0xFF263746), overcast), daylight)
    val horizon = lerp(Color(0xFF1E2B42), lerp(base.horizon, Color(0xFF566270), overcast), daylight)
    return when (phase) {
        SkyPhase.DAWN -> base.copy(top = lerp(top, Color(0xFF453A5A), twilight),
            horizon = lerp(horizon, Color(0xFF946457), twilight), sun = elevation, stars = (1 - daylight) * .44f)
        SkyPhase.DUSK -> base.copy(top = lerp(top, Color(0xFF3B2945), twilight),
            horizon = lerp(horizon, Color(0xFFA35945), twilight), sun = elevation, stars = (1 - daylight) * .52f)
        SkyPhase.NIGHT -> base.copy(top = top, horizon = horizon, sun = elevation, stars = 1f)
        SkyPhase.DAY -> base.copy(top = top, horizon = horizon, sun = elevation)
    }
}
