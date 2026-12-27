package com.magma.player.ui.atmosphere

import androidx.annotation.StringRes
import com.magma.player.R
import com.magma.player.weather.AtmosphereEffect
import com.magma.player.weather.WeatherCondition

@StringRes
internal fun WeatherCondition.titleResource(): Int = when (this) {
    WeatherCondition.CLEAR -> R.string.condition_clear
    WeatherCondition.MOSTLY_CLEAR -> R.string.condition_mostly_clear
    WeatherCondition.PARTLY_CLOUDY -> R.string.condition_partly_cloudy
    WeatherCondition.CLOUDY -> R.string.condition_cloudy
    WeatherCondition.OVERCAST -> R.string.condition_overcast
    WeatherCondition.FOG -> R.string.condition_fog
    WeatherCondition.DENSE_FOG -> R.string.condition_dense_fog
    WeatherCondition.DRIZZLE -> R.string.condition_drizzle
    WeatherCondition.LIGHT_RAIN -> R.string.condition_light_rain
    WeatherCondition.RAIN -> R.string.condition_rain
    WeatherCondition.HEAVY_RAIN -> R.string.condition_heavy_rain
    WeatherCondition.THUNDER -> R.string.condition_thunder
    WeatherCondition.HEAVY_THUNDER -> R.string.condition_heavy_thunder
    WeatherCondition.LIGHT_SNOW -> R.string.condition_light_snow
    WeatherCondition.SNOW -> R.string.condition_snow
    WeatherCondition.HEAVY_SNOW -> R.string.condition_heavy_snow
    WeatherCondition.SLEET -> R.string.condition_sleet
    WeatherCondition.WIND -> R.string.condition_wind
    WeatherCondition.UNKNOWN -> R.string.condition_unknown
}

@StringRes
internal fun AtmosphereEffect.titleResource(): Int = when (this) {
    AtmosphereEffect.CLOUDS -> R.string.weather_fx_clouds
    AtmosphereEffect.RAIN -> R.string.weather_fx_rain
    AtmosphereEffect.SNOW -> R.string.weather_fx_snow
    AtmosphereEffect.FOG -> R.string.weather_fx_fog
    AtmosphereEffect.LIGHTNING -> R.string.weather_fx_lightning
    AtmosphereEffect.PARTICLES -> R.string.weather_fx_particles
    AtmosphereEffect.LIGHT -> R.string.weather_fx_light
    AtmosphereEffect.DEPTH -> R.string.weather_fx_depth
}

