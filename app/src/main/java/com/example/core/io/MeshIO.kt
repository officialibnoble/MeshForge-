package com.example.core.io

import com.example.core.geometry.MeshOperations
import com.example.core.math.Mat4
import com.example.core.math.Vec3
import com.example.core.model.ColorFilterPreset
import com.example.core.model.LightColorPreset
import com.example.core.model.MaterialSettings
import com.example.core.model.MeshData
import com.example.core.model.PostProcessSettings
import com.example.core.model.RenderMode
import com.example.core.model.SceneEnvironment
import com.example.core.model.SceneObject
import com.example.core.model.SceneState
import com.example.core.model.SkyboxPreset
import com.example.core.model.TexturePattern
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin importers and exporters for standard 3D file formats:
 * - Wavefront OBJ (with RGB vertex colors, normals, and UVs)
 * - Binary & ASCII STL (for 3D printing & CAD)
 * - Stanford PLY (with RGB vertex colors)
 * - glTF 2.0 (.gltf with embedded base64 binary buffer)
 * - MeshForge Scene (.mfscene.json full multi-object environment & post-processing state)
 */
object MeshIO {

    // -------------------------------------------------------------------------
    // SCENE MERGING (bake transforms for single-mesh formats like STL/OBJ/PLY)
    // -------------------------------------------------------------------------
    fun mergeSceneObjects(scene: SceneState): MeshData {
        val visible = scene.objects.filter { it.visible && it.mesh.vertexCount > 0 }
        if (visible.isEmpty()) return MeshData(FloatArray(0), FloatArray(0), FloatArray(0), FloatArray(0), IntArray(0))
        val posOut = ArrayList<Float>()
        val normOut = ArrayList<Float>()
        val colOut = ArrayList<Float>()
        val uvOut = ArrayList<Float>()
        val idxOut = ArrayList<Int>()
        var vOffset = 0
        for (obj in visible) {
            val mat = Mat4.composeTRS(obj.position, obj.rotationDeg, obj.scale)
            val m = obj.mesh
            for (v in 0 until m.vertexCount) {
                val p = Mat4.transformPoint(mat, Vec3(m.positions[v * 3], m.positions[v * 3 + 1], m.positions[v * 3 + 2]))
                posOut.add(p.x); posOut.add(p.y); posOut.add(p.z)
                normOut.add(m.normals[v * 3]); normOut.add(m.normals[v * 3 + 1]); normOut.add(m.normals[v * 3 + 2])
                colOut.add(m.colors[v * 3]); colOut.add(m.colors[v * 3 + 1]); colOut.add(m.colors[v * 3 + 2])
                uvOut.add(m.uvs[v * 2]); uvOut.add(m.uvs[v * 2 + 1])
            }
            for (id in m.indices) idxOut.add(id + vOffset)
            vOffset += m.vertexCount
        }
        return MeshOperations.recomputeSmoothNormals(
            MeshData(posOut.toFloatArray(), normOut.toFloatArray(), colOut.toFloatArray(), uvOut.toFloatArray(), idxOut.toIntArray())
        )
    }

    // -------------------------------------------------------------------------
    // EXPORTERS
    // -------------------------------------------------------------------------
    fun exportObj(mesh: MeshData, objectName: String = "MeshForgeObject"): String {
        val sb = StringBuilder(mesh.vertexCount * 64 + mesh.triangleCount * 24)
        sb.append("# Exported by MeshForge 3D Studio\n")
        sb.append("o ").append(objectName.replace(Regex("[^a-zA-Z0-9_-]"), "_")).append('\n')
        for (v in 0 until mesh.vertexCount) {
            sb.append(
                String.format(
                    Locale.US, "v %.5f %.5f %.5f %.4f %.4f %.4f\n",
                    mesh.positions[v * 3], mesh.positions[v * 3 + 1], mesh.positions[v * 3 + 2],
                    mesh.colors[v * 3], mesh.colors[v * 3 + 1], mesh.colors[v * 3 + 2],
                )
            )
        }
        for (v in 0 until mesh.vertexCount) {
            sb.append(
                String.format(Locale.US, "vt %.5f %.5f\n", mesh.uvs[v * 2], 1f - mesh.uvs[v * 2 + 1])
            )
        }
        for (v in 0 until mesh.vertexCount) {
            sb.append(
                String.format(
                    Locale.US, "vn %.5f %.5f %.5f\n",
                    mesh.normals[v * 3], mesh.normals[v * 3 + 1], mesh.normals[v * 3 + 2],
                )
            )
        }
        var i = 0
        while (i + 2 < mesh.indices.size) {
            val a = mesh.indices[i] + 1
            val b = mesh.indices[i + 1] + 1
            val c = mesh.indices[i + 2] + 1
            sb.append("f $a/$a/$a $b/$b/$b $c/$c/$c\n")
            i += 3
        }
        return sb.toString()
    }

    fun exportBinaryStl(mesh: MeshData): ByteArray {
        val triCount = mesh.triangleCount
        val buf = ByteBuffer.allocate(84 + triCount * 50).order(ByteOrder.LITTLE_ENDIAN)
        val header = "MeshForge 3D Studio Binary STL Export".toByteArray(Charsets.US_ASCII)
        buf.put(header, 0, min(80, header.size))
        buf.position(80)
        buf.putInt(triCount)
        val p = mesh.positions
        val idx = mesh.indices
        for (t in 0 until triCount) {
            val a = idx[t * 3] * 3
            val b = idx[t * 3 + 1] * 3
            val c = idx[t * 3 + 2] * 3
            val v0 = Vec3(p[a], p[a + 1], p[a + 2])
            val v1 = Vec3(p[b], p[b + 1], p[b + 2])
            val v2 = Vec3(p[c], p[c + 1], p[c + 2])
            val n = (v1 - v0).cross(v2 - v0).normalized()
            buf.putFloat(n.x); buf.putFloat(n.y); buf.putFloat(n.z)
            buf.putFloat(v0.x); buf.putFloat(v0.y); buf.putFloat(v0.z)
            buf.putFloat(v1.x); buf.putFloat(v1.y); buf.putFloat(v1.z)
            buf.putFloat(v2.x); buf.putFloat(v2.y); buf.putFloat(v2.z)
            buf.putShort(0)
        }
        return buf.array()
    }

    fun exportPly(mesh: MeshData): String {
        val sb = StringBuilder(mesh.vertexCount * 56 + mesh.triangleCount * 20)
        sb.append("ply\nformat ascii 1.0\ncomment Exported by MeshForge 3D Studio\n")
        sb.append("element vertex ${mesh.vertexCount}\n")
        sb.append("property float x\nproperty float y\nproperty float z\n")
        sb.append("property float nx\nproperty float ny\nproperty float nz\n")
        sb.append("property uchar red\nproperty uchar green\nproperty uchar blue\n")
        sb.append("element face ${mesh.triangleCount}\n")
        sb.append("property list uchar int vertex_indices\nend_header\n")
        for (v in 0 until mesh.vertexCount) {
            val r = (mesh.colors[v * 3] * 255f).toInt().coerceIn(0, 255)
            val g = (mesh.colors[v * 3 + 1] * 255f).toInt().coerceIn(0, 255)
            val b = (mesh.colors[v * 3 + 2] * 255f).toInt().coerceIn(0, 255)
            sb.append(
                String.format(
                    Locale.US, "%.5f %.5f %.5f %.5f %.5f %.5f %d %d %d\n",
                    mesh.positions[v * 3], mesh.positions[v * 3 + 1], mesh.positions[v * 3 + 2],
                    mesh.normals[v * 3], mesh.normals[v * 3 + 1], mesh.normals[v * 3 + 2],
                    r, g, b,
                )
            )
        }
        var i = 0
        while (i + 2 < mesh.indices.size) {
            sb.append("3 ${mesh.indices[i]} ${mesh.indices[i + 1]} ${mesh.indices[i + 2]}\n")
            i += 3
        }
        return sb.toString()
    }

    /**
     * Generates a valid self-contained glTF 2.0 ASCII JSON file with base64-embedded binary buffer.
     * Works natively in Blender, Godot, Unity, Three.js, macOS QuickLook, and Windows 3D Viewer.
     */
    fun exportGltf(mesh: MeshData, name: String = "MeshForge"): String {
        val vCount = mesh.vertexCount
        val iCount = mesh.indices.size
        val box = MeshOperations.computeBoundingBox(mesh)
        val safeName = name.replace("\\", "\\\\").replace("\"", "\\\"")

        val posBytes = mesh.positions.size * 4
        val normBytes = mesh.normals.size * 4
        val colBytes = mesh.colors.size * 4
        val uvBytes = mesh.uvs.size * 4
        val idxBytes = iCount * 4
        val totalBytes = posBytes + normBytes + colBytes + uvBytes + idxBytes

        val bb = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (f in mesh.positions) bb.putFloat(f)
        for (f in mesh.normals) bb.putFloat(f)
        for (f in mesh.colors) bb.putFloat(f)
        for (f in mesh.uvs) bb.putFloat(f)
        for (idx in mesh.indices) bb.putInt(idx)

        val base64Uri = "data:application/octet-stream;base64," + androidBase64Encode(bb.array())

        val posOff = 0
        val normOff = posOff + posBytes
        val colOff = normOff + normBytes
        val uvOff = colOff + colBytes
        val idxOff = uvOff + uvBytes

        return """
            {"asset":{"version":"2.0","generator":"MeshForge 3D Studio"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"name":"$safeName","mesh":0}],"materials":[{"name":"${safeName}_Material","pbrMetallicRoughness":{"metallicFactor":0.2,"roughnessFactor":0.55}}],"meshes":[{"name":"$safeName","primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"COLOR_0":2,"TEXCOORD_0":3},"indices":4,"material":0}]}],"buffers":[{"uri":"$base64Uri","byteLength":$totalBytes}],"bufferViews":[{"buffer":0,"byteOffset":$posOff,"byteLength":$posBytes,"target":34962},{"buffer":0,"byteOffset":$normOff,"byteLength":$normBytes,"target":34962},{"buffer":0,"byteOffset":$colOff,"byteLength":$colBytes,"target":34962},{"buffer":0,"byteOffset":$uvOff,"byteLength":$uvBytes,"target":34962},{"buffer":0,"byteOffset":$idxOff,"byteLength":$idxBytes,"target":34963}],"accessors":[{"bufferView":0,"componentType":5126,"count":$vCount,"type":"VEC3","min":[${box.min.x},${box.min.y},${box.min.z}],"max":[${box.max.x},${box.max.y},${box.max.z}]},{"bufferView":1,"componentType":5126,"count":$vCount,"type":"VEC3"},{"bufferView":2,"componentType":5126,"count":$vCount,"type":"VEC3"},{"bufferView":3,"componentType":5126,"count":$vCount,"type":"VEC2"},{"bufferView":4,"componentType":5125,"count":$iCount,"type":"SCALAR"}]}
        """.trimIndent()
    }

    private fun androidBase64Encode(bytes: ByteArray): String =
        java.util.Base64.getEncoder().encodeToString(bytes)

    // -------------------------------------------------------------------------
    // FULL SCENE SERIALIZER (.mfscene.json)
    // -------------------------------------------------------------------------
    fun exportSceneJson(scene: SceneState): String {
        val env = scene.environment
        val pp = env.postProcess
        val root = JSONObject().apply {
            put("format", "meshforge-scene")
            put("version", 1)
            put("name", scene.name)
            put("category", scene.category)
            put("renderMode", scene.renderMode.name)
            put("environment", JSONObject().apply {
                put("skybox", env.skybox.name)
                put("sunAzimuthDeg", env.sunAzimuthDeg)
                put("sunElevationDeg", env.sunElevationDeg)
                put("lightIntensity", env.lightIntensity)
                put("lightColor", env.lightColor.name)
                put("ambientStrength", env.ambientStrength)
                put("rimLightStrength", env.rimLightStrength)
                put("fogDensity", env.fogDensity)
                put("showGrid", env.showGrid)
                put("showAxes", env.showAxes)
                put("fovDeg", env.fovDeg)
                put("postProcess", JSONObject().apply {
                    put("filterPreset", pp.filterPreset.name)
                    put("exposure", pp.exposure)
                    put("contrast", pp.contrast)
                    put("saturation", pp.saturation)
                    put("brightness", pp.brightness)
                    put("temperature", pp.temperature)
                    put("tint", pp.tint)
                    put("gamma", pp.gamma)
                    put("vignette", pp.vignette)
                    put("aoStrength", pp.aoStrength)
                    put("outlineStrength", pp.outlineStrength)
                    put("rimGlow", pp.rimGlow)
                    put("monochromeAmount", pp.monochromeAmount)
                    put("sepiaAmount", pp.sepiaAmount)
                    put("filmicToneMap", pp.filmicToneMap)
                })
            })
            val arr = JSONArray()
            for (obj in scene.objects) {
                arr.put(JSONObject().apply {
                    put("id", obj.id)
                    put("name", obj.name)
                    put("sourceKind", obj.sourceKind)
                    put("visible", obj.visible)
                    put("doubleSided", obj.doubleSided)
                    put("position", vecToArray(obj.position))
                    put("rotationDeg", vecToArray(obj.rotationDeg))
                    put("scale", vecToArray(obj.scale))
                    put("material", JSONObject().apply {
                        put("baseColorHex", obj.material.baseColorHex)
                        put("useVertexColors", obj.material.useVertexColors)
                        put("tintStrength", obj.material.tintStrength)
                        put("shininess", obj.material.shininess)
                        put("specularStrength", obj.material.specularStrength)
                        put("metallic", obj.material.metallic)
                        put("texturePattern", obj.material.texturePattern.name)
                        put("textureScale", obj.material.textureScale)
                        put("textureStrength", obj.material.textureStrength)
                        put("bumpStrength", obj.material.bumpStrength)
                    })
                    put("mesh", JSONObject().apply {
                        put("positions", floatsToBase64(obj.mesh.positions))
                        put("normals", floatsToBase64(obj.mesh.normals))
                        put("colors", floatsToBase64(obj.mesh.colors))
                        put("uvs", floatsToBase64(obj.mesh.uvs))
                        put("indices", intsToBase64(obj.mesh.indices))
                    })
                })
            }
            put("objects", arr)
        }
        return root.toString()
    }

    fun importSceneJson(jsonStr: String): SceneState {
        val root = JSONObject(jsonStr)
        val name = root.optString("name", "Imported Scene")
        val category = root.optString("category", "imported")
        val renderMode = runCatching { RenderMode.valueOf(root.optString("renderMode")) }.getOrDefault(RenderMode.SHADED_WIRE)

        val envObj = root.optJSONObject("environment")
        val ppObj = envObj?.optJSONObject("postProcess")
        val postProcess = if (ppObj != null) {
            PostProcessSettings(
                filterPreset = runCatching { ColorFilterPreset.valueOf(ppObj.optString("filterPreset")) }.getOrDefault(ColorFilterPreset.ORIGINAL),
                exposure = ppObj.optDouble("exposure", 0.0).toFloat(),
                contrast = ppObj.optDouble("contrast", 1.0).toFloat(),
                saturation = ppObj.optDouble("saturation", 1.0).toFloat(),
                brightness = ppObj.optDouble("brightness", 0.0).toFloat(),
                temperature = ppObj.optDouble("temperature", 0.0).toFloat(),
                tint = ppObj.optDouble("tint", 0.0).toFloat(),
                gamma = ppObj.optDouble("gamma", 1.0).toFloat(),
                vignette = ppObj.optDouble("vignette", 0.2).toFloat(),
                aoStrength = ppObj.optDouble("aoStrength", 0.35).toFloat(),
                outlineStrength = ppObj.optDouble("outlineStrength", 0.0).toFloat(),
                rimGlow = ppObj.optDouble("rimGlow", 0.3).toFloat(),
                monochromeAmount = ppObj.optDouble("monochromeAmount", 0.0).toFloat(),
                sepiaAmount = ppObj.optDouble("sepiaAmount", 0.0).toFloat(),
                filmicToneMap = ppObj.optBoolean("filmicToneMap", true),
            )
        } else PostProcessSettings()

        val environment = if (envObj != null) {
            SceneEnvironment(
                skybox = runCatching { SkyboxPreset.valueOf(envObj.optString("skybox")) }.getOrDefault(SkyboxPreset.OBSIDIAN_STUDIO),
                sunAzimuthDeg = envObj.optDouble("sunAzimuthDeg", 42.0).toFloat(),
                sunElevationDeg = envObj.optDouble("sunElevationDeg", 52.0).toFloat(),
                lightIntensity = envObj.optDouble("lightIntensity", 1.15).toFloat(),
                lightColor = runCatching { LightColorPreset.valueOf(envObj.optString("lightColor")) }.getOrDefault(LightColorPreset.NEUTRAL),
                ambientStrength = envObj.optDouble("ambientStrength", 0.34).toFloat(),
                rimLightStrength = envObj.optDouble("rimLightStrength", 0.45).toFloat(),
                fogDensity = envObj.optDouble("fogDensity", 0.02).toFloat(),
                showGrid = envObj.optBoolean("showGrid", true),
                showAxes = envObj.optBoolean("showAxes", true),
                fovDeg = envObj.optDouble("fovDeg", 48.0).toFloat(),
                postProcess = postProcess,
            )
        } else SceneEnvironment()

        val objsArr = root.getJSONArray("objects")
        val objects = ArrayList<SceneObject>(objsArr.length())
        for (i in 0 until objsArr.length()) {
            val o = objsArr.getJSONObject(i)
            val m = o.getJSONObject("mesh")
            val mat = o.optJSONObject("material")
            val mesh = MeshData(
                positions = base64ToFloats(m.getString("positions")),
                normals = base64ToFloats(m.getString("normals")),
                colors = base64ToFloats(m.getString("colors")),
                uvs = base64ToFloats(m.getString("uvs")),
                indices = base64ToInts(m.getString("indices")),
            )
            objects.add(
                SceneObject(
                    id = o.optString("id"),
                    name = o.optString("name", "Object ${i + 1}"),
                    sourceKind = o.optString("sourceKind", "model"),
                    mesh = mesh,
                    position = arrayToVec(o.optJSONArray("position"), Vec3.ZERO),
                    rotationDeg = arrayToVec(o.optJSONArray("rotationDeg"), Vec3.ZERO),
                    scale = arrayToVec(o.optJSONArray("scale"), Vec3.ONE),
                    visible = o.optBoolean("visible", true),
                    doubleSided = o.optBoolean("doubleSided", false),
                    material = if (mat != null) MaterialSettings(
                        baseColorHex = mat.optLong("baseColorHex", 0xFFFFFFFF),
                        useVertexColors = mat.optBoolean("useVertexColors", true),
                        tintStrength = mat.optDouble("tintStrength", 0.0).toFloat(),
                        shininess = mat.optDouble("shininess", 36.0).toFloat(),
                        specularStrength = mat.optDouble("specularStrength", 0.42).toFloat(),
                        metallic = mat.optDouble("metallic", 0.15).toFloat(),
                        texturePattern = runCatching { TexturePattern.valueOf(mat.optString("texturePattern")) }.getOrDefault(TexturePattern.NONE),
                        textureScale = mat.optDouble("textureScale", 2.5).toFloat(),
                        textureStrength = mat.optDouble("textureStrength", 0.35).toFloat(),
                        bumpStrength = mat.optDouble("bumpStrength", 0.25).toFloat(),
                    ) else MaterialSettings(),
                )
            )
        }
        return SceneState(
            name = name,
            category = category,
            objects = objects,
            selectedObjectId = objects.firstOrNull()?.id,
            environment = environment,
            renderMode = renderMode,
        )
    }

    // -------------------------------------------------------------------------
    // IMPORTERS (OBJ, STL ASCII/Binary, PLY ASCII)
    // -------------------------------------------------------------------------
    fun importAuto(fileName: String, bytes: ByteArray): Result<SceneState> = runCatching {
        val lower = fileName.lowercase(Locale.US)
        when {
            lower.endsWith(".mfscene.json") || lower.endsWith(".json") ->
                importSceneJson(bytes.toString(Charsets.UTF_8))
            lower.endsWith(".obj") -> {
                val mesh = MeshOperations.centerAndNormalize(importObj(bytes.toString(Charsets.UTF_8)))
                singleObjectScene(fileName, mesh)
            }
            lower.endsWith(".stl") -> {
                val mesh = MeshOperations.centerAndNormalize(importStl(bytes))
                singleObjectScene(fileName, mesh)
            }
            lower.endsWith(".ply") -> {
                val mesh = MeshOperations.centerAndNormalize(importPly(bytes.toString(Charsets.UTF_8)))
                singleObjectScene(fileName, mesh)
            }
            else -> {
                val text = bytes.toString(Charsets.UTF_8)
                val mesh = when {
                    text.trimStart().startsWith("{") -> return@runCatching importSceneJson(text)
                    text.trimStart().startsWith("ply") -> importPly(text)
                    text.trimStart().startsWith("solid ") -> importStlAscii(text)
                    else -> importObj(text)
                }
                singleObjectScene(fileName, MeshOperations.centerAndNormalize(mesh))
            }
        }
    }

    private fun singleObjectScene(fileName: String, mesh: MeshData): SceneState {
        val cleanName = fileName.substringBeforeLast('.').ifBlank { "Imported Mesh" }
        val obj = SceneObject(name = cleanName, sourceKind = "imported", mesh = mesh)
        return SceneState(
            name = cleanName,
            category = "imported",
            objects = listOf(obj),
            selectedObjectId = obj.id,
        )
    }

    fun importObj(text: String): MeshData {
        val pos = ArrayList<Float>()
        val col = ArrayList<Float>()
        val idx = ArrayList<Int>()
        var hasColors = false
        val lines = text.lineSequence()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    pos.add(parts[1].toFloatOrNull() ?: 0f)
                    pos.add(parts[2].toFloatOrNull() ?: 0f)
                    pos.add(parts[3].toFloatOrNull() ?: 0f)
                    if (parts.size >= 7) {
                        hasColors = true
                        col.add((parts[4].toFloatOrNull() ?: 0.7f).coerceIn(0f, 1f))
                        col.add((parts[5].toFloatOrNull() ?: 0.75f).coerceIn(0f, 1f))
                        col.add((parts[6].toFloatOrNull() ?: 0.82f).coerceIn(0f, 1f))
                    } else {
                        col.add(0.68f); col.add(0.76f); col.add(0.84f)
                    }
                }
                "f" -> if (parts.size >= 4) {
                    val vCount = pos.size / 3
                    val faceIndices = ArrayList<Int>(parts.size - 1)
                    for (k in 1 until parts.size) {
                        val token = parts[k].substringBefore('/')
                        val rawIdx = token.toIntOrNull() ?: continue
                        val resolved = if (rawIdx < 0) vCount + rawIdx else rawIdx - 1
                        if (resolved in 0 until vCount) faceIndices.add(resolved)
                    }
                    // Fan triangulate n-gons & quads
                    for (t in 1 until faceIndices.size - 1) {
                        idx.add(faceIndices[0])
                        idx.add(faceIndices[t])
                        idx.add(faceIndices[t + 1])
                    }
                }
            }
        }
        require(pos.isNotEmpty() && idx.isNotEmpty()) { "OBJ file contains no valid vertices or faces." }
        val vc = pos.size / 3
        val uvs = FloatArray(vc * 2) { i ->
            val v = i / 2
            if (i % 2 == 0) (pos[v * 3] * 0.5f + 0.5f) else (pos[v * 3 + 2] * 0.5f + 0.5f)
        }
        val finalColors = if (hasColors) col.toFloatArray() else FloatArray(vc * 3) { i ->
            when (i % 3) { 0 -> 0.55f; 1 -> 0.75f; else -> 0.86f }
        }
        return MeshOperations.recomputeSmoothNormals(
            MeshData(pos.toFloatArray(), FloatArray(pos.size), finalColors, uvs, idx.toIntArray())
        )
    }

    fun importStl(bytes: ByteArray): MeshData {
        // Detect binary vs ASCII STL robustly
        if (bytes.size >= 84) {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val triCount = buf.getInt(80)
            val expectedSize = 84L + triCount.toLong() * 50L
            if (triCount > 0 && expectedSize == bytes.size.toLong()) {
                return importStlBinary(bytes, triCount)
            }
        }
        return importStlAscii(bytes.toString(Charsets.UTF_8))
    }

    private fun importStlBinary(bytes: ByteArray, triCount: Int): MeshData {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(84)
        val pos = FloatArray(triCount * 9)
        val col = FloatArray(triCount * 9)
        val uv = FloatArray(triCount * 6)
        val idx = IntArray(triCount * 3)
        for (t in 0 until triCount) {
            buf.float; buf.float; buf.float // skip face normal, recompute clean
            for (k in 0 until 3) {
                val vi = t * 3 + k
                pos[vi * 3] = buf.float
                pos[vi * 3 + 1] = buf.float
                pos[vi * 3 + 2] = buf.float
                col[vi * 3] = 0.62f; col[vi * 3 + 1] = 0.76f; col[vi * 3 + 2] = 0.86f
                uv[vi * 2] = pos[vi * 3] * 0.5f + 0.5f
                uv[vi * 2 + 1] = pos[vi * 3 + 2] * 0.5f + 0.5f
                idx[vi] = vi
            }
            buf.short
        }
        return MeshOperations.recomputeSmoothNormals(MeshData(pos, FloatArray(pos.size), col, uv, idx))
    }

    private fun importStlAscii(text: String): MeshData {
        val pos = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("vertex")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    val vi = pos.size / 3
                    pos.add(parts[1].toFloatOrNull() ?: 0f)
                    pos.add(parts[2].toFloatOrNull() ?: 0f)
                    pos.add(parts[3].toFloatOrNull() ?: 0f)
                    idx.add(vi)
                }
            }
        }
        require(idx.size >= 3) { "STL file contains no valid triangles." }
        val vc = pos.size / 3
        val col = FloatArray(vc * 3) { i -> when (i % 3) { 0 -> 0.62f; 1 -> 0.76f; else -> 0.86f } }
        val uv = FloatArray(vc * 2)
        return MeshOperations.recomputeSmoothNormals(MeshData(pos.toFloatArray(), FloatArray(pos.size), col, uv, idx.toIntArray()))
    }

    fun importPly(text: String): MeshData {
        val lines = text.lines()
        var vCount = 0
        var fCount = 0
        var headerEnd = 0
        var hasRed = false
        for (i in lines.indices) {
            val l = lines[i].trim()
            if (l.startsWith("element vertex")) vCount = l.substringAfterLast(' ').toIntOrNull() ?: 0
            if (l.startsWith("element face")) fCount = l.substringAfterLast(' ').toIntOrNull() ?: 0
            if (l.contains(" red")) hasRed = true
            if (l == "end_header") { headerEnd = i + 1; break }
        }
        require(vCount > 0) { "Invalid PLY header." }
        val pos = FloatArray(vCount * 3)
        val col = FloatArray(vCount * 3)
        val uv = FloatArray(vCount * 2)
        for (v in 0 until vCount) {
            val parts = lines.getOrNull(headerEnd + v)?.trim()?.split(Regex("\\s+")) ?: continue
            pos[v * 3] = parts.getOrNull(0)?.toFloatOrNull() ?: 0f
            pos[v * 3 + 1] = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
            pos[v * 3 + 2] = parts.getOrNull(2)?.toFloatOrNull() ?: 0f
            if (hasRed && parts.size >= 6) {
                val cStart = if (parts.size >= 9) 6 else 3
                val r = parts[cStart].toFloatOrNull() ?: 180f
                val g = parts[cStart + 1].toFloatOrNull() ?: 200f
                val b = parts[cStart + 2].toFloatOrNull() ?: 220f
                val div = if (r > 1.5f || g > 1.5f || b > 1.5f) 255f else 1f
                col[v * 3] = (r / div).coerceIn(0f, 1f)
                col[v * 3 + 1] = (g / div).coerceIn(0f, 1f)
                col[v * 3 + 2] = (b / div).coerceIn(0f, 1f)
            } else {
                col[v * 3] = 0.62f; col[v * 3 + 1] = 0.78f; col[v * 3 + 2] = 0.88f
            }
            uv[v * 2] = pos[v * 3] * 0.5f + 0.5f
            uv[v * 2 + 1] = pos[v * 3 + 2] * 0.5f + 0.5f
        }
        val idx = ArrayList<Int>(fCount * 3)
        for (f in 0 until fCount) {
            val parts = lines.getOrNull(headerEnd + vCount + f)?.trim()?.split(Regex("\\s+")) ?: continue
            val n = parts.firstOrNull()?.toIntOrNull() ?: continue
            if (parts.size >= n + 1 && n >= 3) {
                val a = parts[1].toIntOrNull() ?: continue
                for (k in 2 until n) {
                    val b = parts[k].toIntOrNull() ?: continue
                    val c = parts[k + 1].toIntOrNull() ?: continue
                    idx.add(a); idx.add(b); idx.add(c)
                }
            }
        }
        return MeshOperations.recomputeSmoothNormals(MeshData(pos, FloatArray(pos.size), col, uv, idx.toIntArray()))
    }

    private fun vecToArray(v: Vec3) = JSONArray(listOf(v.x, v.y, v.z))
    private fun arrayToVec(arr: JSONArray?, fallback: Vec3): Vec3 =
        if (arr != null && arr.length() >= 3) Vec3(
            arr.optDouble(0, fallback.x.toDouble()).toFloat(),
            arr.optDouble(1, fallback.y.toDouble()).toFloat(),
            arr.optDouble(2, fallback.z.toDouble()).toFloat(),
        ) else fallback

    private fun floatsToBase64(data: FloatArray): String {
        val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (f in data) bb.putFloat(f)
        return androidBase64Encode(bb.array())
    }

    private fun base64ToFloats(b64: String): FloatArray {
        val bytes = Base64.getDecoder().decode(b64)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(bytes.size / 4)
        for (i in out.indices) out[i] = bb.float
        return out
    }

    private fun intsToBase64(data: IntArray): String {
        val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in data) bb.putInt(v)
        return androidBase64Encode(bb.array())
    }

    private fun base64ToInts(b64: String): IntArray {
        val bytes = Base64.getDecoder().decode(b64)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = IntArray(bytes.size / 4)
        for (i in out.indices) out[i] = bb.int
        return out
    }
}
