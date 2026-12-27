package com.example.core.model

import com.example.core.math.Vec3
import java.util.UUID

/**
 * Core indexed triangle mesh representation.
 * All arrays use compact primitive types for high performance on GL ES & real-time sculpting.
 */
class MeshData(
    val positions: FloatArray,  // length = vertexCount * 3
    val normals: FloatArray,    // length = vertexCount * 3
    val colors: FloatArray,     // length = vertexCount * 3 (RGB in 0..1)
    val uvs: FloatArray,        // length = vertexCount * 2 (UV in 0..1)
    val indices: IntArray,      // length = triangleCount * 3
    val version: Long = System.nanoTime(),
) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = indices.size / 3

    fun deepCopy(newVersion: Long = System.nanoTime()): MeshData = MeshData(
        positions = positions.copyOf(),
        normals = normals.copyOf(),
        colors = colors.copyOf(),
        uvs = uvs.copyOf(),
        indices = indices.copyOf(),
        version = newVersion,
    )

    fun withColorArrays(newColors: FloatArray): MeshData = MeshData(
        positions = positions.copyOf(),
        normals = normals.copyOf(),
        colors = newColors,
        uvs = uvs.copyOf(),
        indices = indices.copyOf(),
        version = System.nanoTime(),
    )
}

enum class RenderMode(val label: String) {
    SOLID("Solid"),
    SHADED_WIRE("Shaded+Wire"),
    WIREFRAME("Wireframe"),
    POINT_CLOUD("Points"),
    NORMALS("Normals"),
}

enum class PrimitiveType(val label: String) {
    CUBE("Cube"),
    SPHERE("Sphere"),
    CYLINDER("Cylinder"),
    CONE("Cone"),
    TORUS("Torus"),
    PYRAMID("Pyramid"),
    TERRAIN("Terrain"),
    ROOM_BOX("Room Shell"),
}

enum class MaterialPreset(
    val label: String,
    val baseColorHex: Long,
    val shininess: Float,
    val specularStrength: Float,
    val metallic: Float,
) {
    CERAMIC_CYAN("Cyan Ceramic", 0xFF38BDF8, 64f, 0.72f, 0.15f),
    MATTE_CLAY("Matte Clay", 0xFFCBD5E1, 10f, 0.18f, 0.0f),
    BRUSHED_STEEL("Steel", 0xFF94A3B8, 96f, 0.90f, 0.85f),
    TERRACOTTA("Terracotta", 0xFFD97757, 16f, 0.25f, 0.0f),
    FORGE_GOLD("Forge Gold", 0xFFF5B041, 110f, 0.95f, 0.92f),
    OBSIDIAN("Obsidian", 0xFF334155, 88f, 0.80f, 0.45f),
    EMERALD_GLASS("Jade", 0xFF10B981, 80f, 0.75f, 0.20f),
    ALABASTER("Alabaster", 0xFFF1F5F9, 28f, 0.35f, 0.05f),
}

enum class TexturePattern(val label: String) {
    NONE("None"),
    BRUSHED_METAL("Brushed"),
    STONE_GRAIN("Stone"),
    CONCRETE("Concrete"),
    CERAMIC_GRID("Tile"),
    WOOD_FIBER("Wood"),
    CARBON_WEAVE("Carbon"),
    TOPO_CONTOUR("Contour"),
    MICRO_NOISE("Grain"),
}

enum class ColorFilterPreset(
    val label: String,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val brightness: Float = 0f,
    val temperature: Float = 0f, // -1 cool .. +1 warm
    val tint: Float = 0f,        // -1 green .. +1 magenta
    val gamma: Float = 1f,
    val vignette: Float = 0.2f,
    val aoStrength: Float = 0.35f,
    val outlineStrength: Float = 0f,
    val rimGlow: Float = 0.25f,
    val monochromeAmount: Float = 0f,
    val sepiaAmount: Float = 0f,
    val filmicToneMap: Boolean = true,
) {
    ORIGINAL(
        label = "Original",
        exposure = 0f, contrast = 1.0f, saturation = 1.0f,
        vignette = 0.15f, aoStrength = 0.25f, rimGlow = 0.2f,
    ),
    STUDIO_CLEAN(
        label = "Studio",
        exposure = 0.12f, contrast = 1.12f, saturation = 1.08f,
        temperature = 0.05f, gamma = 0.96f, vignette = 0.22f,
        aoStrength = 0.42f, rimGlow = 0.38f,
    ),
    CLAY_SCULPT(
        label = "Clay",
        exposure = 0.05f, contrast = 1.18f, saturation = 0.18f,
        temperature = 0.22f, tint = 0.05f, vignette = 0.28f,
        aoStrength = 0.62f, rimGlow = 0.15f,
    ),
    CINEMA_WARM(
        label = "Warm",
        exposure = 0.08f, contrast = 1.15f, saturation = 1.22f,
        temperature = 0.42f, tint = 0.04f, vignette = 0.40f,
        aoStrength = 0.45f, rimGlow = 0.35f,
    ),
    ARCTIC_COOL(
        label = "Arctic",
        exposure = 0.10f, contrast = 1.08f, saturation = 0.92f,
        temperature = -0.45f, tint = -0.06f, vignette = 0.24f,
        aoStrength = 0.38f, rimGlow = 0.48f,
    ),
    BLUEPRINT(
        label = "Blueprint",
        exposure = 0.0f, contrast = 1.35f, saturation = 1.4f,
        temperature = -0.7f, tint = -0.1f, vignette = 0.35f,
        aoStrength = 0.30f, outlineStrength = 0.82f, rimGlow = 0.72f,
    ),
    SEPIA_BRONZE(
        label = "Bronze",
        exposure = 0.02f, contrast = 1.20f, saturation = 0.75f,
        temperature = 0.35f, vignette = 0.45f, aoStrength = 0.50f,
        sepiaAmount = 0.78f,
    ),
    NOIR_INK(
        label = "Noir",
        exposure = 0.0f, contrast = 1.48f, saturation = 0.0f,
        vignette = 0.55f, aoStrength = 0.70f, outlineStrength = 0.35f,
        rimGlow = 0.55f, monochromeAmount = 1.0f,
    ),
    CYBER_NEON(
        label = "Cyber",
        exposure = 0.16f, contrast = 1.32f, saturation = 1.65f,
        temperature = -0.25f, tint = 0.32f, vignette = 0.48f,
        aoStrength = 0.35f, rimGlow = 0.85f,
    ),
    VINTAGE(
        label = "Vintage",
        exposure = -0.04f, contrast = 0.92f, saturation = 0.80f,
        brightness = 0.05f, temperature = 0.26f, tint = 0.10f,
        gamma = 1.06f, vignette = 0.46f, aoStrength = 0.28f,
        sepiaAmount = 0.25f,
    ),
}

enum class LightColorPreset(val label: String, val r: Float, val g: Float, val b: Float) {
    NEUTRAL("Neutral", 1.0f, 0.99f, 0.97f),
    TUNGSTEN("Tungsten", 1.0f, 0.84f, 0.66f),
    DAYLIGHT("Daylight", 0.92f, 0.96f, 1.0f),
    GOLDEN("Golden", 1.0f, 0.78f, 0.48f),
    CYAN_RIM("Cyan", 0.55f, 0.92f, 1.0f),
    AMBER("Amber", 1.0f, 0.68f, 0.25f),
}

enum class SkyboxPreset(
    val label: String,
    val topHex: Long,
    val bottomHex: Long,
    val gridHex: Long,
) {
    OBSIDIAN_STUDIO("Studio", 0xFF141B24, 0xFF0A0D12, 0xFF28384A),
    SUNSET_HORIZON("Sunset", 0xFF2C1E38, 0xFF6B3A2A, 0xFF7C4D3B),
    ARCTIC_LIGHT("Arctic", 0xFF334E68, 0xFF9FB3C8, 0xFF627D98),
    BLUEPRINT_CAD("Blueprint", 0xFF0B2545, 0xFF133C6B, 0xFF22D3EE),
    CYBER_GRID("Cyber", 0xFF0D0821, 0xFF1A103C, 0xFF00E5FF),
    VOID_BLACK("Void", 0xFF05070A, 0xFF05070A, 0xFF1F2937),
}

data class PostProcessSettings(
    val filterPreset: ColorFilterPreset = ColorFilterPreset.STUDIO_CLEAN,
    val exposure: Float = 0.08f,       // -1.0 .. +1.5
    val contrast: Float = 1.08f,       // 0.5 .. 2.0
    val saturation: Float = 1.05f,     // 0.0 .. 2.0
    val brightness: Float = 0.0f,      // -0.4 .. +0.4
    val temperature: Float = 0.04f,    // -1.0 .. +1.0
    val tint: Float = 0.0f,            // -1.0 .. +1.0
    val gamma: Float = 1.0f,           // 0.6 .. 1.8
    val vignette: Float = 0.20f,       // 0.0 .. 1.0
    val aoStrength: Float = 0.35f,     // 0.0 .. 1.0
    val outlineStrength: Float = 0.0f, // 0.0 .. 1.0
    val rimGlow: Float = 0.30f,        // 0.0 .. 1.2
    val monochromeAmount: Float = 0f,  // 0.0 .. 1.0
    val sepiaAmount: Float = 0f,       // 0.0 .. 1.0
    val filmicToneMap: Boolean = true,
    val previewOriginal: Boolean = false,
) {
    fun withPreset(preset: ColorFilterPreset): PostProcessSettings = copy(
        filterPreset = preset,
        exposure = preset.exposure,
        contrast = preset.contrast,
        saturation = preset.saturation,
        brightness = preset.brightness,
        temperature = preset.temperature,
        tint = preset.tint,
        gamma = preset.gamma,
        vignette = preset.vignette,
        aoStrength = preset.aoStrength,
        outlineStrength = preset.outlineStrength,
        rimGlow = preset.rimGlow,
        monochromeAmount = preset.monochromeAmount,
        sepiaAmount = preset.sepiaAmount,
        filmicToneMap = preset.filmicToneMap,
        previewOriginal = false,
    )
}

data class SceneEnvironment(
    val skybox: SkyboxPreset = SkyboxPreset.OBSIDIAN_STUDIO,
    val sunAzimuthDeg: Float = 42f,
    val sunElevationDeg: Float = 52f,
    val lightIntensity: Float = 1.15f,
    val lightColor: LightColorPreset = LightColorPreset.NEUTRAL,
    val ambientStrength: Float = 0.34f,
    val rimLightStrength: Float = 0.45f,
    val fogDensity: Float = 0.02f,
    val showGrid: Boolean = true,
    val showAxes: Boolean = true,
    val turntable: Boolean = false,
    val fovDeg: Float = 48f,
    val postProcess: PostProcessSettings = PostProcessSettings(),
)

data class MaterialSettings(
    val baseColorHex: Long = 0xFFFFFFFF,
    val useVertexColors: Boolean = true,
    val tintStrength: Float = 0.0f, // 0 = pure vertex color, 1 = solid baseColorHex
    val shininess: Float = 36f,
    val specularStrength: Float = 0.42f,
    val metallic: Float = 0.15f,
    val texturePattern: TexturePattern = TexturePattern.NONE,
    val textureScale: Float = 2.5f,
    val textureStrength: Float = 0.35f,
    val bumpStrength: Float = 0.25f,
    val customTexturePath: String? = null,
    val textureVersion: Long = 0L,
)

data class SceneObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sourceKind: String = "model", // "model", "scan", "environment", "imported"
    val mesh: MeshData,
    val position: Vec3 = Vec3.ZERO,
    val rotationDeg: Vec3 = Vec3.ZERO,
    val scale: Vec3 = Vec3.ONE,
    val visible: Boolean = true,
    val material: MaterialSettings = MaterialSettings(),
    val doubleSided: Boolean = false,
)

data class SceneState(
    val projectId: String? = null,
    val name: String = "Untitled Scene",
    val category: String = "model", // "model", "scan", "environment", "imported"
    val objects: List<SceneObject> = emptyList(),
    val selectedObjectId: String? = null,
    val selectedVertexIndex: Int? = null,
    val environment: SceneEnvironment = SceneEnvironment(),
    val renderMode: RenderMode = RenderMode.SHADED_WIRE,
) {
    val selectedObject: SceneObject?
        get() = objects.firstOrNull { it.id == selectedObjectId } ?: objects.firstOrNull()

    val totalVertices: Int get() = objects.sumOf { it.mesh.vertexCount }
    val totalTriangles: Int get() = objects.sumOf { it.mesh.triangleCount }
}

enum class SculptMode(val label: String) {
    PUSH("Inflate"),
    PULL("Carve"),
    SMOOTH("Smooth"),
    FLATTEN("Flatten"),
    NOISE("Relief"),
}

enum class PaintBrushMode(val label: String) {
    TINT("Tint"),
    LIGHTEN("Brighten"),
    DARKEN("Darken"),
    SATURATE("Saturate"),
    DESATURATE("Mute"),
    SMOOTH_COLOR("Blend"),
}

enum class ScanMode(val label: String, val subtitle: String) {
    RELIEF_SLAB("Heightmap Mesh", "Photo luminance & edges to solid 3D relief"),
    MULTI_ANGLE_LOFT("360° Object Loft", "Capture 2–8 angles into a radial 3D mesh"),
    ENVIRONMENT_DOME("3D Room Dome", "Curved camera-mapped 3D environment shell"),
}

enum class StudioToolTab(val label: String) {
    TRANSFORM("Transform"),
    EDIT("Mesh"),
    TEXTURE("Look & Tex"),
    LIGHT("Light & FX"),
    ENV("Scene"),
}

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    val description: String,
) {
    GLTF("gltf", "model/gltf+json", "glTF 2.0", "Standard PBR mesh + vertex colors (Blender, Unity, Web)"),
    OBJ("obj", "text/plain", "Wavefront OBJ", "Universal geometry + vertex colors & normals"),
    STL("stl", "application/sla", "Binary STL", "Watertight-ready 3D printing format"),
    PLY("ply", "application/octet-stream", "Stanford PLY", "High-fidelity scanned mesh & RGB point colors"),
    MFSCENE("mfscene.json", "application/json", "MeshForge Scene", "Full multi-object 3D environment, lighting & FX"),
}
