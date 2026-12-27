package com.magma.player.ui.screens

import com.magma.player.R
import androidx.compose.ui.res.stringResource
import com.magma.player.ui.navigation.LocalDockInset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material3.HorizontalDivider
import com.magma.player.player.EqualizerManager
import com.magma.player.ui.feedback.tactileChange
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Equalizer
import com.magma.player.ui.feedback.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import com.magma.player.ui.feedback.DropdownMenuItem
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import com.magma.player.ui.feedback.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import com.magma.player.ui.feedback.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary
import com.magma.player.ui.theme.MagmaTextTertiary

@Composable
fun EqualizerScreen(
    onBack: () -> Unit,
    viewModel: EqualizerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var presetMenuOpen by remember { mutableStateOf(false) }
    val links = LocalUriHandler.current
    val locale = LocalConfiguration.current.locales[0]
    val referenceLabel = state.referencePresets.firstOrNull { it.first == state.presetName }?.second
    val selectedPreset = when {
        referenceLabel != null -> "$referenceLabel · VLC"
        state.presetName == EqualizerManager.CUSTOM_PRESET -> stringResource(R.string.eq_custom_name)
        else -> state.presetName
    }
    var bassStrength by remember { mutableFloatStateOf(0f) }
    var bassInitialized by remember { mutableStateOf(false) }

    if (!bassInitialized) {
        bassInitialized = true
        bassStrength = state.bassBoostStrength
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, stringResource(R.string.navigate_up), tint = MagmaTextPrimary)
            }
            Text(
                text = stringResource(R.string.equalizer_upper),
                style = MaterialTheme.typography.labelLarge,
                color = MagmaTextSecondary,
                letterSpacing = 3.sp,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp + LocalDockInset.current),
        ) {
            /* ---- master switch ---- */
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MagmaSurface)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Equalizer,
                        contentDescription = null,
                        tint = if (state.enabled) MagmaOrange else MagmaTextSecondary,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.eq_processing),
                            style = MaterialTheme.typography.titleMedium,
                            color = MagmaTextPrimary,
                        )
                        Text(
                            text = if (state.enabled) {
                                stringResource(R.string.eq_enabled)
                            } else {
                                stringResource(R.string.eq_default)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MagmaTextSecondary,
                        )
                    }
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = tactileChange(viewModel::setEnabled),
                        enabled = state.available || state.sessionId != 0,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MagmaRed,
                            checkedThumbColor = MagmaOrange,
                            uncheckedTrackColor = MagmaDeep,
                            uncheckedThumbColor = MagmaTextSecondary,
                            uncheckedBorderColor = MagmaTextTertiary,
                        ),
                    )
                }
            }

            if (state.sessionId == 0) {
                item {
                    Text(
                        text = stringResource(R.string.eq_start_audio),
                        style = MaterialTheme.typography.bodySmall,
                        color = MagmaTextTertiary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }

            if (state.enabled && state.bandCount > 0) {
                /* ---- presets ---- */
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.eq_presets),
                            style = MaterialTheme.typography.titleMedium,
                            color = MagmaTextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Box2 {
                            TextButton(onClick = { presetMenuOpen = true }) {
                                Text(selectedPreset, color = MagmaOrange)
                            }
                            DropdownMenu(
                                expanded = presetMenuOpen,
                                onDismissRequest = { presetMenuOpen = false },
                            ) {
                                Text(stringResource(R.string.eq_reference_group), Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.titleSmall, color = MagmaOrange)
                                state.referencePresets.forEach { (id, name) ->
                                    DropdownMenuItem(text = { Text(name, color = MagmaTextPrimary) },
                                        onClick = {
                                            viewModel.selectPreset(id)
                                            presetMenuOpen = false
                                        })
                                }
                                HorizontalDivider()
                                if (state.presetNames.isNotEmpty()) Text(
                                    stringResource(R.string.eq_native_group), Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.titleSmall, color = MagmaOrange)
                                state.presetNames.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name, color = MagmaTextPrimary) },
                                        onClick = {
                                            viewModel.selectPreset(name)
                                            presetMenuOpen = false
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.eq_flat), color = MagmaTextSecondary) },
                                    onClick = {
                                        viewModel.resetToFlat()
                                        presetMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                        Text(stringResource(R.string.eq_reference_description),
                            style = MaterialTheme.typography.bodyMedium, color = MagmaTextSecondary)
                        TextButton(onClick = {
                            links.openUri("https://github.com/videolan/vlc/blob/3.0.24/modules/audio_filter/equalizer_presets.h")
                        }) { Text(stringResource(R.string.eq_reference_source)) }
                    }
                }

                /* ---- bands ---- */
                items(state.bandCount) { index ->
                    val freq = state.bandFrequenciesHz.getOrNull(index) ?: 0
                    val level = state.bandLevelsMb.getOrNull(index) ?: 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (freq >= 1000) {
                                String.format(locale, "%.1fk", freq / 1000.0)
                            } else {
                                "$freq"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MagmaTextSecondary,
                            modifier = Modifier.width(56.dp),
                        )
                        Slider(
                            value = level.toFloat(),
                            onValueChange = tactileChange { viewModel.setBandLevel(index, it.toInt()) },
                            valueRange = state.bandMinMb.toFloat()..state.bandMaxMb.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MagmaOrange,
                                activeTrackColor = MagmaRed,
                                inactiveTrackColor = MagmaDeep,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format(locale, "%+.1f dB", level / 100.0),
                            style = MaterialTheme.typography.labelMedium,
                            color = MagmaTextPrimary,
                            modifier = Modifier.width(80.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        )
                    }
                }

                /* ---- bass boost ---- */
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MagmaSurface)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.eq_bass),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (state.bassBoostAvailable) MagmaTextPrimary
                                    else MagmaTextTertiary,
                                )
                                Text(
                                    text = if (state.bassBoostAvailable) {
                                        stringResource(R.string.eq_off)
                                    } else {
                                        stringResource(R.string.eq_unsupported)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MagmaTextSecondary,
                                )
                            }
                            Switch(
                                checked = state.bassBoostEnabled,
                                onCheckedChange = tactileChange { on ->
                                    viewModel.setBassBoost(on, bassStrength)
                                },
                                enabled = state.bassBoostAvailable,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MagmaRed,
                                    checkedThumbColor = MagmaOrange,
                                    uncheckedTrackColor = MagmaDeep,
                                    uncheckedThumbColor = MagmaTextSecondary,
                                    uncheckedBorderColor = MagmaTextTertiary,
                                ),
                            )
                        }
                        if (state.bassBoostAvailable && state.bassBoostEnabled) {
                            Slider(
                                value = bassStrength,
                                onValueChange = tactileChange {
                                    bassStrength = it
                                    viewModel.setBassBoost(true, it)
                                },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MagmaOrange,
                                    activeTrackColor = MagmaRed,
                                    inactiveTrackColor = MagmaDeep,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                /* ---- actions ---- */
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::resetToFlat,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MagmaOrange,
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.eq_reset)) }

                        Button(
                            onClick = viewModel::disableAllProcessing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MagmaRed,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.eq_disable)) }
                    }
                }
            }

            if (state.enabled && state.bandCount == 0) {
                item {
                    Text(
                        text = stringResource(R.string.eq_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MagmaTextTertiary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }

            /* ---- disclaimer ---- */
            item {
                Text(
                    text = stringResource(R.string.eq_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MagmaTextTertiary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun Box2(content: @Composable () -> Unit) = androidx.compose.foundation.layout.Box {
    content()
}
