package com.magma.player.ui.feedback

import androidx.compose.material3.Switch as MaterialSwitch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Color
import com.magma.player.ui.theme.MagmaPanel
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaTextSecondary
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.selection.selectable as foundationSelectable
import androidx.compose.foundation.selection.toggleable as foundationToggleable
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem as MaterialMenuItem
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

@Composable
internal fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    MaterialIconButton(onClick = tactileClick(onClick), modifier = modifier, enabled = enabled, content = content)

@Composable
internal fun TextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(), content: @Composable RowScope.() -> Unit,
) = MaterialTextButton(onClick = tactileClick(onClick), modifier = modifier, enabled = enabled, colors = colors, content = content)

@Composable
internal fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(), content: @Composable RowScope.() -> Unit,
) = MaterialButton(onClick = tactileClick(onClick), modifier = modifier, enabled = enabled, colors = colors, content = content)

@Composable
internal fun OutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(), border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    content: @Composable RowScope.() -> Unit,
) = MaterialOutlinedButton(onClick = tactileClick(onClick), modifier = modifier, enabled = enabled,
    colors = colors, border = border, content = content)

@Composable
internal fun Switch(
    checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true,
) = MaterialSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled,
    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MagmaRed,
        uncheckedThumbColor = MagmaTextSecondary, uncheckedTrackColor = MagmaPanel))

@Composable
internal fun DropdownMenuItem(
    text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null, trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
) = MaterialMenuItem(text = text, onClick = tactileClick(onClick), modifier = modifier,
    leadingIcon = leadingIcon, trailingIcon = trailingIcon, enabled = enabled)

@Composable
internal fun Modifier.tactileSelectable(selected: Boolean, role: Role? = null, onClick: () -> Unit): Modifier =
    foundationSelectable(selected = selected, role = role, onClick = tactileClick(onClick))

@Composable
internal fun Modifier.tactileToggleable(value: Boolean, role: Role? = null, onValueChange: (Boolean) -> Unit): Modifier =
    foundationToggleable(value = value, role = role, onValueChange = tactileChange(onValueChange))

@Composable
internal fun Modifier.tactileClickable(onClick: () -> Unit): Modifier =
    foundationClickable(onClick = tactileClick(onClick))

