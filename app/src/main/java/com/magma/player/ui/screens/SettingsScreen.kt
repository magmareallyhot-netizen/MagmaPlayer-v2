package com.magma.player.ui.screens

import com.magma.player.ui.feedback.Switch
import com.magma.player.ui.theme.MagmaPanel
import com.magma.player.ui.navigation.LocalDockInset
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.stateDescription
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.ui.feedback.tactileClickable
import com.magma.player.ui.theme.MagmaOrange
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import com.magma.player.ui.feedback.tactileSelectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import com.magma.player.ui.feedback.TextButton
import androidx.compose.ui.platform.LocalContext
import com.magma.player.locale.MagmaLocales
import com.magma.player.widget.MagmaMusicWidget
import com.magma.player.ui.feedback.tactileToggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.magma.player.R
import com.magma.player.ui.components.LocalPlayerMode
import com.magma.player.ui.components.PlayerMode
import com.magma.player.ui.components.PlayerInteractionSettings
import com.magma.player.ui.atmosphere.magmaPress
import com.magma.player.ui.feedback.tactileClick
import com.magma.player.ui.feedback.tactileChange
import com.magma.player.ui.theme.LiquidGlass
import com.magma.player.ui.theme.LocalLiquidGlass
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.theme.MagmaStyle
import com.magma.player.ui.theme.magmaSurface
import kotlin.math.roundToInt

@Composable
internal fun SettingsScreen(
    style: MagmaStyle,
    language: String,
    haptics: Boolean,
    onHaptics: (Boolean) -> Unit,
    onPlayerMode: (PlayerMode) -> Unit,
    onVinylTutorial: () -> Unit,
    onLanguageChange: (String) -> Unit,
    slowVinyl: Boolean,
    onSlowVinylChange: (Boolean) -> Unit,
    onStyleChange: (MagmaStyle) -> Unit,
    onGlassChange: (LiquidGlass) -> Unit,
    saveGlass: () -> Unit,
    openAtmosphere: () -> Unit,
    openEqualizer: () -> Unit,
    openFolders: () -> Unit,
    library: LibraryViewModel = hiltViewModel(),
) {
    var opened by rememberSaveable { mutableStateOf("library") }
    val musicOnly by library.musicOnly.collectAsStateWithLifecycle()
    val hiddenAudio by library.hiddenAudio.collectAsStateWithLifecycle()
    fun toggle(group: String) { opened = if (opened == group) "" else group }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        LazyColumn(
            modifier = Modifier.statusBarsPadding().fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = MagmaDesign.ScreenMargin, top = MagmaDesign.ScreenMargin,
                end = MagmaDesign.ScreenMargin, bottom = MagmaDesign.ScreenMargin + LocalDockInset.current),
            verticalArrangement = Arrangement.spacedBy(MagmaDesign.CardGap),
        ) {
            item {
                Text(
                    stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.SansSerif),
                    modifier = Modifier.widthIn(max = 660.dp).fillMaxWidth().padding(bottom = 12.dp),
                )
            }
            item("playback") {
                SettingsGroup(Icons.Filled.Tune, R.string.settings_playback_title, R.string.settings_playback_detail,
                    opened == "playback", { toggle("playback") }) {
                    SettingsDestination(Icons.Filled.GraphicEq, R.string.nav_equalizer, openEqualizer)
                    PlayerInteractionSettings(LocalPlayerMode.current, haptics, onPlayerMode, onHaptics, onVinylTutorial)
                    SettingsSwitch(R.string.vinyl_slow, R.string.vinyl_slow_detail, slowVinyl, onSlowVinylChange)
                }
            }
            item("library") {
                SettingsGroup(Icons.Filled.Folder, R.string.nav_library, R.string.settings_library_detail,
                    opened == "library", { toggle("library") }) {
                    SettingsSwitch(R.string.library_music_only, R.string.library_music_only_detail, musicOnly, library::setMusicOnly)
                    if (musicOnly && hiddenAudio > 0) Text(
                        stringResource(R.string.library_hidden_count, hiddenAudio),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary,
                    )
                    SettingsDestination(Icons.Filled.Folder, R.string.settings_manage_folders, openFolders)
                }
            }
            item("appearance") {
                SettingsGroup(Icons.Filled.Palette, R.string.appearance_title, R.string.settings_look_detail,
                    opened == "appearance", { toggle("appearance") }) {
                    Column(Modifier.selectableGroup()) {
                        StyleChoice(style, MagmaStyle.LIQUID_GLASS, R.string.style_liquid_glass, R.string.style_liquid_glass_detail, onStyleChange)
                        StyleChoice(style, MagmaStyle.MODERNISM, R.string.style_modernism, R.string.style_modernism_detail, onStyleChange)
                    }
                    SettingsDestination(Icons.Filled.Cloud, R.string.nav_atmosphere, openAtmosphere)
                    if (style == MagmaStyle.LIQUID_GLASS) GlassSettings(onGlassChange, saveGlass)
                }
            }
            item("device") {
                SettingsGroup(Icons.Filled.Translate, R.string.settings_device_title, R.string.settings_device_detail,
                    opened == "device", { toggle("device") }) {
                    LanguageAndWidget(language, onLanguageChange)
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    icon: ImageVector, @StringRes title: Int, @StringRes detail: Int,
    expanded: Boolean, toggle: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val state = stringResource(if (expanded) R.string.settings_collapse else R.string.settings_expand)
    Column(Modifier.widthIn(max = 660.dp).fillMaxWidth().magmaSurface(refract = false, fill = MagmaPanel)) {
        Row(
            Modifier.fillMaxWidth().semantics { stateDescription = state }.tactileClickable(toggle)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MagmaOrange)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
        }
    }
}

@Composable
private fun SettingsSwitch(
    @StringRes title: Int, @StringRes detail: Int, checked: Boolean, update: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = MagmaDesign.TouchTarget)
            .tactileToggleable(checked, role = Role.Switch, onValueChange = update).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LanguageAndWidget(language: String, onLanguageChange: (String) -> Unit) {
    val context = LocalContext.current
    val hasPin = context.getSystemService(android.appwidget.AppWidgetManager::class.java).isRequestPinAppWidgetSupported
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.language_title), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup()) {
            MagmaLocales.choices.forEach { option ->
                val label = when (option) {
                    "it" -> R.string.language_italian
                    "en" -> R.string.language_english
                    "es" -> R.string.language_spanish
                    else -> R.string.language_system
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = MagmaDesign.TouchTarget)
                        .tactileSelectable(language == option, role = Role.RadioButton, onClick = { onLanguageChange(option) }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(language == option, onClick = null)
                    Text(stringResource(label))
                }
            }
        }
        Text(stringResource(R.string.widget_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        if (hasPin) {
            TextButton(onClick = { MagmaMusicWidget.requestPin(context) }) {
                Text(stringResource(R.string.widget_pin))
            }
        }
        Text(stringResource(R.string.widget_instructions), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GlassSettings(onChange: (LiquidGlass) -> Unit, save: () -> Unit) {
    val glass = LocalLiquidGlass.current
    Column(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
    ) {
        Text(stringResource(R.string.style_liquid_glass), style = MaterialTheme.typography.titleLarge)
        GlassSlider(R.string.glass_opacity, glass.opacity, save) { onChange(glass.copy(opacity = it)) }
        GlassSlider(R.string.glass_frost, glass.frost, save) { onChange(glass.copy(frost = it)) }
        GlassSlider(R.string.glass_refraction, glass.bend, save) { onChange(glass.copy(bend = it)) }
        GlassSlider(R.string.glass_reflection, glass.ember, save) { onChange(glass.copy(ember = it)) }
        TextButton(onClick = {
            onChange(LiquidGlass())
            save()
        }) {
            Text(stringResource(R.string.glass_reset))
        }
    }
}

@Composable
private fun GlassSlider(label: Int, value: Float, save: () -> Unit, change: (Float) -> Unit) {
    val title = stringResource(label)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.glass_percentage, (value * 100).roundToInt()),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(
        value = value, onValueChange = tactileChange(change), onValueChangeFinished = tactileClick(save),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = title },
    )
}

@Composable
private fun StyleChoice(
    current: MagmaStyle,
    option: MagmaStyle,
    title: Int,
    description: Int,
    onChange: (MagmaStyle) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = MagmaDesign.TouchTarget)
            .tactileSelectable(selected = current == option, role = Role.RadioButton, onClick = { onChange(option) })
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = current == option, onClick = null)
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(description), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsDestination(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().magmaPress(onClick)
            .heightIn(min = MagmaDesign.TouchTarget).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}
