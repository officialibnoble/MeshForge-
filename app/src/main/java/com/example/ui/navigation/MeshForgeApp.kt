package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ExportFormat
import com.example.ui.components.ImportExportSheet
import com.example.ui.components.ThemeCustomizerSheet
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.viewmodel.StudioViewModel

enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    STUDIO("studio", "Studio", Icons.Rounded.ViewInAr, Icons.Outlined.ViewInAr),
    SCAN("scan", "Scan", Icons.Rounded.PhotoCamera, Icons.Outlined.PhotoCamera),
    LIBRARY("library", "Library", Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen),
}

@Composable
fun MeshForgeApp(viewModel: StudioViewModel) {
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.STUDIO) }
    var showImportExport by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf<ExportFormat?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back from secondary tabs returns cleanly to Studio
    BackHandler(enabled = currentTab != AppTab.STUDIO) {
        currentTab = AppTab.STUDIO
    }

    // Zero-permission SAF Import 3D Mesh / Scene
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFileFromUri(uri) { currentTab = AppTab.STUDIO }
        }
    }

    // Zero-permission SAF Export 3D Mesh / Scene
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val fmt = pendingExportFormat
        if (uri != null && fmt != null) {
            viewModel.exportToSafUri(uri, fmt)
        }
        pendingExportFormat = null
    }

    // Zero-permission Photo Picker for Camera Scanner image import
    val scanPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importPhotoForScan(uri)
    }

    // Zero-permission Photo Picker for custom mesh surface texture
    val texturePhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.applyCustomTextureFromUri(uri)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        AppTab.STUDIO -> StudioScreen(
                            viewModel = viewModel,
                            onOpenImportExport = { showImportExport = true },
                            onOpenThemeCustomizer = { showThemeSheet = true },
                            onPickCustomTexture = {
                                texturePhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        )
                        AppTab.SCAN -> ScanScreen(
                            viewModel = viewModel,
                            onPickPhotoForScan = {
                                scanPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenThemeCustomizer = { showThemeSheet = true },
                            onReconstructionDone = { currentTab = AppTab.STUDIO },
                        )
                        AppTab.LIBRARY -> LibraryScreen(
                            viewModel = viewModel,
                            onOpenInStudio = { currentTab = AppTab.STUDIO },
                            onOpenImportExport = { showImportExport = true },
                            onOpenThemeCustomizer = { showThemeSheet = true },
                            onGoScan = { currentTab = AppTab.SCAN },
                        )
                    }
                }
            }
        }
    }

    if (showImportExport) {
        ImportExportSheet(
            scene = scene,
            onDismiss = { showImportExport = false },
            onImportClick = { importLauncher.launch(arrayOf("*/*")) },
            onSaveToDevice = { fmt ->
                pendingExportFormat = fmt
                val safeName = scene.name.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "meshforge" }
                exportLauncher.launch("$safeName.${fmt.extension}")
                showImportExport = false
            },
            onShareFormat = { fmt ->
                showImportExport = false
                viewModel.exportAndShare(fmt)
            },
        )
    }

    if (showThemeSheet) {
        ThemeCustomizerSheet(
            config = themeConfig,
            onUpdateTheme = viewModel::updateTheme,
            onDismiss = { showThemeSheet = false },
        )
    }
}
