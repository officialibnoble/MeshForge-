package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.geometry.CameraReconstructor
import com.example.core.geometry.MeshOperations
import com.example.core.geometry.PrimitiveFactory
import com.example.core.geometry.ReconstructionParams
import com.example.core.geometry.TextureRefiner
import com.example.core.io.ExportManager
import com.example.core.io.ExportResult
import com.example.core.io.MeshIO
import com.example.core.math.Vec3
import com.example.core.model.ColorFilterPreset
import com.example.core.model.ExportFormat
import com.example.core.model.LightColorPreset
import com.example.core.model.MaterialPreset
import com.example.core.model.PaintBrushMode
import com.example.core.model.PostProcessSettings
import com.example.core.model.PrimitiveType
import com.example.core.model.RenderMode
import com.example.core.model.ScanMode
import com.example.core.model.SceneEnvironment
import com.example.core.model.SceneObject
import com.example.core.model.SceneState
import com.example.core.model.SculptMode
import com.example.core.model.SkyboxPreset
import com.example.core.model.StudioToolTab
import com.example.core.model.TexturePattern
import com.example.data.AppThemeConfig
import com.example.data.MeshDatabase
import com.example.data.MeshProjectEntity
import com.example.data.MeshRepository
import com.example.data.ThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ScannerUiState(
    val mode: ScanMode = ScanMode.RELIEF_SLAB,
    val capturedFrames: List<Bitmap> = emptyList(),
    val params: ReconstructionParams = ReconstructionParams(),
    val isReconstructing: Boolean = false,
    val liveEdgeDensity: Float = 0f,
    val liveBrightness: Float = 0f,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val db = MeshDatabase.getInstance(application)
    private val repository = MeshRepository(application, db.meshDao())
    private val themePrefs = ThemePreferences(application)

    val themeConfig: StateFlow<AppThemeConfig> = themePrefs.themeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppThemeConfig(),
    )

    val libraryProjects: StateFlow<List<MeshProjectEntity>> = repository.projects.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _scene = MutableStateFlow(PrimitiveFactory.buildStarterSceneSculpture())
    val scene: StateFlow<SceneState> = _scene.asStateFlow()

    private val _scanner = MutableStateFlow(ScannerUiState())
    val scanner: StateFlow<ScannerUiState> = _scanner.asStateFlow()

    private val _activeToolTab = MutableStateFlow(StudioToolTab.TRANSFORM)
    val activeToolTab: StateFlow<StudioToolTab> = _activeToolTab.asStateFlow()

    private val _sculptMode = MutableStateFlow(SculptMode.PUSH)
    val sculptMode: StateFlow<SculptMode> = _sculptMode.asStateFlow()

    private val _sculptRadius = MutableStateFlow(0.65f)
    val sculptRadius: StateFlow<Float> = _sculptRadius.asStateFlow()

    private val _sculptStrength = MutableStateFlow(0.18f)
    val sculptStrength: StateFlow<Float> = _sculptStrength.asStateFlow()

    private val _paintMode = MutableStateFlow(PaintBrushMode.TINT)
    val paintMode: StateFlow<PaintBrushMode> = _paintMode.asStateFlow()

    private val _paintColorHex = MutableStateFlow(0xFF22D3EEL)
    val paintColorHex: StateFlow<Long> = _paintColorHex.asStateFlow()

    private val _paintRadius = MutableStateFlow(0.75f)
    val paintRadius: StateFlow<Float> = _paintRadius.asStateFlow()

    private val _vertexPickEnabled = MutableStateFlow(false)
    val vertexPickEnabled: StateFlow<Boolean> = _vertexPickEnabled.asStateFlow()

    private val _resetCameraTrigger = MutableStateFlow(0)
    val resetCameraTrigger: StateFlow<Int> = _resetCameraTrigger.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastExport = MutableStateFlow<ExportResult?>(null)
    val lastExport: StateFlow<ExportResult?> = _lastExport.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val undoStack = ArrayDeque<SceneState>()
    private val redoStack = ArrayDeque<SceneState>()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.seedStarterProjectsIfEmpty()
        }
    }

    // -------------------------------------------------------------------------
    // THEME CUSTOMIZATION
    // -------------------------------------------------------------------------
    fun updateTheme(transform: (AppThemeConfig) -> AppThemeConfig) {
        viewModelScope.launch { themePrefs.update(transform) }
    }

    // -------------------------------------------------------------------------
    // UNDO / REDO & STATE MUTATION
    // -------------------------------------------------------------------------
    private fun pushUndoSnapshot() {
        undoStack.addLast(_scene.value)
        if (undoStack.size > 16) undoStack.removeFirst()
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = false
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_scene.value)
        _scene.value = undoStack.removeLast()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        toast("Undid last change")
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_scene.value)
        _scene.value = redoStack.removeLast()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        toast("Redid change")
    }

    private fun updateSelectedObject(recordUndo: Boolean = false, transform: (SceneObject) -> SceneObject) {
        val current = _scene.value
        val target = current.selectedObject ?: return
        if (recordUndo) pushUndoSnapshot()
        _scene.value = current.copy(
            objects = current.objects.map { if (it.id == target.id) transform(it) else it }
        )
    }

    fun selectToolTab(tab: StudioToolTab) { _activeToolTab.value = tab }
    fun setRenderMode(mode: RenderMode) { _scene.value = _scene.value.copy(renderMode = mode) }
    fun toggleVertexPick() { _vertexPickEnabled.value = !_vertexPickEnabled.value }
    fun resetCamera() { _resetCameraTrigger.value += 1 }
    fun setSculptMode(mode: SculptMode) { _sculptMode.value = mode }
    fun setSculptRadius(r: Float) { _sculptRadius.value = r }
    fun setSculptStrength(s: Float) { _sculptStrength.value = s }
    fun setPaintMode(mode: PaintBrushMode) { _paintMode.value = mode }
    fun setPaintColor(hex: Long) { _paintColorHex.value = hex }
    fun setPaintRadius(r: Float) { _paintRadius.value = r }

    // -------------------------------------------------------------------------
    // SCENE OBJECT MANAGEMENT
    // -------------------------------------------------------------------------
    fun selectObject(id: String) {
        _scene.value = _scene.value.copy(selectedObjectId = id, selectedVertexIndex = null)
    }

    fun onViewportTap(objectId: String, vertexIndex: Int) {
        val current = _scene.value
        val obj = current.objects.firstOrNull { it.id == objectId } ?: return
        val tab = _activeToolTab.value
        _scene.value = current.copy(selectedObjectId = objectId, selectedVertexIndex = vertexIndex)

        val localPt = if (vertexIndex in 0 until obj.mesh.vertexCount) {
            Vec3(
                obj.mesh.positions[vertexIndex * 3],
                obj.mesh.positions[vertexIndex * 3 + 1],
                obj.mesh.positions[vertexIndex * 3 + 2],
            )
        } else null

        if (localPt != null && _vertexPickEnabled.value) {
            when (tab) {
                StudioToolTab.EDIT -> {
                    pushUndoSnapshot()
                    val sculpted = MeshOperations.sculptRadial(
                        obj.mesh, localPt, _sculptRadius.value, _sculptStrength.value, _sculptMode.value
                    )
                    _scene.value = _scene.value.copy(
                        objects = _scene.value.objects.map { if (it.id == objectId) it.copy(mesh = sculpted) else it }
                    )
                }
                StudioToolTab.TEXTURE -> {
                    pushUndoSnapshot()
                    val painted = TextureRefiner.paintVertexColorRadial(
                        obj.mesh, localPt, _paintRadius.value, 0.55f, _paintColorHex.value, _paintMode.value
                    )
                    _scene.value = _scene.value.copy(
                        objects = _scene.value.objects.map { if (it.id == objectId) it.copy(mesh = painted) else it }
                    )
                }
                else -> toast("Picked vertex #$vertexIndex on ${obj.name}")
            }
        }
    }

    fun addPrimitive(type: PrimitiveType) {
        pushUndoSnapshot()
        val mesh = PrimitiveFactory.create(type)
        val offsetX = (_scene.value.objects.size % 3) * 0.65f - 0.35f
        val obj = SceneObject(
            name = type.label,
            sourceKind = if (type == PrimitiveType.TERRAIN || type == PrimitiveType.ROOM_BOX) "environment" else "model",
            mesh = mesh,
            position = if (type == PrimitiveType.TERRAIN || type == PrimitiveType.ROOM_BOX) Vec3.ZERO else Vec3(offsetX, 0f, 0f),
            doubleSided = type == PrimitiveType.ROOM_BOX || type == PrimitiveType.TERRAIN,
        )
        _scene.value = _scene.value.copy(
            objects = _scene.value.objects + obj,
            selectedObjectId = obj.id,
            selectedVertexIndex = null,
        )
        toast("Added ${type.label} (${mesh.triangleCount} tris)")
    }

    fun duplicateSelected() {
        val target = _scene.value.selectedObject ?: return
        pushUndoSnapshot()
        val copy = target.copy(
            id = UUID.randomUUID().toString(),
            name = "${target.name} Copy",
            mesh = target.mesh.deepCopy(),
            position = target.position + Vec3(0.8f, 0f, 0.3f),
        )
        _scene.value = _scene.value.copy(objects = _scene.value.objects + copy, selectedObjectId = copy.id)
        toast("Duplicated ${target.name}")
    }

    fun deleteSelected() {
        val current = _scene.value
        val target = current.selectedObject ?: return
        pushUndoSnapshot()
        val remaining = current.objects.filterNot { it.id == target.id }
        _scene.value = current.copy(
            objects = remaining,
            selectedObjectId = remaining.firstOrNull()?.id,
            selectedVertexIndex = null,
        )
        toast("Removed ${target.name}")
    }

    fun toggleObjectVisibility(id: String) {
        _scene.value = _scene.value.copy(
            objects = _scene.value.objects.map { if (it.id == id) it.copy(visible = !it.visible) else it }
        )
    }

    // -------------------------------------------------------------------------
    // TRANSFORM & MATERIAL
    // -------------------------------------------------------------------------
    fun updatePosition(pos: Vec3) = updateSelectedObject { it.copy(position = pos) }
    fun updateRotation(rot: Vec3) = updateSelectedObject { it.copy(rotationDeg = rot) }
    fun updateScale(scale: Vec3) = updateSelectedObject { it.copy(scale = scale) }

    fun snapSelectedToGround() {
        val obj = _scene.value.selectedObject ?: return
        pushUndoSnapshot()
        val box = MeshOperations.computeBoundingBox(obj.mesh)
        val minY = box.min.y * obj.scale.y
        updateSelectedObject { it.copy(position = Vec3(it.position.x, -minY, it.position.z)) }
        toast("Snapped to ground plane")
    }

    fun applyMaterialPreset(preset: MaterialPreset) {
        updateSelectedObject(recordUndo = true) { obj ->
            obj.copy(
                material = obj.material.copy(
                    baseColorHex = preset.baseColorHex,
                    tintStrength = 0.72f,
                    shininess = preset.shininess,
                    specularStrength = preset.specularStrength,
                    metallic = preset.metallic,
                )
            )
        }
        toast("Applied ${preset.label} finish")
    }

    fun updateMaterial(transform: (com.example.core.model.MaterialSettings) -> com.example.core.model.MaterialSettings) {
        updateSelectedObject { it.copy(material = transform(it.material)) }
    }

    fun setTexturePattern(pattern: TexturePattern) {
        updateSelectedObject(recordUndo = true) { it.copy(material = it.material.copy(texturePattern = pattern)) }
    }

    fun clearCustomTexture() {
        updateSelectedObject { it.copy(material = it.material.copy(customTexturePath = null)) }
        toast("Cleared custom image texture")
    }

    fun applyCustomTextureFromUri(uri: Uri) {
        val obj = _scene.value.selectedObject ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not open image.")
                    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Invalid image format.")
                    val scaled = Bitmap.createScaledBitmap(raw, 512, 512, true)
                    val texDir = File(getApplication<Application>().filesDir, "textures").apply { mkdirs() }
                    val texFile = File(texDir, "${obj.id}_${System.currentTimeMillis()}.png")
                    FileOutputStream(texFile).use { scaled.compress(Bitmap.CompressFormat.PNG, 92, it) }
                    val projected = TextureRefiner.projectBitmapColorsOntoMesh(obj.mesh, scaled)
                    if (scaled != raw) scaled.recycle()
                    raw.recycle()
                    texFile.absolutePath to projected
                }
            }
            _isBusy.value = false
            result.onSuccess { (path, projectedMesh) ->
                pushUndoSnapshot()
                updateSelectedObject {
                    it.copy(
                        mesh = projectedMesh,
                        material = it.material.copy(
                            customTexturePath = path,
                            textureScale = 1f,
                            textureStrength = 0.85f,
                            tintStrength = 0f,
                            textureVersion = System.nanoTime(),
                        )
                    )
                }
                toast("Wrapped photo texture onto ${obj.name}")
            }.onFailure {
                toast("Failed to apply texture: ${it.message}")
            }
        }
    }

    // -------------------------------------------------------------------------
    // MESH GEOMETRY EDITING
    // -------------------------------------------------------------------------
    fun runMeshOp(label: String, op: (com.example.core.model.MeshData) -> com.example.core.model.MeshData) {
        val obj = _scene.value.selectedObject ?: return
        viewModelScope.launch {
            _isBusy.value = true
            pushUndoSnapshot()
            val updated = withContext(Dispatchers.Default) { op(obj.mesh) }
            _scene.value = _scene.value.copy(
                objects = _scene.value.objects.map { if (it.id == obj.id) it.copy(mesh = updated) else it }
            )
            _isBusy.value = false
            toast("$label (${updated.triangleCount} tris)")
        }
    }

    fun subdivide() = runMeshOp("Subdivided") { MeshOperations.subdivide(it) }
    fun smoothMesh() = runMeshOp("Smoothed mesh") { MeshOperations.laplacianSmooth(it, 0.48f, 2) }
    fun decimateMesh() = runMeshOp("Decimated mesh") { MeshOperations.decimate(it, 18) }
    fun extrudeTop() = runMeshOp("Extruded top") { MeshOperations.extrudeTop(it, 0.35f) }
    fun mirrorX() = runMeshOp("Mirrored X") { MeshOperations.mirrorX(it) }
    fun flipNormals() = runMeshOp("Flipped normals") { MeshOperations.flipNormals(it) }
    fun flatShade() = runMeshOp("Applied flat facets") { MeshOperations.toFlatShaded(it) }
    fun smoothNormals() = runMeshOp("Recomputed smooth normals") { MeshOperations.recomputeSmoothNormals(it) }
    fun normalizeSelected() = runMeshOp("Normalized size") { MeshOperations.centerAndNormalize(it, 2.0f, true) }

    fun applySculptAtSelected() {
        val obj = _scene.value.selectedObject ?: return
        val vIdx = _scene.value.selectedVertexIndex ?: (obj.mesh.vertexCount / 2)
        val center = if (vIdx in 0 until obj.mesh.vertexCount) {
            Vec3(obj.mesh.positions[vIdx * 3], obj.mesh.positions[vIdx * 3 + 1], obj.mesh.positions[vIdx * 3 + 2])
        } else MeshOperations.computeBoundingBox(obj.mesh).center
        runMeshOp("${_sculptMode.value.label} brush") {
            MeshOperations.sculptRadial(it, center, _sculptRadius.value, _sculptStrength.value, _sculptMode.value)
        }
    }

    fun nudgeSelectedVertex(delta: Vec3) {
        val obj = _scene.value.selectedObject ?: return
        val vIdx = _scene.value.selectedVertexIndex ?: return
        pushUndoSnapshot()
        val moved = MeshOperations.moveVertex(obj.mesh, vIdx, delta)
        updateSelectedObject { it.copy(mesh = moved) }
    }

    // -------------------------------------------------------------------------
    // TEXTURE REFINEMENT & POST-PROCESSING
    // -------------------------------------------------------------------------
    fun refineSmoothColors() = runMeshOp("Denoised surface texture") { TextureRefiner.smoothVertexColors(it, 0.55f) }
    fun refineSharpenColors() = runMeshOp("Sharpened texture detail") { TextureRefiner.sharpenVertexColors(it, 0.7f) }
    fun refineAutoBalance() = runMeshOp("Auto-balanced exposure") { TextureRefiner.autoBalanceColors(it) }
    fun refineFillShadows() = runMeshOp("Lifted dark shadows") { TextureRefiner.fillShadows(it, 0.28f) }

    fun bakePostProcessToMesh() {
        val obj = _scene.value.selectedObject ?: return
        val pp = _scene.value.environment.postProcess
        runMeshOp("Baked ${pp.filterPreset.label} filter to mesh") {
            TextureRefiner.bakePostProcessToColors(it, pp)
        }
    }

    fun applyFilterPreset(preset: ColorFilterPreset) {
        updateEnvironment { it.copy(postProcess = it.postProcess.withPreset(preset)) }
    }

    fun updatePostProcess(transform: (PostProcessSettings) -> PostProcessSettings) {
        updateEnvironment { it.copy(postProcess = transform(it.postProcess)) }
    }

    fun toggleBeforeAfter() {
        updateEnvironment { it.copy(postProcess = it.postProcess.copy(previewOriginal = !it.postProcess.previewOriginal)) }
    }

    fun updateEnvironment(transform: (SceneEnvironment) -> SceneEnvironment) {
        val cur = _scene.value
        _scene.value = cur.copy(environment = transform(cur.environment))
    }

    fun setSkybox(preset: SkyboxPreset) = updateEnvironment { it.copy(skybox = preset) }
    fun setLightColor(preset: LightColorPreset) = updateEnvironment { it.copy(lightColor = preset) }

    // -------------------------------------------------------------------------
    // CAMERA 3D SCANNER
    // -------------------------------------------------------------------------
    fun setScanMode(mode: ScanMode) { _scanner.value = _scanner.value.copy(mode = mode) }
    fun updateScanParams(transform: (ReconstructionParams) -> ReconstructionParams) {
        _scanner.value = _scanner.value.copy(params = transform(_scanner.value.params))
    }

    fun updateLiveCameraStats(edgeDensity: Float, brightness: Float) {
        _scanner.value = _scanner.value.copy(liveEdgeDensity = edgeDensity, liveBrightness = brightness)
    }

    fun addCapturedFrame(bitmap: Bitmap) {
        val cur = _scanner.value
        val maxFrames = if (cur.mode == ScanMode.MULTI_ANGLE_LOFT) 8 else 1
        val next = if (maxFrames == 1) listOf(bitmap) else (cur.capturedFrames + bitmap).takeLast(maxFrames)
        _scanner.value = cur.copy(capturedFrames = next)
        toast(if (maxFrames == 1) "Frame captured — ready to reconstruct" else "Captured angle ${next.size}/$maxFrames")
    }

    fun clearCapturedFrames() {
        _scanner.value = _scanner.value.copy(capturedFrames = emptyList())
    }

    fun importPhotoForScan(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching null
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                    val maxDim = 512
                    val scale = maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1)
                    if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * scale).toInt().coerceAtLeast(16),
                            (decoded.height * scale).toInt().coerceAtLeast(16),
                            true,
                        )
                    } else decoded
                }.getOrNull()
            }
            if (bmp != null) {
                addCapturedFrame(bmp)
            } else {
                toast("Could not decode selected photo.")
            }
        }
    }

    fun reconstructFromCaptured(onDone: () -> Unit) {
        val snap = _scanner.value
        if (snap.capturedFrames.isEmpty()) {
            toast("Capture a camera frame or pick a photo first.")
            return
        }
        viewModelScope.launch {
            _scanner.value = _scanner.value.copy(isReconstructing = true)
            val mesh = withContext(Dispatchers.Default) {
                when (snap.mode) {
                    ScanMode.RELIEF_SLAB -> CameraReconstructor.buildReliefMesh(snap.capturedFrames.last(), snap.params)
                    ScanMode.MULTI_ANGLE_LOFT -> CameraReconstructor.buildMultiAngleLoftMesh(snap.capturedFrames, snap.params)
                    ScanMode.ENVIRONMENT_DOME -> CameraReconstructor.buildEnvironmentDome(snap.capturedFrames.last(), snap.params)
                }
            }
            val label = when (snap.mode) {
                ScanMode.RELIEF_SLAB -> "Camera Relief Scan"
                ScanMode.MULTI_ANGLE_LOFT -> "360° Object Scan"
                ScanMode.ENVIRONMENT_DOME -> "3D Room Dome"
            }
            val obj = SceneObject(
                name = label,
                sourceKind = if (snap.mode == ScanMode.ENVIRONMENT_DOME) "environment" else "scan",
                mesh = mesh,
                doubleSided = snap.mode == ScanMode.ENVIRONMENT_DOME,
            )
            pushUndoSnapshot()
            _scene.value = _scene.value.copy(
                name = label,
                category = if (snap.mode == ScanMode.ENVIRONMENT_DOME) "environment" else "scan",
                objects = if (snap.mode == ScanMode.ENVIRONMENT_DOME) _scene.value.objects + obj else listOf(obj),
                selectedObjectId = obj.id,
                selectedVertexIndex = null,
                renderMode = RenderMode.SOLID,
            )
            _scanner.value = _scanner.value.copy(isReconstructing = false)
            _activeToolTab.value = StudioToolTab.TEXTURE
            _resetCameraTrigger.value += 1
            toast("Built 3D mesh: ${mesh.vertexCount} verts, ${mesh.triangleCount} tris")
            onDone()
        }
    }

    // -------------------------------------------------------------------------
    // LIBRARY SAVE / LOAD / IMPORT / EXPORT
    // -------------------------------------------------------------------------
    fun saveCurrentScene(customName: String? = null, saveAsNew: Boolean = false) {
        viewModelScope.launch {
            _isBusy.value = true
            val toSave = if (!customName.isNullOrBlank()) _scene.value.copy(name = customName.trim()) else _scene.value
            val saved = repository.saveScene(toSave, asNewId = saveAsNew)
            _scene.value = saved
            _isBusy.value = false
            toast("Saved \"${saved.name}\"")
        }
    }

    fun loadProject(id: String, onLoaded: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.loadScene(id)
            _isBusy.value = false
            res.onSuccess {
                undoStack.clear(); redoStack.clear()
                _canUndo.value = false; _canRedo.value = false
                _scene.value = it
                _resetCameraTrigger.value += 1
                toast("Opened \"${it.name}\"")
                onLoaded()
            }.onFailure {
                toast("Failed to open: ${it.message}")
            }
        }
    }

    fun renameProject(id: String, newName: String) {
        viewModelScope.launch { repository.renameProject(id, newName); toast("Renamed project") }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch { repository.duplicateProject(id); toast("Duplicated project") }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch { repository.deleteProject(id); toast("Deleted project") }
    }

    fun importFileFromUri(uri: Uri, onImported: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val read = ExportManager.readFromSafUri(getApplication(), uri)
            read.onSuccess { (name, bytes) ->
                val parsed = withContext(Dispatchers.Default) { MeshIO.importAuto(name, bytes) }
                parsed.onSuccess { importedScene ->
                    val saved = repository.saveScene(importedScene, asNewId = true)
                    _scene.value = saved
                    _resetCameraTrigger.value += 1
                    toast("Imported \"${saved.name}\" (${saved.totalTriangles} tris)")
                    onImported()
                }.onFailure {
                    toast("Import error: ${it.message}")
                }
            }.onFailure {
                toast("Could not read file: ${it.message}")
            }
            _isBusy.value = false
        }
    }

    fun exportAndShare(format: ExportFormat) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = ExportManager.exportToCache(getApplication(), _scene.value, format)
            _isBusy.value = false
            res.onSuccess { exp ->
                _lastExport.value = exp
                ExportManager.shareFile(getApplication(), exp.file, format.mimeType)
                toast("Exported ${exp.file.name} (${formatBytes(exp.sizeBytes)})")
            }.onFailure {
                toast("Export failed: ${it.message}")
            }
        }
    }

    fun exportToSafUri(uri: Uri, format: ExportFormat) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = ExportManager.writeToSafUri(getApplication(), uri, _scene.value, format)
            _isBusy.value = false
            res.onSuccess { bytes ->
                toast("Saved ${format.label} (${formatBytes(bytes)})")
            }.onFailure {
                toast("Save failed: ${it.message}")
            }
        }
    }

    fun newBlankScene() {
        pushUndoSnapshot()
        val cube = PrimitiveFactory.createCube(1.4f)
        val obj = SceneObject(name = "Starter Cube", mesh = cube)
        _scene.value = SceneState(
            name = "New Scene",
            category = "model",
            objects = listOf(obj),
            selectedObjectId = obj.id,
        )
        _resetCameraTrigger.value += 1
        toast("Created new scene")
    }

    private fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    companion object {
        fun formatBytes(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024f)
            else -> String.format("%.2f MB", bytes / (1024f * 1024f))
        }
    }
}
