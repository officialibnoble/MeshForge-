package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.ScanMode
import com.example.ui.components.CadSlider
import com.example.ui.components.SectionHeader
import com.example.ui.viewmodel.StudioViewModel
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.abs

@Composable
fun ScanScreen(
    viewModel: StudioViewModel,
    onPickPhotoForScan: () -> Unit,
    onOpenThemeCustomizer: () -> Unit,
    onReconstructionDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scanner by viewModel.scanner.collectAsStateWithLifecycle()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPerm = granted }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Camera 3D Scanner", style = MaterialTheme.typography.headlineSmall)
                Text(
                    scanner.mode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenThemeCustomizer) {
                Icon(Icons.Rounded.Palette, contentDescription = "Customize theme")
            }
        }

        // Reconstruction Mode Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ScanMode.entries.forEach { mode ->
                FilterChip(
                    selected = scanner.mode == mode,
                    onClick = { viewModel.setScanMode(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("scan_mode_${mode.name.lowercase()}"),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Camera Viewfinder or Permission Card
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .aspectRatio(4f / 3f),
        ) {
            if (hasCameraPerm && !LocalInspectionMode.current) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CameraPreviewBox(
                        lensFacing = lensFacing,
                        onCaptureReady = { imageCaptureRef = it },
                        onStats = viewModel::updateLiveCameraStats,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Live telemetry badge
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "EDGES ${(scanner.liveEdgeDensity * 100).toInt()}%  •  LUMA ${(scanner.liveBrightness * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }

                    // Switch lens button
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                    ) {
                        IconButton(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else CameraSelector.LENS_FACING_BACK
                            },
                        ) {
                            Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                        }
                    }

                    // Bottom capture bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                            shape = CircleShape,
                        ) {
                            IconButton(
                                onClick = onPickPhotoForScan,
                                modifier = Modifier.testTag("scan_pick_photo_button"),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick photo from gallery")
                            }
                        }

                        Surface(
                            onClick = {
                                val cap = imageCaptureRef ?: return@Surface
                                val exec = ContextCompat.getMainExecutor(context)
                                cap.takePicture(
                                    exec,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            imageProxyToBitmap(image)?.let { viewModel.addCapturedFrame(it) }
                                            image.close()
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            // Gracefully ignored; user can retry or pick photo
                                        }
                                    }
                                )
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(4.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("scan_shutter_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.CameraAlt,
                                    contentDescription = "Capture frame",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                            shape = CircleShape,
                        ) {
                            IconButton(
                                onClick = { viewModel.clearCapturedFrames() },
                                enabled = scanner.capturedFrames.isNotEmpty(),
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear captured frames")
                            }
                        }
                    }
                }
            } else {
                // Permission-needed / preview state with our crisp CAD scan illustration
                Box(modifier = Modifier.fillMaxSize()) {
                    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_scan_guide) else null
                    AsyncImage(
                        model = R.drawable.img_scan_guide,
                        contentDescription = "3D camera scanning diagram",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.62f)),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Enable Camera or Pick a Photo",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "Capture objects or rooms live to generate colored 3D meshes and environments on-device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.testTag("grant_camera_button"),
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enable Camera")
                            }
                            OutlinedButton(
                                onClick = onPickPhotoForScan,
                                modifier = Modifier.testTag("fallback_pick_photo_button"),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Photo")
                            }
                        }
                    }
                }
            }
        }

        // Captured Frames Strip
        if (scanner.capturedFrames.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            SectionHeader(
                "Captured Frames (${scanner.capturedFrames.size})",
                trailing = if (scanner.mode == com.example.core.model.ScanMode.MULTI_ANGLE_LOFT) "max 8 angles" else "ready",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                scanner.capturedFrames.forEachIndexed { idx, bmp ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(68.dp),
                    ) {
                        Box {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Captured frame ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                modifier = Modifier.align(Alignment.BottomEnd),
                            ) {
                                Text(
                                    "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Reconstruction Parameters
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionHeader("Reconstruction Settings")
            CadSlider(
                label = "Mesh Resolution",
                value = scanner.params.gridResolution.toFloat(),
                valueRange = 20f..72f,
                onValueChange = { v -> viewModel.updateScanParams { it.copy(gridResolution = v.toInt()) } },
                valueFormat = { "${it.toInt()}×${it.toInt()}" },
            )
            CadSlider(
                label = "Depth Relief Strength",
                value = scanner.params.depthStrength,
                valueRange = 0.2f..1.8f,
                onValueChange = { v -> viewModel.updateScanParams { it.copy(depthStrength = v) } },
            )
            CadSlider(
                label = "Edge Contour Boost",
                value = scanner.params.edgeBoost,
                valueRange = 0f..1.0f,
                onValueChange = { v -> viewModel.updateScanParams { it.copy(edgeBoost = v) } },
            )
            CadSlider(
                label = "Surface Smoothing Passes",
                value = scanner.params.smoothingPasses.toFloat(),
                valueRange = 0f..4f,
                onValueChange = { v -> viewModel.updateScanParams { it.copy(smoothingPasses = v.toInt()) } },
                valueFormat = { "${it.toInt()}" },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Invert Depth Map", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = scanner.params.invertDepth,
                    onCheckedChange = { inv -> viewModel.updateScanParams { it.copy(invertDepth = inv) } },
                )
            }
            if (scanner.mode == ScanMode.RELIEF_SLAB) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Watertight 3D-Print Base", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = scanner.params.watertightBase,
                        onCheckedChange = { wt -> viewModel.updateScanParams { it.copy(watertightBase = wt) } },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.reconstructFromCaptured(onReconstructionDone) },
                enabled = scanner.capturedFrames.isNotEmpty() && !scanner.isReconstructing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("build_3d_mesh_button"),
            ) {
                if (scanner.isReconstructing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Reconstructing 3D Mesh…")
                } else {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (scanner.capturedFrames.isEmpty()) "Capture or Pick a Photo First"
                        else "Build 3D ${if (scanner.mode == ScanMode.ENVIRONMENT_DOME) "Environment" else "Mesh"} & Edit"
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewBox(
    lensFacing: Int,
    onCaptureReady: (ImageCapture) -> Unit,
    onStats: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analyzerExecutor.shutdown() }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx -> PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } },
        update = { previewView ->
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                runCatching {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    val analyzer = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { ia ->
                            ia.setAnalyzer(analyzerExecutor) { proxy ->
                                val plane = proxy.planes.firstOrNull()
                                if (plane != null) {
                                    val buf = plane.buffer
                                    val stride = proxy.width / 16
                                    var sum = 0L; var edges = 0L; var cnt = 0
                                    var prev = 0
                                    val step = (stride * 4).coerceAtLeast(16)
                                    var i = 0
                                    while (i < buf.limit()) {
                                        val v = buf.get(i).toInt() and 0xFF
                                        sum += v
                                        if (cnt > 0 && abs(v - prev) > 22) edges++
                                        prev = v; cnt++; i += step
                                    }
                                    if (cnt > 0) {
                                        onStats(edges.toFloat() / cnt, sum.toFloat() / (cnt * 255f))
                                    }
                                }
                                proxy.close()
                            }
                        }

                    val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analyzer)
                    onCaptureReady(capture)
                }
            }, ContextCompat.getMainExecutor(context))
        },
    )
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? = runCatching {
    val raw = when (image.format) {
        ImageFormat.JPEG -> {
            val buffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
        ImageFormat.YUV_420_888 -> {
            val yBuf = image.planes[0].buffer
            val uBuf = image.planes[1].buffer
            val vBuf = image.planes[2].buffer
            val ySize = yBuf.remaining()
            val uSize = uBuf.remaining()
            val vSize = vBuf.remaining()
            val nv21 = ByteArray(ySize + uSize + vSize)
            yBuf.get(nv21, 0, ySize)
            vBuf.get(nv21, ySize, vSize)
            uBuf.get(nv21, ySize + vSize, uSize)
            val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
            val out = ByteArrayOutputStream()
            yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 85, out)
            val bytes = out.toByteArray()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
        else -> null
    } ?: return null

    val rotation = image.imageInfo.rotationDegrees
    val matrix = Matrix().apply { if (rotation != 0) postRotate(rotation.toFloat()) }
    val rotated = if (rotation != 0) Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true) else raw
    val maxDim = 512
    val scale = maxDim.toFloat() / maxOf(rotated.width, rotated.height).coerceAtLeast(1)
    if (scale < 1f) {
        Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * scale).toInt().coerceAtLeast(16),
            (rotated.height * scale).toInt().coerceAtLeast(16),
            true,
        )
    } else rotated
}.getOrNull()
