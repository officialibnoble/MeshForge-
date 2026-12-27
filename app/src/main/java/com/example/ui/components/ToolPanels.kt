package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.math.Vec3
import com.example.core.model.MaterialPreset
import com.example.core.model.PrimitiveType
import com.example.core.model.SceneState
import com.example.core.model.SculptMode
import com.example.core.model.SkyboxPreset
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun TransformToolPanel(
    scene: SceneState,
    viewModel: StudioViewModel,
) {
    val obj = scene.selectedObject
    if (obj == null) {
        Text(
            "No object selected. Tap + to add a 3D primitive or scan one with the camera.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(obj.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${obj.mesh.vertexCount} verts • ${obj.mesh.triangleCount} tris",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                IconButton(
                    onClick = { viewModel.snapSelectedToGround() },
                    modifier = Modifier.testTag("snap_ground_button"),
                ) {
                    Icon(Icons.Rounded.Height, contentDescription = "Snap to ground", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { viewModel.duplicateSelected() },
                    modifier = Modifier.testTag("duplicate_object_button"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate object", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { viewModel.deleteSelected() },
                    modifier = Modifier.testTag("delete_object_button"),
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete object",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        SectionHeader("Position", trailing = "m")
        CadSlider("X", obj.position.x, -4f..4f, { viewModel.updatePosition(obj.position.copy(x = it)) })
        CadSlider("Y", obj.position.y, -2f..4f, { viewModel.updatePosition(obj.position.copy(y = it)) })
        CadSlider("Z", obj.position.z, -4f..4f, { viewModel.updatePosition(obj.position.copy(z = it)) })

        SectionHeader("Rotation", trailing = "deg")
        CadSlider("Pitch X", obj.rotationDeg.x, -180f..180f, { viewModel.updateRotation(obj.rotationDeg.copy(x = it)) }, valueFormat = { "${it.toInt()}°" })
        CadSlider("Yaw Y", obj.rotationDeg.y, -180f..180f, { viewModel.updateRotation(obj.rotationDeg.copy(y = it)) }, valueFormat = { "${it.toInt()}°" })
        CadSlider("Roll Z", obj.rotationDeg.z, -180f..180f, { viewModel.updateRotation(obj.rotationDeg.copy(z = it)) }, valueFormat = { "${it.toInt()}°" })

        SectionHeader("Uniform Scale")
        val avgScale = (obj.scale.x + obj.scale.y + obj.scale.z) / 3f
        CadSlider("Scale", avgScale, 0.2f..3.0f, { viewModel.updateScale(Vec3(it, it, it)) }, valueFormat = { String.format("%.2fx", it) })

        SectionHeader("Material Finish")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaterialPreset.entries.forEach { preset ->
                Surface(
                    onClick = { viewModel.applyMaterialPreset(preset) },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(preset.baseColorHex))
                        )
                        Text(preset.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun MeshEditToolPanel(
    scene: SceneState,
    sculptMode: SculptMode,
    sculptRadius: Float,
    sculptStrength: Float,
    vertexPickEnabled: Boolean,
    viewModel: StudioViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHeader("Topology & Geometry")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolActionChip("Subdivide", Icons.Rounded.GridOn, "op_subdivide") { viewModel.subdivide() }
            ToolActionChip("Smooth", Icons.Rounded.AutoAwesome, "op_smooth") { viewModel.smoothMesh() }
            ToolActionChip("Decimate", Icons.Rounded.Compress, "op_decimate") { viewModel.decimateMesh() }
            ToolActionChip("Extrude Top", Icons.Rounded.UnfoldMore, "op_extrude") { viewModel.extrudeTop() }
            ToolActionChip("Mirror X", Icons.Rounded.Flip, "op_mirror") { viewModel.mirrorX() }
            ToolActionChip("Flip Normals", Icons.Rounded.SyncAlt, "op_flip") { viewModel.flipNormals() }
            ToolActionChip("Flat Facets", Icons.Rounded.Layers, "op_flat") { viewModel.flatShade() }
            ToolActionChip("Normalize", Icons.Rounded.CenterFocusStrong, "op_normalize") { viewModel.normalizeSelected() }
        }

        SectionHeader(
            "Radial Sculpt Brush",
            trailing = scene.selectedVertexIndex?.let { "v#$it" } ?: "tap mesh",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SculptMode.entries.forEach { mode ->
                FilterChip(
                    selected = sculptMode == mode,
                    onClick = { viewModel.setSculptMode(mode) },
                    label = { Text(mode.label) },
                )
            }
        }
        CadSlider("Brush Radius", sculptRadius, 0.15f..1.8f, viewModel::setSculptRadius)
        CadSlider("Strength", sculptStrength, 0.04f..0.60f, viewModel::setSculptStrength)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { viewModel.toggleVertexPick() },
                modifier = Modifier
                    .weight(1f)
                    .testTag("toggle_sculpt_tap_button"),
            ) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (vertexPickEnabled) "Tap Sculpt: ON" else "Tap Sculpt: OFF")
            }
            FilledTonalButton(
                onClick = { viewModel.applySculptAtSelected() },
                modifier = Modifier
                    .weight(1f)
                    .testTag("apply_sculpt_button"),
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Apply Brush")
            }
        }

        if (scene.selectedVertexIndex != null) {
            SectionHeader("Nudge Vertex #${scene.selectedVertexIndex}")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "+X" to Vec3(0.08f, 0f, 0f),
                    "-X" to Vec3(-0.08f, 0f, 0f),
                    "+Y" to Vec3(0f, 0.08f, 0f),
                    "-Y" to Vec3(0f, -0.08f, 0f),
                    "+Z" to Vec3(0f, 0f, 0.08f),
                    "-Z" to Vec3(0f, 0f, -0.08f),
                ).forEach { (label, delta) ->
                    FilledTonalButton(
                        onClick = { viewModel.nudgeSelectedVertex(delta) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun SceneEnvironmentPanel(
    scene: SceneState,
    viewModel: StudioViewModel,
) {
    val env = scene.environment
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SectionHeader("Add 3D Objects & Environments")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrimitiveType.entries.forEach { p ->
                FilledTonalButton(
                    onClick = { viewModel.addPrimitive(p) },
                    modifier = Modifier.testTag("add_primitive_${p.name.lowercase()}"),
                ) {
                    Text("+ ${p.label}")
                }
            }
        }

        SectionHeader("Scene Objects (${scene.objects.size})")
        scene.objects.forEach { obj ->
            val selected = obj.id == scene.selectedObject?.id
            Surface(
                onClick = { viewModel.selectObject(obj.id) },
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(obj.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${obj.sourceKind.uppercase()} • ${obj.mesh.triangleCount} tris",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.toggleObjectVisibility(obj.id) }) {
                        Icon(
                            if (obj.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (obj.visible) "Hide ${obj.name}" else "Show ${obj.name}",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        SectionHeader("Backdrop Environment")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SkyboxPreset.entries.forEach { sky ->
                val isActive = env.skybox == sky
                FilterChip(
                    selected = isActive,
                    onClick = { viewModel.setSkybox(sky) },
                    label = { Text(sky.label) },
                )
            }
        }

        CadSlider("Atmosphere Fog", env.fogDensity, 0f..0.14f, { d -> viewModel.updateEnvironment { it.copy(fogDensity = d) } })
        CadSlider("Camera FOV", env.fovDeg, 30f..75f, { f -> viewModel.updateEnvironment { it.copy(fovDeg = f) } }, valueFormat = { "${it.toInt()}°" })

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Show Floor Grid", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = env.showGrid, onCheckedChange = { g -> viewModel.updateEnvironment { it.copy(showGrid = g) } })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Show XYZ Axes", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = env.showAxes, onCheckedChange = { a -> viewModel.updateEnvironment { it.copy(showAxes = a) } })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Turntable Auto-Orbit", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = env.turntable, onCheckedChange = { t -> viewModel.updateEnvironment { it.copy(turntable = t) } })
        }
    }
}

@Composable
private fun ToolActionChip(
    label: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.testTag(tag),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
