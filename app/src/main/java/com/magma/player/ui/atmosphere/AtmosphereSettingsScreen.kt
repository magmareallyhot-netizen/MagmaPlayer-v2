package com.magma.player.ui.atmosphere

import com.magma.player.ui.theme.MagmaPanel
import com.magma.player.ui.feedback.Switch
import com.magma.player.ui.feedback.OutlinedButton

import com.magma.player.ui.feedback.TextButton

import com.magma.player.ui.feedback.IconButton

import com.magma.player.ui.navigation.LocalDockInset
import com.magma.player.ui.feedback.tactileClick
import com.magma.player.ui.feedback.tactileChange
import android.Manifest
import androidx.annotation.StringRes
import com.magma.player.ui.feedback.tactileSelectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.res.stringResource
import com.magma.player.R
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.theme.magmaSurface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.weather.*
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AtmosphereSettingsScreen(manager: MagmaWeatherManager, state: WeatherUiState, onBack: () -> Unit) {
    val settings = state.settings
    var city by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<AtmosphereTheme?>(null) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed) manager.change { it.copy(useLocation = true) }
    }
    val uriHandler = LocalUriHandler.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = MagmaDesign.ScreenMargin, top = MagmaDesign.ScreenMargin,
            end = MagmaDesign.ScreenMargin, bottom = MagmaDesign.ScreenMargin + LocalDockInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_up))
                }
                Text(stringResource(R.string.nav_atmosphere), style = MaterialTheme.typography.headlineMedium)
            }

        }
        item {
            AtmospherePanel {
                Text(stringResource(R.string.weather_title), style = MaterialTheme.typography.titleLarge)
                val snapshot = state.snapshot
                if (snapshot != null) {
                    Text(snapshot.place.label)
                    Text(stringResource(snapshot.condition.titleResource()) + " · " + snapshot.temperature.roundToInt() + " °C",
                        style = MaterialTheme.typography.titleMedium)
                    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                        .withZone(java.time.ZoneId.systemDefault())
                    Detail(stringResource(R.string.weather_last_update, formatter.format(Instant.ofEpochSecond(snapshot.fetchedAt))) +
                        if (state.stale) stringResource(R.string.weather_cached_suffix) else "")
                    Detail(stringResource(R.string.weather_metrics, snapshot.humidity, snapshot.clouds, snapshot.wind.roundToInt()))
                    snapshot.pressure?.let { Detail(stringResource(R.string.weather_air_pressure, it.roundToInt())) }
                    val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(snapshot.zone)
                    val today = Instant.ofEpochSecond(state.now).atZone(snapshot.zone).toLocalDate()
                    snapshot.solarDays.firstOrNull {
                        Instant.ofEpochSecond(it.sunrise).atZone(snapshot.zone).toLocalDate() == today
                    }?.let {
                        Detail(stringResource(R.string.weather_solar_times, clock.format(Instant.ofEpochSecond(it.sunrise)),
                            clock.format(Instant.ofEpochSecond(it.sunset))))
                    }
                    val future = snapshot.next.filter { it.time > state.now }.take(3)
                    if (future.isNotEmpty()) {
                        Text(stringResource(R.string.weather_hours), style = MaterialTheme.typography.titleSmall)
                        future.forEach {
                            val chance = it.precipitationChance?.let { percent -> stringResource(R.string.weather_precip_chance, percent) }.orEmpty()
                            Detail(clock.format(Instant.ofEpochSecond(it.time)) + " · " + stringResource(it.condition.titleResource()) + chance)
                        }
                    }
                } else {
                    Detail(stringResource(R.string.weather_choose_location))
                }
                state.status?.let { Detail(stringResource(it)) }
                AtmosphereToggle(stringResource(R.string.weather_auto_refresh), settings.refreshAutomatically) { value ->
                    manager.change { it.copy(refreshAutomatically = value) }
                }
                AtmosphereToggle(stringResource(R.string.weather_auto_location), settings.useLocation) { value ->
                    if (value) consent = true else manager.change { it.copy(useLocation = false) }
                }
                if (denied) Detail(stringResource(R.string.weather_location_denied))
                OutlinedTextField(
                    value = city, onValueChange = { city = it.take(100) },
                    label = { Text(stringResource(R.string.weather_city_hint)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { manager.search(city) },
                        enabled = city.trim().length >= 2 && !state.searching) {
                        Text(if (state.searching) stringResource(R.string.weather_searching) else stringResource(R.string.weather_find_city))
                    }
                    TextButton(onClick = { manager.refresh(true) }, enabled = !state.updating &&
                        (settings.useLocation || settings.city != null)) {
                        Text(if (state.updating) stringResource(R.string.weather_updating) else stringResource(R.string.common_refresh))
                    }
                }
                state.searchStatus?.let { Detail(stringResource(it)) }
                state.cities.forEach { result ->
                    TextButton(onClick = { manager.chooseCity(result); city = "" }) { Text(result.label) }
                }
                if (settings.city != null) {
                    TextButton(onClick = { manager.change { it.copy(city = null) } }) { Text(stringResource(R.string.weather_clear_city)) }
                }
                TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/") }) {
                    Text("Dati meteo Open-Meteo · CC BY 4.0", fontSize = 12.sp)
                }
                Detail(stringResource(R.string.weather_classification))
            }
        }
        item {
            AtmospherePanel {
                Text(stringResource(R.string.weather_effect_heading), style = MaterialTheme.typography.titleLarge)
                AtmosphereToggle(stringResource(R.string.nav_atmosphere), settings.enabled) { value -> manager.change { it.copy(enabled = value) } }
                AtmosphereEffect.entries.forEach { effect ->
                    AtmosphereToggle(stringResource(effect.titleResource()), effect in settings.effects) { value ->
                        manager.change { it.copy(effects = if (value) it.effects + effect else it.effects - effect) }
                    }
                }
            }
        }
        item {
            AtmospherePanel {
                Text(stringResource(R.string.weather_motion_heading), style = MaterialTheme.typography.titleLarge)
                AtmosphereSlider(stringResource(R.string.weather_intensity), settings.intensity, 0f..1f) { value -> manager.change { it.copy(intensity = value) } }
                AtmosphereSlider(stringResource(R.string.weather_speed), settings.speed, .35f..1.65f) { value -> manager.change { it.copy(speed = value) } }
                AtmosphereSlider(stringResource(R.string.weather_parallax), settings.parallax, 0f..1f) { value -> manager.change { it.copy(parallax = value) } }
                AtmosphereToggle(stringResource(R.string.weather_reduce_motion), settings.reduceMotion) { value -> manager.change { it.copy(reduceMotion = value) } }
                AtmosphereToggle(stringResource(R.string.weather_low_performance), settings.reducePerformance) { value ->
                    manager.change { it.copy(reducePerformance = value) }
                }
            }
        }
        item {
            AtmospherePanel {
                Text(stringResource(R.string.weather_surface_detail), style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
                    SurfaceWeather.entries.forEach { detail ->
                        FilterChip(
                            selected = settings.surfaceWeather == detail,
                            onClick = tactileClick { manager.change { it.copy(surfaceWeather = detail) } },
                            label = { Text(stringResource(detail.title())) },
                        )
                    }
                }
                Text(stringResource(R.string.weather_lighting), style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
                    AtmosphereDaylight.entries.forEach { light ->
                        FilterChip(
                            selected = settings.daylight == light,
                            onClick = tactileClick { manager.change { it.copy(daylight = light) } },
                            label = { Text(stringResource(light.title())) },
                        )
                    }
                }
            }
        }
        item { Text(stringResource(R.string.weather_scenes), style = MaterialTheme.typography.titleLarge) }
        items(AtmosphereTheme.entries, key = { it.name }) { theme ->
            val selected = settings.theme == theme
            val choose = { manager.change { it.copy(theme = theme) } }
            Row(
                Modifier.fillMaxWidth().magmaSurface(refract = false, fill = MagmaPanel).tactileSelectable(selected, role = Role.RadioButton, onClick = choose).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 12.dp))
                Text(stringResource(theme.title()), modifier = Modifier.weight(1f))
                TextButton(onClick = { preview = theme }) { Text(stringResource(R.string.weather_preview)) }
            }
        }
    }

    if (consent) {
        AlertDialog(
            onDismissRequest = { consent = false },
            title = { Text(stringResource(R.string.weather_location_heading)) },
            text = { Text(stringResource(R.string.weather_consent)) },
            confirmButton = { TextButton(onClick = {
                consent = false
                permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }) { Text(stringResource(R.string.weather_allow_location)) } },
            dismissButton = { TextButton(onClick = { consent = false }) { Text(stringResource(R.string.weather_pick_city)) } },
        )
    }

    preview?.let { theme ->
        val caption = stringResource(theme.title())
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(caption) },
            text = {
                Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp))) {
                                        AtmosphereScene(
                        state.copy(settings = settings.copy(theme = theme, enabled = true)), caption = caption,
                    ) {
                        Box(Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth(.56f)
                            .height(28.dp).magmaSurface(weatherKey = "preview surface", refract = false))
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                manager.change { it.copy(theme = theme, enabled = true) }
                preview = null
            }) { Text(stringResource(R.string.weather_apply)) } },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.weather_close)) } },
        )
    }
}

@Composable
private fun AtmospherePanel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().magmaSurface(refract = false, fill = MagmaPanel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        content = content,
    )
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AtmosphereToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = tactileChange(change),
            modifier = Modifier.semantics { contentDescription = label })
    }
}

@Composable
private fun AtmosphereSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
    Text(label + " · " + (value * 100).roundToInt() + "%")
    Slider(value = value, onValueChange = tactileChange(change), valueRange = range,
        modifier = Modifier.semantics { contentDescription = label })
}

@StringRes
private fun SurfaceWeather.title(): Int = when (this) {
    SurfaceWeather.OFF -> R.string.weather_surface_off
    SurfaceWeather.LIGHT -> R.string.weather_surface_light
    SurfaceWeather.FULL -> R.string.weather_surface_full
}

@StringRes
private fun AtmosphereDaylight.title(): Int = when (this) {
    AtmosphereDaylight.AUTO -> R.string.weather_lighting_auto
    AtmosphereDaylight.DAWN -> R.string.weather_lighting_dawn
    AtmosphereDaylight.DAY -> R.string.weather_lighting_day
    AtmosphereDaylight.DUSK -> R.string.weather_lighting_dusk
    AtmosphereDaylight.NIGHT -> R.string.weather_lighting_night
}

@StringRes
private fun AtmosphereTheme.title(): Int = when (this) {
    AtmosphereTheme.AUTO -> R.string.weather_scene_auto
    AtmosphereTheme.CLASSIC -> R.string.weather_scene_classic
    AtmosphereTheme.CLEAR -> R.string.weather_scene_clear
    AtmosphereTheme.PARTLY_CLOUDY -> R.string.weather_scene_partly
    AtmosphereTheme.CLOUDS -> R.string.weather_scene_overcast
    AtmosphereTheme.FOG -> R.string.weather_scene_fog
    AtmosphereTheme.DRIZZLE -> R.string.weather_scene_drizzle
    AtmosphereTheme.RAIN -> R.string.weather_scene_rain
    AtmosphereTheme.STORM -> R.string.weather_scene_storm
    AtmosphereTheme.SNOW -> R.string.weather_scene_snow
    AtmosphereTheme.DAWN -> R.string.weather_lighting_dawn
    AtmosphereTheme.DUSK -> R.string.weather_lighting_dusk
    AtmosphereTheme.NIGHT -> R.string.weather_lighting_night
}
