package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AccentPreset
import com.example.data.AppThemeConfig
import com.example.data.CornerStyle
import com.example.data.SurfaceStyle
import com.example.data.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeCustomizerSheet(
    config: AppThemeConfig,
    onUpdateTheme: ((AppThemeConfig) -> AppThemeConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Customize Theme", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Personalize workspace brightness, studio surface tone, accent color, and UI geometry.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Appearance Mode")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    val icon = when (mode) {
                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                        ThemeMode.SYSTEM -> Icons.Rounded.SettingsBrightness
                    }
                    FilterChip(
                        selected = config.themeMode == mode,
                        onClick = { onUpdateTheme { it.copy(themeMode = mode) } },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_mode_${mode.name.lowercase()}"),
                    )
                }
            }

            if (config.themeMode != ThemeMode.LIGHT) {
                SectionHeader("Dark Surface Tone")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SurfaceStyle.entries.forEach { style ->
                        FilterChip(
                            selected = config.surfaceStyle == style,
                            onClick = { onUpdateTheme { it.copy(surfaceStyle = style) } },
                            label = { Text(style.label) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            SectionHeader("Studio Accent Color")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AccentPreset.entries.forEach { preset ->
                    val selected = !config.useCustomHue && config.accentPreset == preset
                    Surface(
                        onClick = {
                            onUpdateTheme { it.copy(accentPreset = preset, useCustomHue = false) }
                        },
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) Color(preset.hex) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.testTag("accent_${preset.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.hex)),
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF0A0D12),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Text(preset.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Custom Accent Hue", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = config.useCustomHue,
                    onCheckedChange = { enabled -> onUpdateTheme { it.copy(useCustomHue = enabled) } },
                )
            }

            if (config.useCustomHue) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFFFF3B30),
                                        Color(0xFFFFCC00),
                                        Color(0xFF34C759),
                                        Color(0xFF00C7BE),
                                        Color(0xFF007AFF),
                                        Color(0xFFAF52DE),
                                        Color(0xFFFF2D55),
                                        Color(0xFFFF3B30),
                                    )
                                )
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                    Slider(
                        value = config.customHue,
                        onValueChange = { hue -> onUpdateTheme { it.copy(customHue = hue, useCustomHue = true) } },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }

            SectionHeader("Corner Style")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CornerStyle.entries.forEach { corner ->
                    FilterChip(
                        selected = config.cornerStyle == corner,
                        onClick = { onUpdateTheme { it.copy(cornerStyle = corner) } },
                        label = { Text(corner.label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Done")
            }
        }
    }
}
