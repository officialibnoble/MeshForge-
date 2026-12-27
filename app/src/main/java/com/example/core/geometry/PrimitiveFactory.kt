package com.example.core.geometry

import com.example.core.math.Vec3
import com.example.core.model.MaterialSettings
import com.example.core.model.MeshData
import com.example.core.model.PrimitiveType
import com.example.core.model.SceneEnvironment
import com.example.core.model.SceneObject
import com.example.core.model.SceneState
import com.example.core.model.SkyboxPreset
import com.example.core.model.TexturePattern
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object PrimitiveFactory {

    fun create(type: PrimitiveType, rgb: Triple<Float, Float, Float> = Triple(0.55f, 0.78f, 0.88f)): MeshData =
        when (type) {
            PrimitiveType.CUBE -> createCube(1.4f, rgb)
            PrimitiveType.SPHERE -> createSphere(0.9f, 24, 18, rgb)
            PrimitiveType.CYLINDER -> createCylinder(0.65f, 1.5f, 28, rgb)
            PrimitiveType.CONE -> createCone(0.8f, 1.6f, 28, rgb)
            PrimitiveType.TORUS -> createTorus(0.85f, 0.30f, 36, 18, rgb)
            PrimitiveType.PYRAMID -> createPyramid(1.4f, 1.5f, rgb)
            PrimitiveType.TERRAIN -> createTerrain(5.5f, 32)
            PrimitiveType.ROOM_BOX -> createRoomShell(6.5f, 3.6f)
        }

    fun createCube(size: Float = 1.4f, rgb: Triple<Float, Float, Float> = Triple(0.26f, 0.72f, 0.86f)): MeshData {
        val h = size * 0.5f
        val faces = arrayOf(
            // front
            Triple(floatArrayOf(-h, 0f, h, h, 0f, h, h, size, h, -h, size, h), Vec3(0f, 0f, 1f), rgb),
            // back
            Triple(floatArrayOf(h, 0f, -h, -h, 0f, -h, -h, size, -h, h, size, -h), Vec3(0f, 0f, -1f), rgb),
            // right
            Triple(floatArrayOf(h, 0f, h, h, 0f, -h, h, size, -h, h, size, h), Vec3(1f, 0f, 0f), rgb),
            // left
            Triple(floatArrayOf(-h, 0f, -h, -h, 0f, h, -h, size, h, -h, size, -h), Vec3(-1f, 0f, 0f), rgb),
            // top
            Triple(floatArrayOf(-h, size, h, h, size, h, h, size, -h, -h, size, -h), Vec3(0f, 1f, 0f), rgb),
            // bottom
            Triple(floatArrayOf(-h, 0f, -h, h, 0f, -h, h, 0f, h, -h, 0f, h), Vec3(0f, -1f, 0f), rgb),
        )
        val pos = FloatArray(24 * 3)
        val norm = FloatArray(24 * 3)
        val col = FloatArray(24 * 3)
        val uv = FloatArray(24 * 2)
        val idx = IntArray(36)
        val uvQuad = floatArrayOf(0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f)
        faces.forEachIndexed { f, (pts, n, c) ->
            System.arraycopy(pts, 0, pos, f * 12, 12)
            System.arraycopy(uvQuad, 0, uv, f * 8, 8)
            for (k in 0 until 4) {
                val base = (f * 4 + k) * 3
                norm[base] = n.x; norm[base + 1] = n.y; norm[base + 2] = n.z
                col[base] = c.first; col[base + 1] = c.second; col[base + 2] = c.third
            }
            val vi = f * 4
            val ii = f * 6
            idx[ii] = vi; idx[ii + 1] = vi + 1; idx[ii + 2] = vi + 2
            idx[ii + 3] = vi; idx[ii + 4] = vi + 2; idx[ii + 5] = vi + 3
        }
        return MeshData(pos, norm, col, uv, idx)
    }

    fun createSphere(
        radius: Float = 0.9f,
        segments: Int = 24,
        rings: Int = 18,
        rgb: Triple<Float, Float, Float> = Triple(0.24f, 0.78f, 0.90f),
    ): MeshData {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (r in 0..rings) {
            val v = r.toFloat() / rings
            val phi = v * PI.toFloat()
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val theta = u * (2f * PI.toFloat())
                val nx = sin(phi) * cos(theta)
                val ny = cos(phi)
                val nz = sin(phi) * sin(theta)
                pos.add(nx * radius)
                pos.add(ny * radius + radius)
                pos.add(nz * radius)
                norm.add(nx); norm.add(ny); norm.add(nz)
                val grad = 0.78f + 0.22f * ny
                col.add((rgb.first * grad).coerceIn(0f, 1f))
                col.add((rgb.second * grad).coerceIn(0f, 1f))
                col.add((rgb.third * grad).coerceIn(0f, 1f))
                uv.add(u); uv.add(v)
            }
        }
        val stride = segments + 1
        for (r in 0 until rings) {
            for (s in 0 until segments) {
                val a = r * stride + s
                val b = a + stride
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(b); idx.add(b + 1); idx.add(a + 1)
            }
        }
        return MeshData(pos.toFloatArray(), norm.toFloatArray(), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    fun createTorus(
        majorR: Float = 0.85f,
        minorR: Float = 0.30f,
        majorSegs: Int = 36,
        minorSegs: Int = 18,
        rgb: Triple<Float, Float, Float> = Triple(0.20f, 0.82f, 0.92f),
    ): MeshData {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (i in 0..majorSegs) {
            val u = i.toFloat() / majorSegs
            val theta = u * 2f * PI.toFloat()
            val ct = cos(theta); val st = sin(theta)
            for (j in 0..minorSegs) {
                val v = j.toFloat() / minorSegs
                val phi = v * 2f * PI.toFloat()
                val cp = cos(phi); val sp = sin(phi)
                val x = (majorR + minorR * cp) * ct
                val y = minorR * sp + majorR * 0.45f
                val z = (majorR + minorR * cp) * st
                pos.add(x); pos.add(y); pos.add(z)
                norm.add(cp * ct); norm.add(sp); norm.add(cp * st)
                val accent = 0.72f + 0.28f * (sp * 0.5f + 0.5f)
                col.add((rgb.first * accent + 0.08f * (1f - accent)).coerceIn(0f, 1f))
                col.add((rgb.second * accent).coerceIn(0f, 1f))
                col.add((rgb.third * accent).coerceIn(0f, 1f))
                uv.add(u); uv.add(v)
            }
        }
        val stride = minorSegs + 1
        for (i in 0 until majorSegs) {
            for (j in 0 until minorSegs) {
                val a = i * stride + j
                val b = a + stride
                idx.add(a); idx.add(a + 1); idx.add(b)
                idx.add(b); idx.add(a + 1); idx.add(b + 1)
            }
        }
        return MeshData(pos.toFloatArray(), norm.toFloatArray(), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    fun createCylinder(
        radius: Float = 0.65f,
        height: Float = 1.5f,
        segs: Int = 28,
        rgb: Triple<Float, Float, Float> = Triple(0.68f, 0.74f, 0.82f),
    ): MeshData {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (i in 0..segs) {
            val u = i.toFloat() / segs
            val a = u * 2f * PI.toFloat()
            val cx = cos(a); val cz = sin(a)
            // bottom ring
            pos.add(cx * radius); pos.add(0f); pos.add(cz * radius)
            norm.add(cx); norm.add(0f); norm.add(cz)
            col.add(rgb.first * 0.85f); col.add(rgb.second * 0.85f); col.add(rgb.third * 0.85f)
            uv.add(u); uv.add(1f)
            // top ring
            pos.add(cx * radius); pos.add(height); pos.add(cz * radius)
            norm.add(cx); norm.add(0f); norm.add(cz)
            col.add(rgb.first); col.add(rgb.second); col.add(rgb.third)
            uv.add(u); uv.add(0f)
        }
        for (i in 0 until segs) {
            val b0 = i * 2; val t0 = b0 + 1; val b1 = b0 + 2; val t1 = b0 + 3
            idx.add(b0); idx.add(t0); idx.add(b1)
            idx.add(b1); idx.add(t0); idx.add(t1)
        }
        // caps
        val topCenter = pos.size / 3
        pos.add(0f); pos.add(height); pos.add(0f)
        norm.add(0f); norm.add(1f); norm.add(0f)
        col.add(rgb.first); col.add(rgb.second); col.add(rgb.third)
        uv.add(0.5f); uv.add(0.5f)
        for (i in 0..segs) {
            val a = (i.toFloat() / segs) * 2f * PI.toFloat()
            pos.add(cos(a) * radius); pos.add(height); pos.add(sin(a) * radius)
            norm.add(0f); norm.add(1f); norm.add(0f)
            col.add(rgb.first); col.add(rgb.second); col.add(rgb.third)
            uv.add(0.5f + cos(a) * 0.5f); uv.add(0.5f + sin(a) * 0.5f)
        }
        for (i in 0 until segs) {
            idx.add(topCenter); idx.add(topCenter + 1 + i + 1); idx.add(topCenter + 1 + i)
        }
        val botCenter = pos.size / 3
        pos.add(0f); pos.add(0f); pos.add(0f)
        norm.add(0f); norm.add(-1f); norm.add(0f)
        col.add(rgb.first * 0.7f); col.add(rgb.second * 0.7f); col.add(rgb.third * 0.7f)
        uv.add(0.5f); uv.add(0.5f)
        for (i in 0..segs) {
            val a = (i.toFloat() / segs) * 2f * PI.toFloat()
            pos.add(cos(a) * radius); pos.add(0f); pos.add(sin(a) * radius)
            norm.add(0f); norm.add(-1f); norm.add(0f)
            col.add(rgb.first * 0.7f); col.add(rgb.second * 0.7f); col.add(rgb.third * 0.7f)
            uv.add(0.5f + cos(a) * 0.5f); uv.add(0.5f + sin(a) * 0.5f)
        }
        for (i in 0 until segs) {
            idx.add(botCenter); idx.add(botCenter + 1 + i); idx.add(botCenter + 1 + i + 1)
        }
        return MeshData(pos.toFloatArray(), norm.toFloatArray(), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
    }

    fun createCone(
        radius: Float = 0.8f,
        height: Float = 1.6f,
        segs: Int = 28,
        rgb: Triple<Float, Float, Float> = Triple(0.92f, 0.62f, 0.24f),
    ): MeshData {
        val pos = ArrayList<Float>()
        val norm = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val apex = 0
        pos.add(0f); pos.add(height); pos.add(0f)
        norm.add(0f); norm.add(1f); norm.add(0f)
        col.add(rgb.first); col.add(rgb.second); col.add(rgb.third)
        uv.add(0.5f); uv.add(0f)
        for (i in 0..segs) {
            val u = i.toFloat() / segs
            val a = u * 2f * PI.toFloat()
            pos.add(cos(a) * radius); pos.add(0f); pos.add(sin(a) * radius)
            norm.add(cos(a)); norm.add(0.45f); norm.add(sin(a))
            col.add(rgb.first * 0.8f); col.add(rgb.second * 0.8f); col.add(rgb.third * 0.8f)
            uv.add(u); uv.add(1f)
        }
        for (i in 0 until segs) {
            idx.add(apex); idx.add(1 + i + 1); idx.add(1 + i)
        }
        val bot = pos.size / 3
        pos.add(0f); pos.add(0f); pos.add(0f)
        norm.add(0f); norm.add(-1f); norm.add(0f)
        col.add(rgb.first * 0.6f); col.add(rgb.second * 0.6f); col.add(rgb.third * 0.6f)
        uv.add(0.5f); uv.add(0.5f)
        for (i in 0 until segs) {
            idx.add(bot); idx.add(1 + i); idx.add(1 + i + 1)
        }
        return MeshOperations.recomputeSmoothNormals(
            MeshData(pos.toFloatArray(), norm.toFloatArray(), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
        )
    }

    fun createPyramid(
        base: Float = 1.4f,
        height: Float = 1.5f,
        rgb: Triple<Float, Float, Float> = Triple(0.86f, 0.56f, 0.34f),
    ): MeshData {
        val h = base * 0.5f
        val p = floatArrayOf(
            -h, 0f, -h,  h, 0f, -h,  h, 0f, h,  -h, 0f, h,  0f, height, 0f
        )
        val c = FloatArray(15) { i ->
            when (i % 3) { 0 -> rgb.first; 1 -> rgb.second; else -> rgb.third }
        }
        val uv = floatArrayOf(0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f, 0.5f, 0.5f)
        val idx = intArrayOf(
            0, 1, 2, 0, 2, 3, // base
            0, 4, 1,
            1, 4, 2,
            2, 4, 3,
            3, 4, 0,
        )
        return MeshOperations.toFlatShaded(MeshData(p, FloatArray(15), c, uv, idx))
    }

    fun createTerrain(size: Float = 5.5f, res: Int = 34): MeshData {
        val stride = res + 1
        val vCount = stride * stride
        val pos = FloatArray(vCount * 3)
        val col = FloatArray(vCount * 3)
        val uv = FloatArray(vCount * 2)
        val idx = IntArray(res * res * 6)
        val half = size * 0.5f

        for (z in 0..res) {
            val v = z.toFloat() / res
            for (x in 0..res) {
                val u = x.toFloat() / res
                val wx = -half + u * size
                val wz = -half + v * size
                val dist = sqrt(wx * wx + wz * wz)
                val ridge = sin(wx * 1.15f) * cos(wz * 1.05f) * 0.55f +
                    sin(wx * 2.4f + wz * 1.7f) * 0.16f +
                    (dist / (half * 1.25f)).coerceIn(0f, 1.2f).let { it * it * 0.85f }
                val wy = (ridge + 0.1f).coerceAtLeast(0.02f)
                val vi = z * stride + x
                pos[vi * 3] = wx; pos[vi * 3 + 1] = wy; pos[vi * 3 + 2] = wz
                uv[vi * 2] = u; uv[vi * 2 + 1] = v
                // Alpine color ramp: deep pine valley -> slate rock -> snowy peak
                when {
                    wy < 0.35f -> { col[vi * 3] = 0.14f; col[vi * 3 + 1] = 0.42f; col[vi * 3 + 2] = 0.38f }
                    wy < 0.78f -> { col[vi * 3] = 0.36f; col[vi * 3 + 1] = 0.46f; col[vi * 3 + 2] = 0.52f }
                    else -> { col[vi * 3] = 0.84f; col[vi * 3 + 1] = 0.90f; col[vi * 3 + 2] = 0.95f }
                }
            }
        }
        var p = 0
        for (z in 0 until res) {
            for (x in 0 until res) {
                val a = z * stride + x
                val b = a + 1
                val c = a + stride
                val d = c + 1
                idx[p++] = a; idx[p++] = c; idx[p++] = b
                idx[p++] = b; idx[p++] = c; idx[p++] = d
            }
        }
        return MeshOperations.recomputeSmoothNormals(MeshData(pos, FloatArray(pos.size), col, uv, idx))
    }

    /**
     * Inward-facing architectural room enclosure (floor + back wall + side walls) for 3D environments.
     */
    fun createRoomShell(width: Float = 6.0f, height: Float = 3.4f): MeshData {
        val hw = width * 0.5f
        val walls = listOf(
            // Floor
            Triple(floatArrayOf(-hw, 0f, hw, hw, 0f, hw, hw, 0f, -hw, -hw, 0f, -hw), Vec3(0f, 1f, 0f), Triple(0.20f, 0.25f, 0.32f)),
            // Back wall
            Triple(floatArrayOf(-hw, 0f, -hw, hw, 0f, -hw, hw, height, -hw, -hw, height, -hw), Vec3(0f, 0f, 1f), Triple(0.26f, 0.32f, 0.40f)),
            // Left wall
            Triple(floatArrayOf(-hw, 0f, hw, -hw, 0f, -hw, -hw, height, -hw, -hw, height, hw), Vec3(1f, 0f, 0f), Triple(0.22f, 0.28f, 0.36f)),
            // Right wall
            Triple(floatArrayOf(hw, 0f, -hw, hw, 0f, hw, hw, height, hw, hw, height, -hw), Vec3(-1f, 0f, 0f), Triple(0.22f, 0.28f, 0.36f)),
        )
        val pos = FloatArray(walls.size * 12)
        val norm = FloatArray(walls.size * 12)
        val col = FloatArray(walls.size * 12)
        val uv = FloatArray(walls.size * 8)
        val idx = IntArray(walls.size * 6)
        val uvs = floatArrayOf(0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f)
        walls.forEachIndexed { f, (pts, n, c) ->
            System.arraycopy(pts, 0, pos, f * 12, 12)
            System.arraycopy(uvs, 0, uv, f * 8, 8)
            for (k in 0 until 4) {
                val b = (f * 4 + k) * 3
                norm[b] = n.x; norm[b + 1] = n.y; norm[b + 2] = n.z
                col[b] = c.first; col[b + 1] = c.second; col[b + 2] = c.third
            }
            val v = f * 4
            val ii = f * 6
            idx[ii] = v; idx[ii + 1] = v + 1; idx[ii + 2] = v + 2
            idx[ii + 3] = v; idx[ii + 4] = v + 2; idx[ii + 5] = v + 3
        }
        return MeshData(pos, norm, col, uv, idx)
    }

    /**
     * Sculpted geometric artifact used as the stunning default Studio starter scene.
     */
    fun createSculptedKnotArtifact(): MeshData {
        val uSegs = 64
        val vSegs = 18
        val tubeR = 0.21f
        val pos = ArrayList<Float>()
        val col = ArrayList<Float>()
        val uv = ArrayList<Float>()
        val idx = ArrayList<Int>()

        fun knotPoint(t: Float): Vec3 {
            val x = (sin(t) + 2f * sin(2f * t)) * 0.34f
            val y = (cos(t) - 2f * cos(2f * t)) * 0.34f
            val z = -sin(3f * t) * 0.36f
            return Vec3(x, z + 1.1f, y)
        }

        for (i in 0..uSegs) {
            val u = i.toFloat() / uSegs
            val t = u * 2f * PI.toFloat()
            val c = knotPoint(t)
            val fwd = (knotPoint(t + 0.02f) - knotPoint(t - 0.02f)).normalized()
            val upRef = if (kotlin.math.abs(fwd.y) > 0.9f) Vec3(1f, 0f, 0f) else Vec3.UP
            val right = fwd.cross(upRef).normalized()
            val up = right.cross(fwd).normalized()
            for (j in 0..vSegs) {
                val v = j.toFloat() / vSegs
                val phi = v * 2f * PI.toFloat()
                val offset = (right * cos(phi) + up * sin(phi)) * tubeR
                val pt = c + offset
                pos.add(pt.x); pos.add(pt.y); pos.add(pt.z)
                // Cyan-to-amber studio gradient along the torus knot
                val mix = sin(t * 1.5f) * 0.5f + 0.5f
                col.add(0.16f + mix * 0.78f)
                col.add(0.78f - mix * 0.16f)
                col.add(0.92f - mix * 0.68f)
                uv.add(u * 3f); uv.add(v)
            }
        }
        val stride = vSegs + 1
        for (i in 0 until uSegs) {
            for (j in 0 until vSegs) {
                val a = i * stride + j
                val b = a + stride
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(b); idx.add(b + 1); idx.add(a + 1)
            }
        }
        return MeshOperations.recomputeSmoothNormals(
            MeshData(pos.toFloatArray(), FloatArray(pos.size), col.toFloatArray(), uv.toFloatArray(), idx.toIntArray())
        )
    }

    fun buildStarterSceneSculpture(): SceneState {
        val knot = SceneObject(
            name = "Trefoil Knot",
            sourceKind = "model",
            mesh = createSculptedKnotArtifact(),
            position = Vec3(0f, 0.35f, 0f),
            material = MaterialSettings(
                shininess = 72f,
                specularStrength = 0.65f,
                metallic = 0.35f,
                texturePattern = TexturePattern.BRUSHED_METAL,
                textureStrength = 0.22f,
            ),
        )
        val pedestal = SceneObject(
            name = "Studio Pedestal",
            sourceKind = "environment",
            mesh = createCylinder(1.05f, 0.34f, 36, Triple(0.19f, 0.24f, 0.31f)),
            position = Vec3(0f, 0f, 0f),
            material = MaterialSettings(
                shininess = 40f,
                specularStrength = 0.40f,
                metallic = 0.2f,
                texturePattern = TexturePattern.CONCRETE,
                textureStrength = 0.28f,
            ),
        )
        return SceneState(
            name = "Studio Artifact",
            category = "model",
            objects = listOf(knot, pedestal),
            selectedObjectId = knot.id,
            environment = SceneEnvironment(skybox = SkyboxPreset.OBSIDIAN_STUDIO),
        )
    }

    fun buildStarterSceneAlpine(): SceneState {
        val terrain = SceneObject(
            name = "Alpine Valley",
            sourceKind = "environment",
            mesh = createTerrain(6.2f, 36),
            position = Vec3(0f, 0f, 0f),
            material = MaterialSettings(
                shininess = 18f,
                specularStrength = 0.22f,
                texturePattern = TexturePattern.TOPO_CONTOUR,
                textureStrength = 0.35f,
            ),
        )
        val spire = SceneObject(
            name = "Beacon Tower",
            sourceKind = "model",
            mesh = createCone(0.32f, 1.15f, 8, Triple(0.95f, 0.65f, 0.20f)),
            position = Vec3(0f, 0.32f, 0f),
            material = MaterialSettings(shininess = 64f, specularStrength = 0.7f, metallic = 0.4f),
        )
        return SceneState(
            name = "Alpine Valley Env",
            category = "environment",
            objects = listOf(terrain, spire),
            selectedObjectId = terrain.id,
            environment = SceneEnvironment(
                skybox = SkyboxPreset.ARCTIC_LIGHT,
                sunAzimuthDeg = 128f,
                sunElevationDeg = 38f,
                lightIntensity = 1.25f,
            ),
        )
    }

    fun buildStarterSceneCourtyard(): SceneState {
        val room = SceneObject(
            name = "Room Enclosure",
            sourceKind = "environment",
            mesh = createRoomShell(5.6f, 2.8f),
            doubleSided = true,
            material = MaterialSettings(
                shininess = 14f,
                specularStrength = 0.16f,
                texturePattern = TexturePattern.CERAMIC_GRID,
                textureStrength = 0.30f,
                textureScale = 4.0f,
            ),
        )
        val monolith = SceneObject(
            name = "Obsidian Monolith",
            sourceKind = "model",
            mesh = createCube(1.0f, Triple(0.20f, 0.76f, 0.88f)),
            position = Vec3(-0.75f, 0f, -0.45f),
            rotationDeg = Vec3(0f, 22f, 0f),
            scale = Vec3(0.85f, 1.65f, 0.85f),
            material = MaterialSettings(shininess = 86f, specularStrength = 0.75f, metallic = 0.45f),
        )
        val orb = SceneObject(
            name = "Bronze Sphere",
            sourceKind = "model",
            mesh = createSphere(0.55f, 28, 20, Triple(0.90f, 0.62f, 0.28f)),
            position = Vec3(0.95f, 0f, 0.25f),
            material = MaterialSettings(shininess = 96f, specularStrength = 0.85f, metallic = 0.82f),
        )
        return SceneState(
            name = "Gallery Room Env",
            category = "environment",
            objects = listOf(room, monolith, orb),
            selectedObjectId = monolith.id,
            environment = SceneEnvironment(
                skybox = SkyboxPreset.SUNSET_HORIZON,
                sunAzimuthDeg = 28f,
                sunElevationDeg = 46f,
            ),
        )
    }
}
