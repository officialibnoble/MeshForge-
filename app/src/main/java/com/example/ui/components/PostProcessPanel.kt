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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Deblur
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.ColorFilterPreset
import com.example.core.model.LightColorPreset
import com.example.core.model.PaintBrushMode
import com.example.core.model.SceneState
import com.example.core.model.TexturePattern
import com.example.ui.viewmodel.StudioViewModel

/**
 * Post-processing lighting, color filter grading, and real-time GLSL FX panel.
 */
@Composable
fun LightAndPostProcessPanel(
    scene: SceneState,
    viewModel: StudioViewModel,
) {
    val env = scene.environment
    val pp = env.postProcess
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Color Filter Presets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeader("Color Filter Presets", modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = { viewModel.toggleBeforeAfter() },
                modifier = Modifier.testTag("before_after_button"),
            ) {
                Icon(Icons.Rounded.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (pp.previewOriginal) "Original" else "FX Live")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ColorFilterPreset.entries.forEach { preset ->
                FilterChip(
                    selected = pp.filterPreset == preset && !pp.previewOriginal,
                    onClick = { viewModel.applyFilterPreset(preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("filter_${preset.name.lowercase()}"),
                )
            }
        }

        SectionHeader("Lighting Rig")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LightColorPreset.entries.forEach { lc ->
                val color = Color(lc.r, lc.g, lc.b)
                val selected = env.lightColor == lc
                Surface(
                    onClick = { viewModel.setLightColor(lc) },
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(color))
                        Text(lc.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        CadSlider("Key Azimuth", env.sunAzimuthDeg, 0f..360f, { v -> viewModel.updateEnvironment { it.copy(sunAzimuthDeg = v) } }, valueFormat = { "${it.toInt()}°" })
        CadSlider("Key Elevation", env.sunElevationDeg, 5f..88f, { v -> viewModel.updateEnvironment { it.copy(sunElevationDeg = v) } }, valueFormat = { "${it.toInt()}°" })
        CadSlider("Key Intensity", env.lightIntensity, 0.2f..2.4f, { v -> viewModel.updateEnvironment { it.copy(lightIntensity = v) } })
        CadSlider("Ambient Fill", env.ambientStrength, 0.05f..1.0f, { v -> viewModel.updateEnvironment { it.copy(ambientStrength = v) } })
        CadSlider("Rim Backlight", env.rimLightStrength, 0f..1.5f, { v -> viewModel.updateEnvironment { it.copy(rimLightStrength = v) } })

        SectionHeader("Color Grading & Post FX")
        CadSlider("Exposure", pp.exposure, -1.0f..1.5f, { v -> viewModel.updatePostProcess { it.copy(exposure = v, previewOriginal = false) } })
        CadSlider("Contrast", pp.contrast, 0.5f..1.9f, { v -> viewModel.updatePostProcess { it.copy(contrast = v, previewOriginal = false) } })
        CadSlider("Saturation", pp.saturation, 0f..2.0f, { v -> viewModel.updatePostProcess { it.copy(saturation = v, previewOriginal = false) } })
        CadSlider("Temperature", pp.temperature, -1f..1f, { v -> viewModel.updatePostProcess { it.copy(temperature = v, previewOriginal = false) } })
        CadSlider("Tint (G / M)", pp.tint, -1f..1f, { v -> viewModel.updatePostProcess { it.copy(tint = v, previewOriginal = false) } })
        CadSlider("Crevice AO", pp.aoStrength, 0f..1f, { v -> viewModel.updatePostProcess { it.copy(aoStrength = v, previewOriginal = false) } })
        CadSlider("Vignette", pp.vignette, 0f..1f, { v -> viewModel.updatePostProcess { it.copy(vignette = v, previewOriginal = false) } })
        CadSlider("Rim Glow", pp.rimGlow, 0f..1.2f, { v -> viewModel.updatePostProcess { it.copy(rimGlow = v, previewOriginal = false) } })
        CadSlider("Edge Outline", pp.outlineStrength, 0f..1f, { v -> viewModel.updatePostProcess { it.copy(outlineStrength = v, previewOriginal = false) } })
        CadSlider("Gamma", pp.gamma, 0.6f..1.6f, { v -> viewModel.updatePostProcess { it.copy(gamma = v, previewOriginal = false) } })

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Filmic ACES Tone Map", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = pp.filmicToneMap,
                onCheckedChange = { f -> viewModel.updatePostProcess { it.copy(filmicToneMap = f) } },
            )
        }

        Spacer(Modifier.height(4.dp))
        Button(
            onClick = { viewModel.bakePostProcessToMesh() },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bake_filter_button"),
        ) {
            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Bake Filter Into Mesh Colors")
        }
        Text(
            "Permanently applies your active color grading directly into vertex colors so OBJ, PLY, and glTF exports preserve the look.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * Surface texture editing, procedural grain overlay, custom photo wrapping,
 * camera-scan texture refinement (denoise/sharpen/balance/shadow fill), and vertex color painting.
 */
@Composable
fun SurfaceTexturePanel(
    scene: SceneState,
    paintMode: PaintBrushMode,
    paintColorHex: Long,
    paintRadius: Float,
    vertexPickEnabled: Boolean,
    onPickCustomTexture: () -> Unit,
    viewModel: StudioViewModel,
) {
    val obj = scene.selectedObject ?: return
    val mat = obj.material

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SectionHeader("Surface Texture Refiner")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = { viewModel.refineSmoothColors() },
                modifier = Modifier.testTag("refine_denoise_button"),
            ) {
                Icon(Icons.Rounded.BlurOn, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Denoise")
            }
            FilledTonalButton(
                onClick = { viewModel.refineSharpenColors() },
                modifier = Modifier.testTag("refine_sharpen_button"),
            ) {
                Icon(Icons.Rounded.Deblur, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sharpen")
            }
            FilledTonalButton(
                onClick = { viewModel.refineAutoBalance() },
                modifier = Modifier.testTag("refine_balance_button"),
            ) {
                Icon(Icons.Rounded.Contrast, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto Balance")
            }
            FilledTonalButton(
                onClick = { viewModel.refineFillShadows() },
                modifier = Modifier.testTag("refine_shadows_button"),
            ) {
                Icon(Icons.Rounded.BrightnessHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fill Shadows")
            }
        }

        SectionHeader("Procedural Surface Pattern")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TexturePattern.entries.forEach { pattern ->
                FilterChip(
                    selected = mat.texturePattern == pattern && mat.customTexturePath == null,
                    onClick = { viewModel.setTexturePattern(pattern) },
                    label = { Text(pattern.label) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onPickCustomTexture,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_custom_texture_button"),
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (mat.customTexturePath != null) "Replace Photo Tex" else "Apply Photo Tex")
            }
            if (mat.customTexturePath != null) {
                OutlinedButton(onClick = { viewModel.clearCustomTexture() }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear custom texture", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }

        CadSlider("Texture Strength", mat.textureStrength, 0f..1f, { v -> viewModel.updateMaterial { it.copy(textureStrength = v) } })
        CadSlider("Texture Scale", mat.textureScale, 0.5f..10f, { v -> viewModel.updateMaterial { it.copy(textureScale = v) } }, valueFormat = { String.format("%.1fx", it) })
        CadSlider("Micro-Bump Depth", mat.bumpStrength, 0f..1f, { v -> viewModel.updateMaterial { it.copy(bumpStrength = v) } })
        CadSlider("Roughness / Shine", mat.shininess, 4f..140f, { v -> viewModel.updateMaterial { it.copy(shininess = v) } }, valueFormat = { "${it.toInt()}" })
        CadSlider("Metallic", mat.metallic, 0f..1f, { v -> viewModel.updateMaterial { it.copy(metallic = v) } })
        CadSlider("Material Tint Mix", mat.tintStrength, 0f..1f, { v -> viewModel.updateMaterial { it.copy(tintStrength = v) } })

        SectionHeader("Retouch Paint Brush", trailing = if (vertexPickEnabled) "TAP MESH" else "OFF")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaintBrushMode.entries.forEach { mode ->
                FilterChip(
                    selected = paintMode == mode,
                    onClick = { viewModel.setPaintMode(mode) },
                    label = { Text(mode.label) },
                )
            }
        }
        val swatches = listOf(0xFF22D3EEL, 0xFFF59E0BL, 0xFF10B981L, 0xFFEF4444L, 0xFFA855F7L, 0xFFF1F5F9L, 0xFF1E293BL)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            swatches.forEach { hex ->
                val selected = paintColorHex == hex
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                            shape = CircleShape,
                        )
                        .clickable { viewModel.setPaintColor(hex) },
                )
            }
        }
        CadSlider("Paint Radius", paintRadius, 0.2f..2.0f, viewModel::setPaintRadius)
        OutlinedButton(
            onClick = { viewModel.toggleVertexPick() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (vertexPickEnabled) "Tap Mesh To Paint: ACTIVE" else "Enable Tap-to-Paint on Mesh")
        }
        Spacer(Modifier.height(6.dp))
    }
}
