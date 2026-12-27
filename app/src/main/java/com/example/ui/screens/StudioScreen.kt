package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.RenderMode
import com.example.core.model.StudioToolTab
import com.example.render.MeshViewport
import com.example.ui.components.LightAndPostProcessPanel
import com.example.ui.components.MeshEditToolPanel
import com.example.ui.components.SceneEnvironmentPanel
import com.example.ui.components.SurfaceTexturePanel
import com.example.ui.components.TransformToolPanel
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    onOpenImportExport: () -> Unit,
    onOpenThemeCustomizer: () -> Unit,
    onPickCustomTexture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeToolTab.collectAsStateWithLifecycle()
    val sculptMode by viewModel.sculptMode.collectAsStateWithLifecycle()
    val sculptRadius by viewModel.sculptRadius.collectAsStateWithLifecycle()
    val sculptStrength by viewModel.sculptStrength.collectAsStateWithLifecycle()
    val paintMode by viewModel.paintMode.collectAsStateWithLifecycle()
    val paintColorHex by viewModel.paintColorHex.collectAsStateWithLifecycle()
    val paintRadius by viewModel.paintRadius.collectAsStateWithLifecycle()
    val vertexPickEnabled by viewModel.vertexPickEnabled.collectAsStateWithLifecycle()
    val resetTrigger by viewModel.resetCameraTrigger.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

    var panelExpanded by remember { mutableStateOf(true) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveName by remember(scene.name) { mutableStateOf(scene.name) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpandedWidth = maxWidth >= 840.dp

        if (isExpandedWidth) {
            // Canonical Supporting-Pane layout for tablets & foldables
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    ViewportContainer(
                        scene = scene,
                        resetTrigger = resetTrigger,
                        vertexPickEnabled = vertexPickEnabled,
                        isBusy = isBusy,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        viewModel = viewModel,
                        onOpenImportExport = onOpenImportExport,
                        onOpenThemeCustomizer = onOpenThemeCustomizer,
                        onSaveClick = { saveName = scene.name; showSaveDialog = true },
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .width(360.dp)
                        .fillMaxHeight(),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ToolTabStrip(activeTab = activeTab, onSelect = viewModel::selectToolTab)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            ActiveToolContent(
                                activeTab = activeTab,
                                scene = scene,
                                sculptMode = sculptMode,
                                sculptRadius = sculptRadius,
                                sculptStrength = sculptStrength,
                                paintMode = paintMode,
                                paintColorHex = paintColorHex,
                                paintRadius = paintRadius,
                                vertexPickEnabled = vertexPickEnabled,
                                onPickCustomTexture = onPickCustomTexture,
                                viewModel = viewModel,
                            )
                        }
                    }
                }
            }
        } else {
            // Mobile-first vertical studio: dominant 3D canvas + collapsible inspector sheet
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    ViewportContainer(
                        scene = scene,
                        resetTrigger = resetTrigger,
                        vertexPickEnabled = vertexPickEnabled,
                        isBusy = isBusy,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        viewModel = viewModel,
                        onOpenImportExport = onOpenImportExport,
                        onOpenThemeCustomizer = onOpenThemeCustomizer,
                        onSaveClick = { saveName = scene.name; showSaveDialog = true },
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ToolTabStrip(activeTab = activeTab, onSelect = {
                                    viewModel.selectToolTab(it)
                                    panelExpanded = true
                                })
                            }
                            IconButton(
                                onClick = { panelExpanded = !panelExpanded },
                                modifier = Modifier.testTag("toggle_inspector_button"),
                            ) {
                                Icon(
                                    if (panelExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                    contentDescription = if (panelExpanded) "Collapse tools" else "Expand tools",
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = panelExpanded,
                            enter = expandVertically(spring()),
                            exit = shrinkVertically(spring()),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 265.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                ActiveToolContent(
                                    activeTab = activeTab,
                                    scene = scene,
                                    sculptMode = sculptMode,
                                    sculptRadius = sculptRadius,
                                    sculptStrength = sculptStrength,
                                    paintMode = paintMode,
                                    paintColorHex = paintColorHex,
                                    paintRadius = paintRadius,
                                    vertexPickEnabled = vertexPickEnabled,
                                    onPickCustomTexture = onPickCustomTexture,
                                    viewModel = viewModel,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save 3D Scene") },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Scene name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveCurrentScene(saveName)
                        showSaveDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ViewportContainer(
    scene: com.example.core.model.SceneState,
    resetTrigger: Int,
    vertexPickEnabled: Boolean,
    isBusy: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    viewModel: StudioViewModel,
    onOpenImportExport: () -> Unit,
    onOpenThemeCustomizer: () -> Unit,
    onSaveClick: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        MeshViewport(
            scene = scene,
            resetTrigger = resetTrigger,
            showVertexMarker = vertexPickEnabled || scene.selectedVertexIndex != null,
            onTapPick = viewModel::onViewportTap,
            modifier = Modifier.fillMaxSize(),
        )

        // Floating top bar with scene badge & quick actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(
                        text = scene.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${scene.totalVertices}v • ${scene.totalTriangles}t • ${scene.environment.postProcess.filterPreset.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::undo, enabled = canUndo) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = viewModel::redo, enabled = canRedo) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onSaveClick, modifier = Modifier.testTag("studio_save_button")) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save scene", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onOpenImportExport, modifier = Modifier.testTag("studio_io_button")) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import or export 3D files", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onOpenThemeCustomizer, modifier = Modifier.testTag("studio_theme_button")) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Customize app theme", modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // Bottom viewport overlay: Render mode pills + Reset Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RenderMode.entries.forEach { mode ->
                    FilterChip(
                        selected = scene.renderMode == mode,
                        onClick = { viewModel.setRenderMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                IconButton(
                    onClick = viewModel::resetCamera,
                    modifier = Modifier.testTag("reset_camera_button"),
                ) {
                    Icon(Icons.Rounded.CenterFocusWeak, contentDescription = "Reset camera", modifier = Modifier.size(20.dp))
                }
            }
        }

        if (isBusy) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text("Processing 3D geometry…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ToolTabStrip(
    activeTab: StudioToolTab,
    onSelect: (StudioToolTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StudioToolTab.entries.forEach { tab ->
            val icon: ImageVector = when (tab) {
                StudioToolTab.TRANSFORM -> Icons.Rounded.ViewInAr
                StudioToolTab.EDIT -> Icons.Rounded.AutoAwesome
                StudioToolTab.TEXTURE -> Icons.Rounded.FilterVintage
                StudioToolTab.LIGHT -> Icons.Rounded.Tune
                StudioToolTab.ENV -> Icons.Rounded.Landscape
            }
            FilterChip(
                selected = activeTab == tab,
                onClick = { onSelect(tab) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("tool_tab_${tab.name.lowercase()}"),
            )
        }
    }
}

@Composable
private fun ActiveToolContent(
    activeTab: StudioToolTab,
    scene: com.example.core.model.SceneState,
    sculptMode: com.example.core.model.SculptMode,
    sculptRadius: Float,
    sculptStrength: Float,
    paintMode: com.example.core.model.PaintBrushMode,
    paintColorHex: Long,
    paintRadius: Float,
    vertexPickEnabled: Boolean,
    onPickCustomTexture: () -> Unit,
    viewModel: StudioViewModel,
) {
    when (activeTab) {
        StudioToolTab.TRANSFORM -> TransformToolPanel(scene, viewModel)
        StudioToolTab.EDIT -> MeshEditToolPanel(scene, sculptMode, sculptRadius, sculptStrength, vertexPickEnabled, viewModel)
        StudioToolTab.TEXTURE -> SurfaceTexturePanel(scene, paintMode, paintColorHex, paintRadius, vertexPickEnabled, onPickCustomTexture, viewModel)
        StudioToolTab.LIGHT -> LightAndPostProcessPanel(scene, viewModel)
        StudioToolTab.ENV -> SceneEnvironmentPanel(scene, viewModel)
    }
}
